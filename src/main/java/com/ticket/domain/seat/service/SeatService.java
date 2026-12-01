package com.ticket.domain.seat.service;

import com.ticket.domain.queue.service.QueueService;
import com.ticket.domain.seat.dto.SeatMessage;
import com.ticket.domain.seat.entity.Seat;
import com.ticket.domain.seat.entity.SeatStatus;
import com.ticket.domain.seat.repository.SeatRepository;
import com.ticket.global.exception.CustomException;
import com.ticket.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SeatService {

    private final SeatRepository seatRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final QueueService queueService; // 대가열

    // 특정 일정의 모든 좌석 조회
    public List<Seat> getSeatsBySchedule(Long scheduleId) {
        return seatRepository.findByScheduleIdOrderBySeatNoAsc(scheduleId);
    }

    // 좌석 예약 (동시성 제어 + 토큰 검증)
    @Transactional
    public Seat reserveSeat(Long seatId, Long userId, String entryToken) {
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new CustomException(ErrorCode.SEAT_NOT_FOUND));

        Long scheduleId = seat.getSchedule().getId();

        // 입장 토큰 검증
        if (!queueService.validateEntryToken(scheduleId, userId, entryToken)) {
            throw new CustomException(ErrorCode.INVALID_ENTRY_TOKEN);
        }

        // 예매 오픈 시간 검증 추가
        if (!seat.getSchedule().isBookingAvailable()) {
            throw new CustomException(ErrorCode.BOOKING_NOT_AVAILABLE);
        }

        // 상태 체크 추가
        if (seat.getStatus() != SeatStatus.AVAILABLE) {
            throw new CustomException(ErrorCode.SEAT_ALREADY_RESERVED);
        }

        seat.reserve(userId);
        broadcastSeatUpdateAfterCommit(seat, "RESERVE");
        return seat;
    }

    // 결제 완료
    @Transactional
    public void confirmSeat(Long seatId, Long userId) {
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new CustomException(ErrorCode.SEAT_NOT_FOUND));

        // 본인이 예약한 좌석인지 확인
        if (!userId.equals(seat.getUserId())) {
            throw new CustomException(ErrorCode.SEAT_NOT_OWNED);
        }

        seat.confirmSold();

        // 결제 완료 시 대기열에서 이탈 처리
        Long scheduleId = seat.getSchedule().getId();
        queueService.exitQueue(scheduleId, userId);

        // WebSocket 브로드캐스트 추가
        broadcastSeatUpdateAfterCommit(seat, "CONFIRM");
    }

    // 예약 취소
    @Transactional
    public void cancelReservation(Long seatId, Long userId) {
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new CustomException(ErrorCode.SEAT_NOT_FOUND));

        // 본인이 예약한 좌석인지 확인
        if (!userId.equals(seat.getUserId())) {
            throw new CustomException(ErrorCode.SEAT_NOT_OWNED);
        }

        seat.cancelReservation();

        // WebSocket 브로드캐스트 추가
        broadcastSeatUpdateAfterCommit(seat, "CANCEL");
    }

    // WebSocket 브로드캐스트 메서드
    private void broadcastSeatUpdateAfterCommit(Seat seat, String action) {
        Long scheduleId = seat.getSchedule().getId();
        String destination = "/topic/seats/" + scheduleId;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                SeatMessage message = new SeatMessage(
                        seat.getId(), scheduleId, seat.getStatus(), action, seat.getVersion()
                );
                try {
                    messagingTemplate.convertAndSend(destination, message);
                } catch (RuntimeException e) {
                    log.warn("좌석 상태 알림 발행 실패: seatId={}, action={}", seat.getId(), action, e);
                }
            }
        });
    }
}
