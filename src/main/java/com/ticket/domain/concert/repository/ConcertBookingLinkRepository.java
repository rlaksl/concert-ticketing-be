package com.ticket.domain.concert.repository;

import com.ticket.domain.concert.entity.ConcertBookingLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConcertBookingLinkRepository extends JpaRepository<ConcertBookingLink, Long> {

  List<ConcertBookingLink> findByConcertId(Long concertId);

  void deleteByConcertId(Long concertId);
}
