FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY api/mvnw api/mvnw.cmd api/pom.xml ./
COPY api/.mvn ./.mvn
COPY api/src ./src
RUN chmod +x mvnw && ./mvnw -q -DskipTests package

FROM eclipse-temurin:25-jre
RUN useradd --system --create-home --uid 10001 polydub
WORKDIR /app
COPY --from=build /src/target/*.jar /app/app.jar
USER polydub
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
