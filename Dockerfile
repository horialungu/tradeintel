# One multi-stage Dockerfile for every service: docker compose passes the module name as MODULE.
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /workspace
COPY pom.xml .
COPY discovery-server/pom.xml discovery-server/
COPY gateway-service/pom.xml gateway-service/
COPY user-service/pom.xml user-service/
COPY commodity-service/pom.xml commodity-service/
COPY rag-service/pom.xml rag-service/
COPY assistant-service/pom.xml assistant-service/
RUN mvn -B -q -pl ${MODULE} -am dependency:go-offline
COPY discovery-server/src discovery-server/src
COPY gateway-service/src gateway-service/src
COPY user-service/src user-service/src
COPY commodity-service/src commodity-service/src
COPY rag-service/src rag-service/src
COPY assistant-service/src assistant-service/src
RUN mvn -B -q -pl ${MODULE} -am package -DskipTests \
 && cp ${MODULE}/target/${MODULE}-*.jar /workspace/app.jar

FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app app \
 && mkdir -p /data && chown -R app:app /data
USER app
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
