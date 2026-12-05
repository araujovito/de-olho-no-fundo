#!/bin/sh
# Captura as páginas do site rodando (home, devedores, devedor, divergências, carteira, histórico, look-through,
# comparador, sobre, about, 404) em
# computador (1366 px) e celular (390 px), com Chromium headless em container, e mede JS e HTML transferidos numa
# primeira visita. O site precisa estar acessível a partir da rede Docker indicada.
# Uso: frontend/scripts/capturas-paginas.sh <url-base> [rede-docker] [pasta-dos-png] [prefixo=pag]
#   ex.: capturas-paginas.sh http://frontend:3000 deolho-fundo-pag_default
set -eu

cd "$(dirname "$0")/.."
base=${1:?informe a URL base do site, vista de dentro da rede Docker}
rede=${2:-bridge}
destino=${3:-"$HOME/Documents/de-olho-no-fundo-capturas"}
prefixo=${4:-pag}
mkdir -p "$destino"
docker run --rm --network "$rede" --user "$(id -u):$(id -g)" -e HOME=/tmp --entrypoint node \
  -e NODE_PATH=/usr/src/app/node_modules -v "$PWD/scripts":/scripts:ro -v "$destino":/out \
  zenika/alpine-chrome:with-puppeteer /scripts/capturar-paginas.cjs "$base" /out "$prefixo"
