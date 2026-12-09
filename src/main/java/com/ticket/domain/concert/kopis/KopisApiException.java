package com.ticket.domain.concert.kopis;

public class KopisApiException extends RuntimeException {

  // 파서: KOPIS가 오류 응답을 보냈을 때(원인 예외 없음)
  public KopisApiException(String message) {
    super(message);
  }

  // 클라이언트: 요청 자체가 실패했을 때(원래 예외를 원인으로 보관)
  public KopisApiException(String message, Throwable cause) {
    super(message, cause);
  }
}
