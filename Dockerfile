# Builds both services from the multi-module project. Pick one with --build-arg MODULE=petcare-app|pet-registry
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY pet-registry/pom.xml pet-registry/
COPY petcare-app/pom.xml petcare-app/
RUN mvn -q -B dependency:go-offline -DskipTests || true
COPY . .
ARG MODULE
RUN mvn -q -B -pl ${MODULE} -am package -DskipTests

FROM eclipse-temurin:21-jre
ARG MODULE
WORKDIR /app
COPY --from=build /src/${MODULE}/target/${MODULE}.jar app.jar
RUN useradd --system app && chown app /app
USER app
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
