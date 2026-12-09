package com.ticket.domain.concert.kopis;

import com.ticket.global.config.KopisProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KopisClientTest {

  @Test
  @DisplayName("요청이 실패해도 예외에 서비스키가 남지 않는다")
  void fetchPerformanceListXml_hidesServiceKeyOnFailure() {
    KopisProperties properties = new KopisProperties();
    properties.setBaseUrl("http://localhost:1"); // 열려 있지 않은 포트 → 연결 실패
    properties.setServiceKey("TEST-SECRET-KEY");
    KopisClient client = new KopisClient(RestClient.builder(), properties);

    assertThatThrownBy(() -> client.fetchPerformanceListXml(
        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 1, 5))
        .isInstanceOf(KopisApiException.class)
        .hasMessageNotContaining("TEST-SECRET-KEY");
  }

  @Test
  @DisplayName("상세 요청이 실패해도 예외에 서비스키가 남지 않는다")
  void fetchPerformanceDetailXml_hidesServiceKeyOnFailure() {
    KopisProperties properties = new KopisProperties();
    properties.setBaseUrl("http://localhost:1");
    properties.setServiceKey("TEST-SECRET-KEY");
    KopisClient client = new KopisClient(RestClient.builder(), properties);

    assertThatThrownBy(() -> client.fetchPerformanceDetailXml("PF308259"))
        .isInstanceOf(KopisApiException.class)
        .hasMessageNotContaining("TEST-SECRET-KEY");
  }
}
