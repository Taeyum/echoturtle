#!/bin/bash
# =====================================================
# Let's Encrypt deploy hook for echoturtle mosquitto
#
# certbot 가 echoturtle.kr 인증서를 갱신했을 때 mosquitto 컨테이너에 새 인증서를 반영한다.
#
# 설치 (한 번):
#   sudo ln -s /home/ubuntu/S14P31C205/backend/monolithic-app/scripts/letsencrypt-mosquitto-deploy.sh \
#              /etc/letsencrypt/renewal-hooks/deploy/mosquitto.sh
#
# certbot 가 갱신 직후 RENEWED_LINEAGE 환경변수를 세팅한 채로 모든 deploy 훅을 실행한다.
# echoturtle.kr 외의 도메인이 갱신될 때는 일찍 종료한다.
#
# 운영 로직:
#   1) /etc/letsencrypt/live/echoturtle.kr 의 새 인증서를 deref 복사해서 mosquitto/certs/ 에 덮어쓰기
#   2) mosquitto 컨테이너 user (uid 1883) 가 읽을 수 있도록 권한 조정
#   3) docker restart 로 mosquitto 가 새 인증서를 적재
#      (mosquitto 2.0.x 는 SIGHUP 에서 TLS 인증서 reload 가 보장되지 않아 restart 사용)
#
# @since 2026-05
# =====================================================
set -euo pipefail

TARGET_DOMAIN="echoturtle.kr"
LIVE_DIR="/etc/letsencrypt/live/${TARGET_DOMAIN}"
DEST_DIR="/home/ubuntu/S14P31C205/backend/monolithic-app/mosquitto/certs"
MOSQUITTO_CONTAINER="echoturtle-mosquitto-prod"
MOSQUITTO_UID=1883
MOSQUITTO_GID=1883

# certbot deploy 훅은 RENEWED_LINEAGE 를 세팅한다 (e.g. /etc/letsencrypt/live/echoturtle.kr)
# 다른 도메인 갱신이면 조용히 종료한다.
if [[ -n "${RENEWED_LINEAGE:-}" && "${RENEWED_LINEAGE}" != "${LIVE_DIR}" ]]; then
    exit 0
fi

# 인증서 디렉토리가 존재하지 않으면 실패하지 말고 종료 (echoturtle.kr 만 갱신될 때 적용되도록)
if [[ ! -d "${LIVE_DIR}" ]]; then
    logger -t letsencrypt-mosquitto "live dir not found: ${LIVE_DIR} — skipping"
    exit 0
fi

# 인증서 복사 (symlink deref)
cp -L "${LIVE_DIR}/fullchain.pem" "${DEST_DIR}/fullchain.pem.tmp"
cp -L "${LIVE_DIR}/privkey.pem"   "${DEST_DIR}/privkey.pem.tmp"
chown "${MOSQUITTO_UID}:${MOSQUITTO_GID}" "${DEST_DIR}/fullchain.pem.tmp" "${DEST_DIR}/privkey.pem.tmp"
chmod 0644 "${DEST_DIR}/fullchain.pem.tmp"
chmod 0640 "${DEST_DIR}/privkey.pem.tmp"
mv "${DEST_DIR}/fullchain.pem.tmp" "${DEST_DIR}/fullchain.pem"
mv "${DEST_DIR}/privkey.pem.tmp"   "${DEST_DIR}/privkey.pem"

# mosquitto 컨테이너 재기동 — TLS 인증서 reload
# 컨테이너가 떠 있을 때만 restart, 없으면 다음 compose up 까지 새 인증서가 자연스럽게 마운트됨
if docker ps --format '{{.Names}}' | grep -q "^${MOSQUITTO_CONTAINER}$"; then
    docker restart "${MOSQUITTO_CONTAINER}" >/dev/null
    logger -t letsencrypt-mosquitto "rotated certs and restarted ${MOSQUITTO_CONTAINER}"
else
    logger -t letsencrypt-mosquitto "certs rotated, ${MOSQUITTO_CONTAINER} not running"
fi
