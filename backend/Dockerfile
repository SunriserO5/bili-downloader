FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /workspace/backend
COPY backend/pom.xml .
RUN mvn -B dependency:go-offline

COPY backend/src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg ca-certificates \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY --from=build /workspace/backend/target/*.jar app.jar

ENV SERVER_PORT=8080
ENV BILI_TEMP_DIR=/tmp/bili-downloader

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
