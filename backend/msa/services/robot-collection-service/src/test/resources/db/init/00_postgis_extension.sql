-- Integration Test 환경 초기화: PostGIS extension 생성
-- postgis/postgis 이미지는 설치만 되어있고 extension 활성화는 수동으로 해야 한다.
CREATE EXTENSION IF NOT EXISTS postgis;
