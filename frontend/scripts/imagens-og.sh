#!/bin/sh
# Gera as imagens de compartilhamento (public/og/*.png, 1200 × 630) com Chromium headless em container, a partir das
# amostras reais da API em scripts/amostras/. Rodar de novo quando o desenho dos gráficos ou as amostras mudarem.
# Uso: frontend/scripts/imagens-og.sh
set -eu

cd "$(dirname "$0")/.."
mkdir -p public/og
html=$(mktemp -d)
trap 'rm -rf "$html"' EXIT

docker run --rm --user "$(id -u):$(id -g)" -v "$PWD":/app -v "$html":/html -w /app node:22-alpine \
  node scripts/imagens-og.mjs /html
docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp --entrypoint node -e NODE_PATH=/usr/src/app/node_modules \
  -v "$html":/html:ro -v "$PWD/scripts":/scripts:ro -v "$PWD/public/og":/out \
  zenika/alpine-chrome:with-puppeteer /scripts/capturar-og.cjs /html /out
