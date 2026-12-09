package com.ticket.domain.concert.kopis;

import com.ticket.domain.concert.entity.Concert;
import com.ticket.domain.concert.entity.ConcertBookingLink;
import com.ticket.domain.concert.repository.ConcertBookingLinkRepository;
import com.ticket.domain.concert.repository.ConcertRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class KopisConcertImportService {

  static final String SOURCE = "KOPIS";

  private final ConcertRepository concertRepository;

  private final ConcertBookingLinkRepository bookingLinkRepository;

  @Transactional
  public Concert upsert(KopisPerformance performance) {
    return concertRepository.findBySourceAndExternalId(SOURCE, performance.externalId())
        .map(concert -> {
          concert.updateExternalInfo(performance.title(), performance.genre(),
              performance.venue(), performance.startDate(), performance.endDate());
          return concert;
        })
        .orElseGet(() -> concertRepository.save(Concert.builder()
            .source(SOURCE)
            .externalId(performance.externalId())
            .title(performance.title())
            .genre(performance.genre())
            .venue(performance.venue())
            .startDate(performance.startDate())
            .endDate(performance.endDate())
            .build()));
  }

  @Transactional
  public void replaceBookingLinks(Concert concert, List<KopisBookingLink> links) {
    bookingLinkRepository.deleteByConcertId(concert.getId());
    bookingLinkRepository.saveAll(links.stream()
        .map(link -> new ConcertBookingLink(concert, link.name(), link.url()))
        .toList());
  }
}
