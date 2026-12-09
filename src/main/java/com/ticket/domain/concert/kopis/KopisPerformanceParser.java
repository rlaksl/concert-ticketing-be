package com.ticket.domain.concert.kopis;

import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class KopisPerformanceParser {

  private static final DateTimeFormatter KOPIS_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");

  public List<KopisPerformance> parseList(String xml) {
    Document document = parse(xml);

    Element root = document.getDocumentElement();
    String returnCode = text(root, "returncode");
    if (returnCode != null) {
      throw new KopisApiException(
          "KOPIS 오류 응답: returncode=" + returnCode + ", errmsg=" + text(root, "errmsg"));
    }

    NodeList items = document.getElementsByTagName("db");

    List<KopisPerformance> performances = new ArrayList<>();
    for (int i = 0; i < items.getLength(); i++) {
      Element item = (Element) items.item(i);
      performances.add(new KopisPerformance(
          text(item, "mt20id"),
          text(item, "prfnm"),
          text(item, "fcltynm"),
          date(item, "prfpdfrom"),
          date(item, "prfpdto"),
          text(item, "genrenm")
      ));
    }
    return performances;
  }

  public List<KopisBookingLink> parseBookingLinks(String xml) {
    Document document = parse(xml);
    throwIfError(document.getDocumentElement());

    NodeList relates = document.getElementsByTagName("relate");
    List<KopisBookingLink> links = new ArrayList<>();
    for (int i = 0; i < relates.getLength(); i++) {
      Element relate = (Element) relates.item(i);
      String name = text(relate, "relatenm");
      String url = text(relate, "relateurl");
      if (name != null && isWebUrl(url)) {
        links.add(new KopisBookingLink(name, url));
      }
    }
    return links;
  }

  // 화면에서 href로 쓰이므로 javascript: 등 다른 스킴은 저장하지 않는다
  private boolean isWebUrl(String url) {
    if (url == null) {
      return false;
    }
    String lower = url.toLowerCase(Locale.ROOT);
    return lower.startsWith("https://") || lower.startsWith("http://");
  }

  private void throwIfError(Element root) {
    String returnCode = text(root, "returncode");
    if (returnCode != null) {
      throw new KopisApiException(
          "KOPIS 오류 응답: returncode=" + returnCode + ", errmsg=" + text(root, "errmsg"));
    }
  }

  private Document parse(String xml) {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      // 외부 응답에 DOCTYPE이 들어오면 거부한다 (XXE 공격 방지)
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    } catch (ParserConfigurationException | SAXException | IOException e) {
      throw new IllegalStateException("KOPIS 응답 XML을 해석할 수 없습니다.", e);
    }
  }

  // 태그가 없거나 값이 비어 있으면 null (화면에서 대체 문구로 처리)
  private String text(Element item, String tag) {
    NodeList nodes = item.getElementsByTagName(tag);
    if (nodes.getLength() == 0) {
      return null;
    }
    String value = nodes.item(0).getTextContent().trim();
    return value.isEmpty() ? null : value;
  }

  private LocalDate date(Element item, String tag) {
    String value = text(item, tag);
    return value == null ? null : LocalDate.parse(value, KOPIS_DATE);
  }
}
