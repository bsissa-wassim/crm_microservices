FROM maven:3.9.6-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY common/pom.xml common/pom.xml
COPY config-server/pom.xml config-server/pom.xml
COPY discovery-server/pom.xml discovery-server/pom.xml
COPY gateway-server/pom.xml gateway-server/pom.xml
COPY user-service/pom.xml user-service/pom.xml
COPY customer-service/pom.xml customer-service/pom.xml
COPY plan-service/pom.xml plan-service/pom.xml
COPY contract-service/pom.xml contract-service/pom.xml
COPY billing-service/pom.xml billing-service/pom.xml
COPY notification-service/pom.xml notification-service/pom.xml
COPY common/src common/src
COPY notification-service/src notification-service/src
RUN --mount=type=cache,id=crm-maven-repository,target=/root/.m2/repository,sharing=locked \
    mvn -B -U -pl notification-service -am clean package -DskipTests

FROM eclipse-temurin:21-jdk
COPY --from=build /workspace/notification-service/target/notification-0.0.1-SNAPSHOT.jar /app/application.jar
ENTRYPOINT ["java", "-jar", "/app/application.jar"]
