FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml lombok.config ./
COPY src ./src
RUN mvn -B -DargLine=-javaagent:/root/.m2/repository/net/bytebuddy/byte-buddy-agent/1.14.1/byte-buddy-agent-1.14.1.jar clean verify

FROM eclipse-temurin:17-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends sqlite3 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /src/target/moskommunalbot.jar /app/bot.jar
COPY src/main/sql/create-tables.sql /app/create-tables.sql
COPY fly-start.sh /app/fly-start.sh
ENTRYPOINT ["/bin/sh", "/app/fly-start.sh"]
