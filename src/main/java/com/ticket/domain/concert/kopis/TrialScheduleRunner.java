package com.ticket.domain.concert.kopis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "trial.schedule.enabled", havingValue = "true")
public class TrialScheduleRunner implements ApplicationRunner {

  private final TrialScheduleService trialScheduleService;

  @Value("${trial.schedule.external-id}")
  private String externalId;

  @Override
  public void run(ApplicationArguments args) {
    if (externalId == null || externalId.isBlank()) {
      log.warn("체험 회차 생성 건너뜀: TRIAL_SCHEDULE_EXTERNAL_ID가 비어 있음");
      return;
    }

    try {
      boolean created = trialScheduleService.createIfAbsent(externalId);
      if (created) {
        log.info("체험 회차 생성 완료: externalId={}", externalId);
      } else {
        log.info("체험 회차가 이미 있어 건너뜀: externalId={}", externalId);
      }
    } catch (IllegalArgumentException e) {
      log.warn("체험 회차 생성 실패, 앱은 계속 실행: {}", e.getMessage());
    }
  }
}
