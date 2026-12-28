# One Dockerfile for both services: docker build --build-arg MODULE=api .
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /src
COPY pom.xml ./
COPY common/pom.xml common/
COPY api/pom.xml api/
COPY processor/pom.xml processor/
COPY common/src common/src
COPY api/src/main api/src/main
COPY processor/src/main processor/src/main
RUN --mount=type=cache,target=/root/.m2 mvn -q -B -pl ${MODULE} -am package -Dmaven.test.skip=true \
 && cp ${MODULE}/target/${MODULE}-*.jar /app.jar

FROM eclipse-temurin:21-jre-alpine
RUN apk upgrade --no-cache && adduser -D -u 10001 rx
USER 10001
COPY --from=build /app.jar /app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "/app.jar"]
