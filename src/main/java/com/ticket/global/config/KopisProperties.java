package com.ticket.global.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "kopis") // application.properties의 kopis.* 값을 매핑
public class KopisProperties {
  private String baseUrl;
  private String serviceKey;
}
