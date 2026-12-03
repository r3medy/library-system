# Dedicated build for the discovery-server module. Build context must be the repo root.
FROM maven:3-eclipse-temurin-21 AS build
WORKDIR /app
ARG MODULE=discovery-server

# Poms first for dependency caching.
COPY pom.xml ./
COPY shared/pom.xml shared/
COPY discovery-server/pom.xml discovery-server/
COPY api-gateway/pom.xml api-gateway/
COPY members-service/pom.xml members-service/
COPY books-service/pom.xml books-service/
COPY loans-service/pom.xml loans-service/
COPY fines-service/pom.xml fines-service/

# Sources. Explicit paths keep .env and local target/ out of the image.
COPY shared/src shared/src
COPY discovery-server/src discovery-server/src
COPY api-gateway/src api-gateway/src
COPY members-service/src members-service/src
COPY books-service/src books-service/src
COPY loans-service/src loans-service/src
COPY fines-service/src fines-service/src

RUN mvn -B -pl ${MODULE} -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
ARG MODULE=discovery-server
COPY --from=build /app/${MODULE}/target/${MODULE}-*.jar app.jar
EXPOSE 8761
ENTRYPOINT ["java", "-jar", "app.jar"]
