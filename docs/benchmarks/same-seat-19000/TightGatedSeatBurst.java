import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TightGatedSeatBurst {
    private static final int GROUPS = 4;
    private static final int USERS = 19_000;

    private record Event(long nanos, int delta) {}

    private static final class Client {
        final SocketChannel channel;
        final ByteBuffer request;
        final StringBuilder statusLine = new StringBuilder(48);
        volatile long started;
        volatile long written;
        volatile long responded;
        volatile String result;

        Client(SocketChannel channel, byte[] request) {
            this.channel = channel;
            this.request = ByteBuffer.wrap(request);
        }
    }

    public static Map<String, Object> run(String directory, String host, int port) throws Exception {
        Path path = Path.of(directory);
        List<String> tokens = Files.readAllLines(path.resolve("admitted.csv"), StandardCharsets.US_ASCII);
        if (tokens.size() != USERS || tokens.stream().anyMatch(line -> !line.matches("[^,]+,[^,]+"))
                || tokens.stream().map(line -> line.split(",", 2)[0]).distinct().count() != USERS) {
            throw new IllegalStateException("Expected 19,000 distinct admitted users");
        }
        InetSocketAddress target = new InetSocketAddress(host, port);
        Client[] clients = new Client[USERS];
        Semaphore connectLimit = new Semaphore(256);
        CountDownLatch opened = new CountDownLatch(USERS);
        try (var connections = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < USERS; i++) {
                int index = i;
                connections.submit(() -> {
                    try {
                        String[] credentials = tokens.get(index).split(",", 2);
                        byte[] request = ("""
                                POST /api/seats/1/reserve HTTP/1.1
                                Host: %s:%d
                                Authorization: Bearer %s
                                X-Entry-Token: %s
                                Content-Length: 0
                                Connection: close

                                """.formatted(host, port, credentials[0], credentials[1]).replace("\n", "\r\n"))
                                .getBytes(StandardCharsets.US_ASCII);
                        clients[index] = new Client(connect(target, connectLimit), request);
                    } finally {
                        opened.countDown();
                    }
                    return null;
                });
            }
            if (!opened.await(240, TimeUnit.SECONDS)) {
                connections.shutdownNow();
            }
        }

        int connected = (int) Arrays.stream(clients).filter(client -> client != null).count();
        System.out.printf("Ready sockets: %d / %d before start signal%n", connected, USERS);
        long epoch;
        long gateTime;
        boolean released = connected == USERS;
        Selector[] selectors = new Selector[GROUPS];
        AtomicBoolean running = new AtomicBoolean(true);
        CountDownLatch send = new CountDownLatch(1);
        CountDownLatch ready = new CountDownLatch(GROUPS);
        try {
            if (released) {
                for (int group = 0; group < GROUPS; group++) {
                    selectors[group] = Selector.open();
                }
                for (int i = 0; i < USERS; i++) {
                    clients[i].channel.register(selectors[i % GROUPS], SelectionKey.OP_READ, clients[i]);
                }
                try (var IO = Executors.newFixedThreadPool(GROUPS * 2)) {
                    for (int group = 0; group < GROUPS; group++) {
                        int index = group;
                        IO.submit(() -> readResponses(selectors[index], running));
                        IO.submit(() -> {
                            ready.countDown();
                            send.await();
                            for (int i = index; i < USERS; i += GROUPS) {
                                writeRequest(clients[i]);
                            }
                            return null;
                        });
                    }
                    try {
                        ready.await();
                        epoch = System.currentTimeMillis();
                        gateTime = System.nanoTime();
                        send.countDown();
                        IO.shutdown();
                        long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(14);
                        while (System.nanoTime() < deadline) {
                            if (Arrays.stream(selectors).allMatch(selector -> selector.keys().isEmpty())) {
                                break;
                            }
                            Thread.sleep(500);
                        }
                    } finally {
                        send.countDown();
                        running.set(false);
                        Arrays.stream(selectors).forEach(Selector::wakeup);
                    }
                }
            } else {
                epoch = System.currentTimeMillis();
                gateTime = System.nanoTime();
            }
        } finally {
            for (Selector selector : selectors) {
                if (selector != null) selector.close();
            }
            for (Client client : clients) {
                if (client != null) client.channel.close();
            }
        }
        return summarize(path, clients, target, connected, released, epoch, gateTime);
    }

    private static SocketChannel connect(InetSocketAddress target, Semaphore limit) throws Exception {
        limit.acquire();
        try {
            IOException failure = null;
            for (int attempt = 0; attempt < 3; attempt++) {
                SocketChannel channel = SocketChannel.open();
                try {
                    channel.setOption(StandardSocketOptions.TCP_NODELAY, true);
                    channel.socket().connect(target, 15_000);
                    channel.configureBlocking(false);
                    return channel;
                } catch (IOException error) {
                    failure = error;
                    channel.close();
                }
            }
            throw failure;
        } finally {
            limit.release();
        }
    }

    private static void writeRequest(Client client) {
        client.started = System.nanoTime();
        long deadline = client.started + TimeUnit.SECONDS.toNanos(2);
        try {
            while (client.request.hasRemaining()) {
                if (client.channel.write(client.request) == 0 && System.nanoTime() > deadline) {
                    throw new IOException("Socket write timed out");
                }
            }
            client.written = System.nanoTime();
        } catch (IOException error) {
            client.result = "CLIENT_WRITE_ERROR";
            try {
                client.channel.close();
            } catch (IOException ignored) {
                // The sender already recorded the failed write.
            }
        }
    }

    private static void readResponses(Selector selector, AtomicBoolean running) {
        ByteBuffer buffer = ByteBuffer.allocate(4096);
        try {
            while (running.get() && !selector.keys().isEmpty()) {
                selector.select(100);
                var keys = selector.selectedKeys().iterator();
                while (keys.hasNext()) {
                    SelectionKey key = keys.next();
                    keys.remove();
                    if (!key.isValid()) continue;
                    Client client = (Client) key.attachment();
                    try {
                        buffer.clear();
                        int read = client.channel.read(buffer);
                        if (read < 0) {
                            if (client.result == null) client.result = "CLIENT_NO_STATUS";
                            key.cancel();
                            client.channel.close();
                        } else if (client.responded == 0) {
                            buffer.flip();
                            while (buffer.hasRemaining() && client.statusLine.length() < 128) {
                                char character = (char) buffer.get();
                                if (character == '\n') {
                                    String[] parts = client.statusLine.toString().split(" ", 3);
                                    if (parts.length >= 2 && parts[0].startsWith("HTTP/") && parts[1].matches("[0-9]{3}")) {
                                        client.result = parts[1];
                                        client.responded = System.nanoTime();
                                    }
                                    break;
                                }
                                client.statusLine.append(character);
                            }
                        }
                    } catch (IOException error) {
                        if (client.result == null) client.result = "CLIENT_READ_ERROR";
                        key.cancel();
                        try { client.channel.close(); } catch (IOException ignored) { }
                    }
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException("Response selector failed", error);
        }
    }

    private static Map<String, Object> summarize(Path output, Client[] clients, InetSocketAddress target,
                                                 int connected, boolean released, long epoch, long gateTime) throws IOException {
        Map<String, Integer> codes = new TreeMap<>();
        List<Event> events = new ArrayList<>(2 * USERS);
        long first = Long.MAX_VALUE;
        long last = 0;
        long firstWrite = Long.MAX_VALUE;
        long lastWrite = 0;
        long lastResponse = 0;
        int started = 0;
        int written = 0;
        int responses = 0;
        try (var raw = Files.newBufferedWriter(output.resolve("burst-results.jtl"))) {
            raw.write("timeStamp,elapsed,label,responseCode,responseMessage,threadName,dataType,success,failureMessage,bytes,sentBytes,grpThreads,allThreads,URL,Latency,IdleTime,Connect\n");
            for (int i = 0; i < USERS; i++) {
                Client client = clients[i];
                long start = client != null && client.started > 0 ? client.started : gateTime;
                long end = client != null && client.responded > 0 ? client.responded : System.nanoTime();
                String code = client == null ? "CLIENT_CONNECT_ERROR"
                        : client.result != null ? client.result : released ? "CLIENT_NO_RESPONSE" : "NOT_STARTED";
                codes.merge(code, 1, Integer::sum);
                if (client != null && client.started > 0) {
                    started++;
                    first = Math.min(first, start);
                    last = Math.max(last, start);
                }
                if (client != null && client.written > 0) {
                    written++;
                    firstWrite = Math.min(firstWrite, client.written);
                    lastWrite = Math.max(lastWrite, client.written);
                    if (end > client.written) {
                        events.add(new Event(client.written, 1));
                        events.add(new Event(end, -1));
                    }
                }
                if (client != null && client.responded > 0) {
                    responses++;
                    lastResponse = Math.max(lastResponse, end);
                }
                raw.write("%d,%d,Reserve seat,%s,,%d,text,%s,,0,0,0,0,http://%s:%d/api/seats/1/reserve,0,0,0%n"
                        .formatted(epoch + TimeUnit.NANOSECONDS.toMillis(start - gateTime),
                                TimeUnit.NANOSECONDS.toMillis(Math.max(0, end - start)), code, i + 1,
                                "200".equals(code), target.getHostString(), target.getPort()));
            }
        }
        events.sort(Comparator.comparingLong(Event::nanos).thenComparingInt(Event::delta));
        int peak = 0;
        int inFlight = 0;
        for (Event event : events) {
            inFlight += event.delta();
            peak = Math.max(peak, inFlight);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("distinctUsers", USERS);
        summary.put("connectedBeforeRelease", connected);
        summary.put("gateReleased", released);
        summary.put("requestsStarted", started);
        summary.put("requestStartWindowMs", last > 0 ? (last - first) / 1_000_000.0 : null);
        summary.put("requestsWritten", written);
        summary.put("requestWriteWindowMs", lastWrite > 0 ? (lastWrite - firstWrite) / 1_000_000.0 : null);
        summary.put("peakPendingHttpResponses", peak);
        summary.put("httpResponses", responses);
        summary.put("responseCodes", codes);
        summary.put("lastHttpResponseAfterGateMs", lastResponse > 0 ? (lastResponse - gateTime) / 1_000_000.0 : null);
        return summary;
    }
}
