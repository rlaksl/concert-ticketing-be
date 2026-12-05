package com.ticket.domain.concert.repository;

import com.ticket.domain.concert.entity.Concert;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class ConcertRepositoryTest {

  @Autowired
  private ConcertRepository concertRepository;

  @Test
  @DisplayName("출처와 외부 ID가 모두 같으면 공연을 찾는다")
  void findBySourceAndExternalId_found() {
    Concert saved = concertRepository.save(Concert.builder()
        .title("테스트 공연")
        .source("KOPIS")
        .externalId("PF000001")
        .build());

    Optional<Concert> found = concertRepository.findBySourceAndExternalId("KOPIS", "PF000001");

    assertThat(found).isPresent();
    assertThat(found.get().getId()).isEqualTo(saved.getId());
  }

  @Test
  @DisplayName("외부 ID가 같아도 출처가 다르면 찾지 않는다")
  void findBySourceAndExternalId_differentSource() {
    concertRepository.save(Concert.builder()
        .title("테스트 공연")
        .source("KOPIS")
        .externalId("PF000001")
        .build());

    Optional<Concert> found = concertRepository.findBySourceAndExternalId("OTHER", "PF000001");

    assertThat(found).isEmpty();
  }
}
