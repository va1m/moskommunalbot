FROM maven:3.10.2-eclipse-temurin-25-noble AS build
WORKDIR /src
COPY pom.xml lombok.config ./
COPY src ./src
RUN mvn -B clean verify

FROM eclipse-temurin:25-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends sqlite3 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /src/target/moskommunalbot.jar /app/bot.jar
COPY src/main/sql/create-tables.sql /app/create-tables.sql
COPY fly-start.sh /app/fly-start.sh
ENTRYPOINT ["/bin/sh", "/app/fly-start.sh"]
