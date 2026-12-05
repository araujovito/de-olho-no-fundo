# Imagem de produção da página (frontend/), usada pelo compose.aws.yaml.
# A página não gera o servidor "standalone" do Next (exigiria mudar a configuração dela),
# então a imagem final leva as dependências de produção e roda "next start".
FROM node:22-alpine AS build
WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# Endereço público, usado nas páginas que o build já deixa prontas (/sobre, /en/about, 404). Vazio = 127.0.0.1.
ARG FUNDO_SITE_URL=""
RUN npm run build && npm prune --omit=dev

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1
COPY --from=build --chown=node:node /app/package.json ./
COPY --from=build --chown=node:node /app/node_modules node_modules
COPY --from=build --chown=node:node /app/.next .next
COPY --from=build --chown=node:node /app/public public
USER node
EXPOSE 3000
# O script "start" do package.json escuta só em 127.0.0.1; no container precisa ser 0.0.0.0.
CMD ["node_modules/.bin/next", "start", "--hostname", "0.0.0.0", "--port", "3000"]
