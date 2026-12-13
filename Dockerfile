FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre

WORKDIR /app
COPY --from=build /app/target/pdf-filler-lib-java-1.0.0.jar app.jar

ENV PORT=8085
ENV APP_DATA_DIR=/app/data

VOLUME ["/app/data"]
EXPOSE 8085

ENTRYPOINT ["java", "-jar", "app.jar"]
