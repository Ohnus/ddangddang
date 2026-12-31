#!/usr/bin/env bash
# 배포 서버의 저장소 루트에서 실행한다.
#   bash load-test/server.sh on      측정용 DB로 바꾼다. 처음이면 DB와 더미 데이터도 만든다.
#   bash load-test/server.sh verify  측정한 경매의 정합성을 검사한다.
#   bash load-test/server.sh off     실제 서비스로 되돌린다.
set -euo pipefail

DB=ddangddang_load

prod() {
  docker compose --env-file .env -f infra/docker-compose.prod.yml "$@"
}

# 비밀번호는 MySQL 컨테이너 안에 있는 값을 쓴다. 화면이나 명령 기록에 남지 않는다.
sql() {
  prod exec -T mysql sh -c "MYSQL_PWD=\"\$MYSQL_ROOT_PASSWORD\" mysql -uroot --default-character-set=utf8mb4 $*"
}

case "${1:-}" in
  on)
    echo "1/3 측정용 DB 준비"
    echo "CREATE DATABASE IF NOT EXISTS $DB;" | sql
    prod exec -T mysql sh -c "MYSQL_PWD=\"\$MYSQL_ROOT_PASSWORD\" mysql -uroot -e \"GRANT ALL PRIVILEGES ON $DB.* TO '\$MYSQL_USER'@'%'\""

    echo "2/3 백엔드를 측정용 DB로 다시 시작 (테이블은 백엔드가 만든다)"
    prod -f load-test/docker-compose.load.yml up -d --wait --no-deps backend

    echo "3/3 더미 데이터 확인"
    if [ "$(echo "SELECT COUNT(*) FROM member;" | sql -N $DB)" = "0" ]; then
      sql $DB < load-test/seed.sql
    fi
    echo "SELECT (SELECT COUNT(*) FROM member) AS 회원, (SELECT COUNT(*) FROM auction) AS 경매, (SELECT COUNT(*) FROM bid) AS 입찰;" | sql -t $DB
    echo "측정 모드입니다. 끝나면 반드시 off를 실행하세요."
    ;;
  verify)
    sql -t $DB < load-test/verify.sql
    ;;
  off)
    prod up -d --wait --no-deps backend
    echo "실제 서비스로 되돌렸습니다."
    ;;
  *)
    echo "사용법: bash load-test/server.sh on | verify | off"
    exit 1
    ;;
esac
