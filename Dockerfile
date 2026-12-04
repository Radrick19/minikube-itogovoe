FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn -B -ntp package

FROM eclipse-temurin:21-jdk-alpine AS runtime
RUN jlink --add-modules java.desktop,java.instrument,java.management,java.naming,java.net.http,java.security.jgss,java.sql,jdk.crypto.ec,jdk.management \
    --strip-debug --no-header-files --no-man-pages --compress=zip-9 --output /jre

FROM alpine:3.23
RUN apk add --no-cache ca-certificates libstdc++
WORKDIR /app
COPY --from=runtime /jre /jre
COPY --from=build /build/target/sentiment-api-1.0.0.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["/jre/bin/java", "-XX:MaxRAMPercentage=65.0", "-jar", "app.jar"]
