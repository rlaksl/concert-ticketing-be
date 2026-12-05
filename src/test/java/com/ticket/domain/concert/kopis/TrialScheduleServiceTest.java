package com.ticket.domain.concert.kopis;

import com.ticket.domain.concert.entity.Concert;
import com.ticket.domain.concert.entity.ConcertSchedule;
import com.ticket.domain.concert.repository.ConcertRepository;
import com.ticket.domain.concert.repository.ConcertScheduleRepository;
import com.ticket.domain.seat.repository.SeatRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(TrialScheduleService.class)
class TrialScheduleServiceTest {

  @Autowired
  private TrialScheduleService trialScheduleService;

  @Autowired
  private ConcertRepository concertRepository;

  @Autowired
  private ConcertScheduleRepository scheduleRepository;

  @Autowired
  private SeatRepository seatRepository;

  @Autowired
  private TestEntityManager entityManager;

  @Test
  @DisplayName("회차가 없는 KOPIS 공연에 체험 회차 1개와 좌석 30개를 만든다")
  void createIfAbsent_createsScheduleAndSeats() {
    Concert concert = saveKopisConcert("PF000001");

    boolean created = trialScheduleService.createIfAbsent("PF000001");
    entityManager.flush();
    entityManager.clear();

    List<ConcertSchedule> schedules = scheduleRepository.findByConcertIdOrderByConcertAtAsc(concert.getId());
    assertThat(created).isTrue();
    assertThat(schedules).hasSize(1);
    assertThat(schedules.get(0).getConcertAt()).isEqualTo(TrialScheduleService.TRIAL_CONCERT_AT);
    assertThat(schedules.get(0).getTotalSeats()).isEqualTo(30);
    assertThat(seatRepository.count()).isEqualTo(30);
  }

  @Test
  @DisplayName("같은 공연으로 다시 실행하면 건너뛰고 회차 1개와 좌석 30개를 유지한다")
  void createIfAbsent_skipsWhenScheduleExists() {
    Concert concert = saveKopisConcert("PF000001");
    trialScheduleService.createIfAbsent("PF000001");
    entityManager.flush();
    entityManager.clear();

    boolean createdAgain = trialScheduleService.createIfAbsent("PF000001");
    entityManager.flush();
    entityManager.clear();

    assertThat(createdAgain).isFalse();
    assertThat(scheduleRepository.findByConcertIdOrderByConcertAtAsc(concert.getId())).hasSize(1);
    assertThat(seatRepository.count()).isEqualTo(30);
  }

  @Test
  @DisplayName("없는 KOPIS 공연이면 예외를 던지고 아무것도 만들지 않는다")
  void createIfAbsent_throwsWhenConcertNotFound() {
    assertThatThrownBy(() -> trialScheduleService.createIfAbsent("PF999999"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("PF999999");

    assertThat(scheduleRepository.count()).isZero();
    assertThat(seatRepository.count()).isZero();
  }

  private Concert saveKopisConcert(String externalId) {
    return concertRepository.save(
        Concert.builder()
            .source(KopisConcertImportService.SOURCE)
            .externalId(externalId)
            .title("테스트 공연")
            .build()
    );
  }
}
