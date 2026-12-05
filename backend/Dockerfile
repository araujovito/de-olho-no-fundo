# Semente opcional do repositório Maven. Por padrão é vazia; o CI passa o ~/.m2 já preenchido pelo
# `mvn verify` (--build-context m2=...), para o build da imagem não baixar tudo de novo do Maven Central,
# que limita os IPs dos runners (HTTP 429).
FROM scratch AS m2

FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN --mount=type=bind,from=m2,target=/semente \
    --mount=type=cache,target=/root/.m2 \
    if [ -d /semente/repository ]; then cp -rn /semente/repository /root/.m2/; fi; \
    mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S -G app app
WORKDIR /app
COPY --from=build --chown=app:app /app/target/de-olho-no-fundo.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
