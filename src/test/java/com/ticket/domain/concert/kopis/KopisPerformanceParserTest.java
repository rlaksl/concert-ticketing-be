package com.ticket.domain.concert.kopis;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KopisPerformanceParserTest {

  private final KopisPerformanceParser parser = new KopisPerformanceParser();

  @Test
  @DisplayName("공연 목록 XML에서 필요한 필드를 읽는다")
  void parseList_readsFields() {
    String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <dbs><db>
                  <mt20id>PF308236</mt20id><prfnm>이시현 피아노 리사이틀</prfnm>
                  <prfpdfrom>2026.12.26</prfpdfrom><prfpdto>2026.12.26</prfpdto>
                  <fcltynm>예술의전당 [서울]</fcltynm><genrenm>서양음악(클래식)</genrenm>
                </db><db>
                  <mt20id>PF308216</mt20id><prfnm>Human &amp; AI</prfnm>
                </db></dbs>
                """;

    List<KopisPerformance> result = parser.parseList(xml);

    assertThat(result).hasSize(2);
    assertThat(result.get(0).externalId()).isEqualTo("PF308236");
    assertThat(result.get(0).startDate()).isEqualTo(LocalDate.of(2026, 12, 26));
    assertThat(result.get(1).title()).isEqualTo("Human & AI");
    assertThat(result.get(1).venue()).isNull();
    assertThat(result.get(1).startDate()).isNull();
  }

  @Test
  @DisplayName("KOPIS 오류 응답이면 예외를 던진다")
  void parseList_throwsOnErrorResponse() {
    String xml = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <dbs><db><returncode>02</returncode><errmsg>SERVICE KEY IS NOT REGISTERED ERROR</errmsg><responsetime>2026-12-04 16:47:09</responsetime></db></dbs>
        """;

    assertThatThrownBy(() -> parser.parseList(xml))
        .isInstanceOf(KopisApiException.class)
        .hasMessageContaining("02")
        .hasMessageContaining("SERVICE KEY IS NOT REGISTERED ERROR");
  }

  @Test
  @DisplayName("상세 XML에서 웹 주소인 예매처만 읽는다")
  void parseBookingLinks_readsWebLinksOnly() {
    String xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <dbs><db><mt20id>PF308259</mt20id><relates>
          <relate><relatenm>네이버N예약</relatenm><relateurl>https://booking.naver.com/a</relateurl></relate>
          <relate><relatenm>놀유니버스</relatenm><relateurl>http://ticket.interpark.com/b</relateurl></relate>
          <relate><relatenm>주소 없음</relatenm></relate>
          <relate><relatenm>위험한 주소</relatenm><relateurl>javascript:alert(1)</relateurl></relate>
        </relates></db></dbs>
        """;

    List<KopisBookingLink> result = parser.parseBookingLinks(xml);

    assertThat(result).containsExactly(
        new KopisBookingLink("네이버N예약", "https://booking.naver.com/a"),
        new KopisBookingLink("놀유니버스", "http://ticket.interpark.com/b")
    );
  }

  @Test
  @DisplayName("예매처가 없으면 빈 목록을 돌려준다")
  void parseBookingLinks_returnsEmptyWhenNoRelates() {
    String xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <dbs><db><mt20id>PF308250</mt20id></db></dbs>
        """;

    assertThat(parser.parseBookingLinks(xml)).isEmpty();
  }
}
