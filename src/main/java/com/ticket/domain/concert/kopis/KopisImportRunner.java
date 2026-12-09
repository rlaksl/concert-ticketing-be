package com.ticket.domain.concert.kopis;

import com.ticket.domain.concert.entity.Concert;
import com.ticket.domain.concert.repository.ConcertRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "kopis.import.enabled", havingValue = "true")
public class KopisImportRunner implements ApplicationRunner {

  private static final int IMPORT_ROWS = 5;
  private static final int SEARCH_DAYS = 30;

  private final KopisClient kopisClient;
  private final KopisPerformanceParser parser;
  private final KopisConcertImportService importService;
  private final ConcertRepository concertRepository;

  @Override
  public void run(ApplicationArguments args) {
    List<KopisPerformance> performances;
    try {
      LocalDate from = LocalDate.now();
      String xml = kopisClient.fetchPerformanceListXml(from, from.plusDays(SEARCH_DAYS), 1, IMPORT_ROWS);
      performances = parser.parseList(xml);
    } catch (RuntimeException e) {
      log.warn("KOPIS 공연 수집 실패, 기존 공연으로 계속 진행: {} - {}",
          e.getClass().getSimpleName(), e.getMessage());
      return;
    }

    for (KopisPerformance performance : performances) {
      Concert concert = importService.upsert(performance);
      log.info("KOPIS 공연 저장: externalId={}, id={}", performance.externalId(), concert.getId());
    }
    log.info("KOPIS 공연 수집 완료: {}건", performances.size());

    for (Concert concert : concertRepository.findBySource(KopisConcertImportService.SOURCE)) {
      importBookingLinks(concert);
    }
  }

  private void importBookingLinks(Concert concert) {
    try {
      String xml = kopisClient.fetchPerformanceDetailXml(concert.getExternalId());
      List<KopisBookingLink> links = parser.parseBookingLinks(xml);
      importService.replaceBookingLinks(concert, links);
      log.info("KOPIS 예매처 저장: externalId={}, {}건", concert.getExternalId(), links.size());
    } catch (RuntimeException e) {
      log.warn("KOPIS 예매처 수집 실패, 기존 예매처 유지: externalId={} - {} - {}",
          concert.getExternalId(), e.getClass().getSimpleName(), e.getMessage());
    }
  }
}
