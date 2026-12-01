# 동일 좌석 19,000명 경합 검증

서로 다른 테스트 사용자 19,000명이 같은 좌석에 한 번씩 예약을 요청했습니다. 예약 성공은 1건이었고, MySQL에서 최종 임시 점유자가 한 명인 것을 확인했습니다.

## 결과 원본

| 파일 | 내용 |
| --- | --- |
| [burst-results.jtl](burst-results.jtl) | 19,000건의 요청 시작 시각, 응답까지 걸린 시간, HTTP 상태 코드 |
| [burst-summary.json](burst-summary.json) | 사용자 수, 연결 준비 수, 요청 시작 간격, 최대 응답 대기 수 |
| [db-verification.txt](db-verification.txt) | 테스트 사용자 수와 시험 종료 시점의 좌석 상태, 점유자, 버전 |
| [burst-19000.jmx](burst-19000.jmx) | JMeter 실행 계획 |
| [gated-burst.groovy](gated-burst.groovy), [TightGatedSeatBurst.java](TightGatedSeatBurst.java) | 연결을 미리 열고 시작 신호를 공유한 JMeter 실행 코드 |

| 확인 항목 | 값 |
| --- | ---: |
| 서로 다른 사용자 | 19,000명 |
| 시작 신호 전에 연결된 소켓 | 19,000개 |
| 첫 요청과 마지막 요청의 시작 간격 | 2.88초 |
| 클라이언트에서 관측한 최대 동시 응답 대기 | 18,935건 |
| HTTP 응답 | 19,000건 |
| HTTP `200` | 1건 |
| HTTP `409` | 18,999건 |
| HTTP `500` 및 연결 오류 | 0건 |
| MySQL 최종 임시 점유자 | 1명 |

JTL의 `409`는 이미 점유된 좌석에 대한 예상 응답이며, JMeter 리포트에서는 HTTP 오류로 집계됩니다. 실행 코드가 기록하는 값은 시작 시각, HTTP 상태 수신까지의 시간, 응답 코드입니다. 바이트 수와 연결 시간 등 수집하지 않은 JTL 열에는 기본값이 들어 있습니다.

## JMeter 리포트 화면

그래프에서 `PASS 0.01%`로 표시된 응답은 예약 성공 1건입니다. 나머지 18,999건은 모두 예상한 좌석 경합 응답인 `409`였습니다. 화면의 APDEX에는 JMeter 기본 응답 시간 기준이 적용되어 있습니다.

![동일 좌석 19,000명 경합 검증의 JMeter 대시보드](jmeter-dashboard.png)

## 실행 조건

- 격리된 로컬 Docker에서 예매 서버는 Java 17, 요청 발생기는 Java 21과 JMeter 5.6.3을 사용했습니다. 저장소는 MySQL 8.4와 Redis 8을 사용했습니다.
- 동일 좌석 경합 시험에서 회차별 입장 정원을 19,000명, 입장 토큰 유효 시간을 60분으로 설정했습니다. Tomcat의 연결 상한은 24,000개, 요청 처리 스레드 상한은 64개였으며, HikariCP 연결 풀 상한은 32개였습니다.
- 테스트 계정과 로그인 토큰을 미리 준비하고, 각 사용자의 입장 토큰은 대기열 API에서 발급받았습니다. 좌석 1번을 예매 가능한 상태로 초기화한 뒤, 입장한 각 사용자가 해당 좌석의 일반 예약 API를 한 번씩 호출했습니다.
- 서로 다른 사용자의 TCP 연결 19,000개가 준비된 뒤, JMeter의 JSR223 샘플러에서 시작 신호를 보냈습니다. 요청 시작 간격과 최대 응답 대기 수는 클라이언트에서 측정했습니다.

## 리포트 생성

JMeter 5.6.3의 `bin` 경로에 실행 명령이 등록돼 있다면, 원본 JTL로 HTML 리포트를 만들 수 있습니다.

```bash
jmeter -g burst-results.jtl -o report
```

같은 구성을 실행하려면 Java 21로 샘플러를 컴파일하고, 실행 환경에 JAR과 유효한 테스트 토큰을 제공합니다.

```bash
javac -encoding UTF-8 -d classes TightGatedSeatBurst.java
jar --create --file gate.jar -C classes .
```

실행 시 JMeter 컨테이너에는 샘플러 JAR을 `/gate.jar`에, 계획과 Groovy 파일을 `/scripts`에, 입력과 출력 디렉터리를 `/run-result`에 연결했습니다. `/run-result/admitted.csv`는 헤더 없이 각 행에 로그인 토큰과 대기열에서 발급받은 입장 토큰을 담습니다. 이 파일은 시험 환경에서 별도로 준비합니다. 샘플러가 호출하는 서버 주소는 `ticket-burst-app:18080`입니다.

```bash
java -Xmx1200m -jar /jmeter/bin/ApacheJMeter.jar -n \
  -t /scripts/burst-19000.jmx \
  -Jburst.dir=/run-result \
  -Jburst.script=/scripts/gated-burst.groovy \
  -Jburst.sampler=TightGatedSeatBurst \
  -j /run-result/jmeter.log
```
