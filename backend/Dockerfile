FROM maven:3.9.9-eclipse-temurin-21-alpine AS build

WORKDIR /workspace

COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests -Daether.connector.basic.threads=2 package

FROM eclipse-temurin:21-jre-alpine

RUN apk upgrade --no-cache && addgroup -g 10001 -S app && adduser -u 10001 -S app -G app

WORKDIR /app

RUN mkdir -p /app/data/local-storage && chown -R 10001:10001 /app/data

COPY --from=build --chown=10001:10001 /workspace/target/rag-cloud-backend.jar /app/app.jar

EXPOSE 8080

USER 10001:10001

HEALTHCHECK --interval=15s --timeout=3s --start-period=25s --retries=3 \
  CMD ["wget", "-q", "-O", "/dev/null", "http://127.0.0.1:8080/health"]

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
