# Builds and runs the Spring Boot game server.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY rules/build.gradle.kts rules/
COPY app/build.gradle.kts app/
RUN ./gradlew --no-daemon -q dependencies > /dev/null
COPY rules rules
COPY app app
RUN ./gradlew --no-daemon -q :app:bootJar -x test

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 game
USER game
WORKDIR /app
COPY --from=build /src/app/build/libs/app-*.jar app.jar
EXPOSE 8080
# Leave room for PostgreSQL and Caddy on a 2 GB server.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=40 -XX:+UseSerialGC"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
