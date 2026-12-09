package com.ticket.domain.concert.repository;

import com.ticket.domain.concert.entity.Concert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConcertRepository extends JpaRepository<Concert, Long> {

  Optional<Concert> findBySourceAndExternalId(String source, String externalId);

  List<Concert> findBySource(String source);
}
