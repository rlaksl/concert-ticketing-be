package com.ticket.domain.concert.kopis;

import com.ticket.global.config.KopisProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "KOPIS_SERVICE_KEY", matches = ".+")
class KopisClientLiveTest {

  @Test
  @DisplayName("실제 KOPIS에서 공연 목록 XML을 받는다")
  void fetchPerformanceListXml_returnsPerformances() {
    KopisProperties properties = new KopisProperties();
    properties.setBaseUrl("https://kopis.or.kr/openApi/restful");
    properties.setServiceKey(System.getenv("KOPIS_SERVICE_KEY"));
    KopisClient client = new KopisClient(RestClient.builder(), properties);

    String xml = client.fetchPerformanceListXml(
        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 1, 5);

    List<KopisPerformance> performances = new KopisPerformanceParser().parseList(xml);
    performances.forEach(System.out::println);

    assertThat(performances).hasSize(5);
    assertThat(performances.get(0).externalId()).startsWith("PF");
    assertThat(performances.get(0).title()).isNotBlank();
  }
}
