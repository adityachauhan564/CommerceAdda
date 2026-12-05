# syntax=docker/dockerfile:1.7

FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

COPY contracts/common-events ./contracts/common-events
RUN mvn -B -f contracts/common-events/pom.xml install -DskipTests

COPY services/inventory-service/pom.xml ./services/inventory-service/pom.xml
RUN mvn -B -f services/inventory-service/pom.xml dependency:resolve -DincludeScope=runtime

COPY services/inventory-service/src ./services/inventory-service/src
RUN mvn -B -f services/inventory-service/pom.xml package -Dmaven.test.skip=true \
    && cp services/inventory-service/target/*.jar /workspace/app.jar

FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S commerceadda && adduser -S commerceadda -G commerceadda
WORKDIR /app

COPY --from=builder --chown=commerceadda:commerceadda /workspace/app.jar ./app.jar
USER commerceadda

ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"
EXPOSE 8084

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8084/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
