package com.ticket.domain.concert.service;

import com.ticket.domain.concert.dto.BookingLinkResponse;
import com.ticket.domain.concert.entity.Concert;
import com.ticket.domain.concert.repository.ConcertBookingLinkRepository;
import com.ticket.domain.concert.repository.ConcertRepository;
import com.ticket.global.exception.CustomException;
import com.ticket.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConcertService {

  private final ConcertRepository concertRepository;
  private final ConcertBookingLinkRepository bookingLinkRepository;

  // 공연 전체 조회
  public List<Concert> getAllConcerts() {
    return concertRepository.findAll();
  }

  // 공연 단건 조회
  public Concert getConcert(Long concertId) {
    return concertRepository.findById(concertId)
        .orElseThrow(() -> new CustomException(ErrorCode.CONCERT_NOT_FOUND));
  }

  // 공연의 공식 예매처 목록
  public List<BookingLinkResponse> getBookingLinks(Long concertId) {
    getConcert(concertId); // 없는 공연이면 CONCERT_NOT_FOUND
    return bookingLinkRepository.findByConcertId(concertId).stream()
        .map(BookingLinkResponse::from)
        .toList();
  }
}
