package com.ticket.domain.concert.kopis;

import com.ticket.domain.concert.entity.Concert;
import com.ticket.domain.concert.entity.ConcertBookingLink;
import com.ticket.domain.concert.repository.ConcertBookingLinkRepository;
import com.ticket.domain.concert.repository.ConcertRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(KopisConcertImportService.class)
class KopisConcertImportServiceTest {

  @Autowired
  private KopisConcertImportService importService;

  @Autowired
  private ConcertRepository concertRepository;

  @Autowired
  private TestEntityManager entityManager;

  @Autowired
  private ConcertBookingLinkRepository bookingLinkRepository;

  @Test
  @DisplayName("처음 받은 공연은 KOPIS 출처로 새로 저장한다")
  void upsert_insertsNewConcert() {
    importService.upsert(performance("PF000001", "첫 제목", "공연장A"));

    Concert saved = concertRepository
        .findBySourceAndExternalId(KopisConcertImportService.SOURCE, "PF000001")
        .orElseThrow();
    assertThat(saved.getTitle()).isEqualTo("첫 제목");
    assertThat(saved.getVenue()).isEqualTo("공연장A");
    assertThat(saved.getArtist()).isNull();
  }

  @Test
  @DisplayName("같은 외부 ID를 다시 받으면 새 행 없이 기존 공연을 갱신한다")
  void upsert_updatesExistingConcert() {
    Concert first = importService.upsert(performance("PF000001", "첫 제목", "공연장A"));
    long countAfterFirst = concertRepository.count();

    importService.upsert(performance("PF000001", "바뀐 제목", "공연장B"));
    entityManager.flush();
    entityManager.clear();

    Concert updated = concertRepository.findById(first.getId()).orElseThrow();
    assertThat(concertRepository.count()).isEqualTo(countAfterFirst);
    assertThat(updated.getTitle()).isEqualTo("바뀐 제목");
    assertThat(updated.getVenue()).isEqualTo("공연장B");
  }

  @Test
  @DisplayName("예매처를 다시 받으면 기존 목록을 새 목록으로 교체한다")
  void replaceBookingLinks_replacesExistingLinks() {
    Concert concert = importService.upsert(performance("PF000001", "제목", "공연장A"));
    importService.replaceBookingLinks(concert, List.of(
        new KopisBookingLink("예매처A", "https://a.example"),
        new KopisBookingLink("예매처B", "https://b.example")));

    importService.replaceBookingLinks(concert, List.of(
        new KopisBookingLink("예매처C", "https://c.example")));
    entityManager.flush();
    entityManager.clear();

    List<ConcertBookingLink> links = bookingLinkRepository.findByConcertId(concert.getId());
    assertThat(links).extracting(ConcertBookingLink::getName).containsExactly("예매처C");
  }

  private KopisPerformance performance(String externalId, String title, String venue) {
    return new KopisPerformance(externalId, title, venue,
        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "대중음악");
  }
}
