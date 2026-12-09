-- ddl-auto=update는 기존 컬럼의 NOT NULL을 해제하지 않는다.
-- 이 변경 이전에 만들어진 concerts 테이블에서 한 번 실행한다.
-- genre, source, external_id, venue, start_date, end_date 컬럼과
-- uk_concerts_source_external_id 제약은 앱 시작 시 update가 추가한다.
ALTER TABLE concerts MODIFY COLUMN artist VARCHAR(100) NULL;