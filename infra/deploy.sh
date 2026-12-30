#!/usr/bin/env bash
# 서버에서 실행하는 배포 스크립트. 코드를 받은 뒤(git pull) 저장소 루트에서 실행한다.
# set -euo pipefail은 중간에 실패하면 바로 멈추라는 뜻이다. 빌드가 실패하면 기존 서비스를 건드리지 않는다.
set -euo pipefail

# 이미지에 빌드 시각을 기록하지 않는다. 기록하면 코드가 그대로여도 새 이미지가 되어 백엔드가 다시 시작된다.
export BUILDX_NO_DEFAULT_ATTESTATIONS=1

prod() {
  docker compose --env-file .env -f infra/docker-compose.prod.yml "$@"
}

echo "1/4 이미지 빌드"
prod build --quiet

echo "2/4 바뀐 컨테이너만 다시 실행"
prod up -d --wait --quiet-pull

echo "3/4 nginx, Prometheus, Grafana 설정 다시 읽기"
prod exec -T nginx nginx -s reload
prod exec -T prometheus promtool check config /etc/prometheus/prometheus.prod.yml
prod exec -T prometheus kill -HUP 1
prod restart grafana
# promtool check config: 설정에 오타가 있으면 배포를 실패로 표시함.
# kill -HUP 1: Prometheus를 끄는 것이 아니라 설정을 다시 읽으라는 신호.
# restart grafana: 시험해 보니 켜 둔 채로는 바뀐 대시보드를 읽지 않음.

echo "4/4 쓰지 않는 이전 이미지 삭제"
docker image prune -f

echo "배포 완료: $(git log -1 --format='%h %s')"