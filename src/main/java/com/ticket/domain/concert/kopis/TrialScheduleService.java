package com.ticket.domain.concert.kopis;

import com.ticket.domain.concert.entity.Concert;
import com.ticket.domain.concert.entity.ConcertSchedule;
import com.ticket.domain.concert.repository.ConcertRepository;
import com.ticket.domain.concert.repository.ConcertScheduleRepository;
import com.ticket.domain.seat.entity.Seat;
import com.ticket.domain.seat.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class TrialScheduleService {

  // 체험용 값: KOPIS 공연 기간과 무관하게 사이트가 정한 고정 시각
  static final LocalDateTime TRIAL_CONCERT_AT = LocalDateTime.of(2027, 1, 30, 19, 0);
  static final LocalDateTime TRIAL_BOOKING_OPEN_AT = LocalDateTime.of(2026, 12, 1, 0, 0);
  static final int TRIAL_SEAT_COUNT = 30;
  static final int TRIAL_SEAT_PRICE = 50000;

  private final ConcertRepository concertRepository;
  private final ConcertScheduleRepository scheduleRepository;
  private final SeatRepository seatRepository;

  // 회차가 이미 있으면 만들지 않는다 (순차 재실행 기준, 동시 실행은 보장하지 않음)
  @Transactional
  public boolean createIfAbsent(String externalId) {
    Concert concert = concertRepository
        .findBySourceAndExternalId(KopisConcertImportService.SOURCE, externalId)
        .orElseThrow(() -> new IllegalArgumentException(
            "KOPIS 공연을 찾을 수 없습니다: externalId=" + externalId));

    if (scheduleRepository.existsByConcertId(concert.getId())) {
      return false;
    }

    ConcertSchedule schedule = scheduleRepository.save(
        ConcertSchedule.builder()
            .concert(concert)
            .concertAt(TRIAL_CONCERT_AT)
            .bookingAvailableAt(TRIAL_BOOKING_OPEN_AT)
            .totalSeats(TRIAL_SEAT_COUNT)
            .build()
    );

    List<Seat> seats = IntStream.rangeClosed(1, TRIAL_SEAT_COUNT)
        .mapToObj(seatNo -> Seat.builder()
            .schedule(schedule)
            .seatNo(seatNo)
            .price(TRIAL_SEAT_PRICE)
            .build())
        .toList();
    seatRepository.saveAll(seats);

    return true;
  }
}
