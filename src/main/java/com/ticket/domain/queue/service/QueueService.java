package com.ticket.domain.queue.service;

import com.ticket.domain.queue.dto.QueueStatusResponse;
import com.ticket.global.config.QueueProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class QueueService {
    private static final String SCHEDULES_KEY = "queue:active-schedules";
    private static final long ESTIMATED_SECONDS_PER_100_USERS = 60L;
    private static final RedisScript<List> QUEUE_SCRIPT =
            RedisScript.of(new ClassPathResource("redis/queue.lua"), List.class);

    private final RedisTemplate<String, String> redisTemplate;
    private final SimpMessagingTemplate messagingTemplate;
    private final QueueProperties queueProperties;

    public QueueStatusResponse enterQueue(Long scheduleId, Long userId) {
        return toStatus(scheduleId, runQueueScript("enter", scheduleId, userId));
    }

    public QueueStatusResponse getQueueStatus(Long scheduleId, Long userId) {
        return toStatus(scheduleId, runQueueScript("status", scheduleId, userId));
    }

    public void exitQueue(Long scheduleId, Long userId) {
        runQueueScript("exit", scheduleId, userId);
    }

    public boolean validateEntryToken(Long scheduleId, Long userId, String token) {
        return token != null && "VALID".equals(runQueueScript("validate", scheduleId, userId, token).get(0));
    }

    @Scheduled(fixedDelayString = "${queue.scheduler-interval-ms}")
    public void processQueue() {
        Set<String> schedules = redisTemplate.opsForSet().members(SCHEDULES_KEY);
        if (schedules == null || schedules.isEmpty()) {
            return;
        }

        for (String activeSchedule : schedules) {
            Long scheduleId = Long.valueOf(activeSchedule);
            if ("UPDATE".equals(runQueueScript("promote", scheduleId, 0L).get(0))) {
                messagingTemplate.convertAndSend("/topic/queue/" + scheduleId, "UPDATE");
            }
        }
    }

    private List<?> runQueueScript(String operation, Long scheduleId, Long userId) {
        return runQueueScript(operation, scheduleId, userId, UUID.randomUUID().toString());
    }

    private List<?> runQueueScript(String operation, Long scheduleId, Long userId, String token) {
        List<String> keys = List.of(
                "queue:waiting:" + scheduleId,
                "queue:active:" + scheduleId,
                SCHEDULES_KEY,
                getTokenKey(scheduleId, userId)
        );
        List<?> result = redisTemplate.execute(
                QUEUE_SCRIPT, keys, operation, scheduleId.toString(), userId.toString(),
                Long.toString(queueProperties.getMaxActiveUsers()),
                Long.toString(queueProperties.getEntryTokenTtlSeconds() * 1000L),
                token
        );
        if (result == null || result.isEmpty()) {
            throw new IllegalStateException("Redis returned no reservation queue state");
        }
        return result;
    }

    private QueueStatusResponse toStatus(Long scheduleId, List<?> result) {
        return switch (result.get(0).toString()) {
            case "READY" -> QueueStatusResponse.ready(scheduleId, result.get(1).toString());
            case "WAITING" -> {
                long position = Long.parseLong(result.get(1).toString());
                long totalWaiting = Long.parseLong(result.get(2).toString());
                long estimatedSeconds = (position / 100) * ESTIMATED_SECONDS_PER_100_USERS;
                yield QueueStatusResponse.waiting(scheduleId, position, totalWaiting, estimatedSeconds);
            }
            case "EXPIRED" -> QueueStatusResponse.expired(scheduleId);
            default -> throw new IllegalStateException("Unexpected reservation queue state: " + result.get(0));
        };
    }

    private String getTokenKey(Long scheduleId, Long userId) {
        return "entry-token:" + scheduleId + ":" + userId;
    }
}
