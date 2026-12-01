package com.ticket.domain.seat.service;

import com.ticket.domain.concert.entity.ConcertSchedule;
import com.ticket.domain.queue.service.QueueService;
import com.ticket.domain.seat.dto.SeatMessage;
import com.ticket.domain.seat.entity.Seat;
import com.ticket.domain.seat.entity.SeatStatus;
import com.ticket.domain.seat.repository.SeatRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SeatNotificationTest {
    @Test
    void reservationNotificationUsesTheVersionAfterCommit() {
        SeatRepository seats = mock(SeatRepository.class);
        SimpMessagingTemplate messages = mock(SimpMessagingTemplate.class);
        QueueService queue = mock(QueueService.class);
        SeatService service = new SeatService(seats, messages, queue);

        ConcertSchedule schedule = ConcertSchedule.builder()
                .bookingAvailableAt(LocalDateTime.now().minusDays(1))
                .build();
        ReflectionTestUtils.setField(schedule, "id", 1L);
        Seat seat = Seat.builder().schedule(schedule).seatNo(1).price(1000).build();
        ReflectionTestUtils.setField(seat, "id", 2L);
        ReflectionTestUtils.setField(seat, "version", 3L);
        when(seats.findById(2L)).thenReturn(Optional.of(seat));
        when(queue.validateEntryToken(1L, 4L, "token")).thenReturn(true);

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.reserveSeat(2L, 4L, "token");
            verifyNoInteractions(messages);

            // JPA increments the version when the update is flushed for commit.
            ReflectionTestUtils.setField(seat, "version", 4L);
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            ArgumentCaptor<SeatMessage> notification = ArgumentCaptor.forClass(SeatMessage.class);
            verify(messages).convertAndSend(eq("/topic/seats/1"), notification.capture());
            assertThat(notification.getValue().getVersion()).isEqualTo(4L);
            assertThat(notification.getValue().getStatus()).isEqualTo(SeatStatus.TEMPORARY);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
