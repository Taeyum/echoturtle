# =====================================================
# EchoTurtle frontend — Multi-stage Dockerfile
# 빌드 컨텍스트: frontend/
#   docker build -t echoturtle-frontend:<tag> \
#                -f frontend/Dockerfile \
#                frontend/
#
# CI 측에서 frontend/.env.production 을 FE_ENV_PRODUCTION 변수로 미리 교체한 뒤
# build context 로 넘긴다 (BE 와 다르게 빌드 타임에 VITE_ 변수 박힘).
# =====================================================

FROM node:22-alpine AS builder
WORKDIR /workspace

COPY package.json package-lock.json ./
RUN npm ci --prefer-offline --no-audit

COPY . .
RUN npm run build

FROM nginx:1.27-alpine
WORKDIR /usr/share/nginx/html

RUN apk add --no-cache tzdata && \
    cp /usr/share/zoneinfo/Asia/Seoul /etc/localtime && \
    echo "Asia/Seoul" > /etc/timezone

COPY --from=builder /workspace/dist/ /usr/share/nginx/html/
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost/healthz || exit 1

CMD ["nginx", "-g", "daemon off;"]
