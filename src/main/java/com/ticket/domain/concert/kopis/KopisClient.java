package com.ticket.domain.concert.kopis;

import com.ticket.global.config.KopisProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Component
public class KopisClient {

  private final RestClient restClient;
  private final KopisProperties properties;

  public KopisClient(RestClient.Builder builder, KopisProperties properties) {
    this.restClient = builder.baseUrl(properties.getBaseUrl()).build();
    this.properties = properties;
  }

  public String fetchPerformanceListXml(LocalDate from, LocalDate to, int page, int rows) {
    try {
      byte[] body = restClient.get()
          .uri(uriBuilder -> uriBuilder.path("/pblprfr")
              .queryParam("service", properties.getServiceKey())
              .queryParam("stdate", from.format(DateTimeFormatter.BASIC_ISO_DATE))
              .queryParam("eddate", to.format(DateTimeFormatter.BASIC_ISO_DATE))
              .queryParam("cpage", page)
              .queryParam("rows", rows)
              .build())
          .retrieve()
          .body(byte[].class);
      // KOPIS는 Content-Type에 charset을 주지 않으므로 XML 선언에 적힌 UTF-8로 직접 해석
      return new String(body, StandardCharsets.UTF_8);
    } catch (RestClientException e) {
      throw new KopisApiException("KOPIS 요청에 실패했습니다.", e);
    }
  }

  public String fetchPerformanceDetailXml(String externalId) {
    try {
      byte[] body = restClient.get()
          .uri(uriBuilder -> uriBuilder.path("/pblprfr/{externalId}")
              .queryParam("service", properties.getServiceKey())
              .build(externalId))
          .retrieve()
          .body(byte[].class);
      return new String(body, StandardCharsets.UTF_8);
    } catch (RestClientException e) {
      throw new KopisApiException("KOPIS 상세 요청에 실패했습니다.", e);
    }
  }
}
