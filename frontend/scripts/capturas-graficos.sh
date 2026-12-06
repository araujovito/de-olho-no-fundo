#!/bin/sh
# Gera o catálogo dos gráficos (HTML estático com as amostras reais) e captura PNG de cada um, em computador e em
# celular (390 px), com Chromium headless em container. Nada disso vai para o build do site.
# Uso: frontend/scripts/capturas-graficos.sh [pasta-dos-png]   (padrão: ~/Documents/de-olho-no-fundo-capturas)
set -eu

cd "$(dirname "$0")/.."
destino=${1:-"$HOME/Documents/de-olho-no-fundo-capturas"}
mkdir -p "$destino"
html=$(mktemp -d)
trap 'rm -rf "$html"' EXIT

docker run --rm --user "$(id -u):$(id -g)" -v "$PWD":/app -v "$html":/html -w /app node:22-alpine \
  node scripts/catalogo-graficos.mjs /html
docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp --entrypoint node -e NODE_PATH=/usr/src/app/node_modules \
  -v "$html":/html:ro -v "$PWD/scripts":/scripts:ro -v "$destino":/out \
  zenika/alpine-chrome:with-puppeteer /scripts/capturar-graficos.cjs /html /out
# A dica (hover e teclado) de cada gráfico, em PNG recortado: viz-*-hover.png e viz-*-teclado.png.
docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp --entrypoint node -e NODE_PATH=/usr/src/app/node_modules \
  -v "$html":/html:ro -v "$PWD/scripts":/scripts:ro -v "$destino":/out \
  zenika/alpine-chrome:with-puppeteer /scripts/capturar-dicas.cjs /html /out
