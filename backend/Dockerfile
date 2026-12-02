FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app

COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && MVNW_VERBOSE=true ./mvnw -B dependency:go-offline

COPY src src
RUN ./mvnw -B package -DskipTests \
    && find target -maxdepth 1 -name '*.jar' ! -name '*.original' -exec mv {} /app/app.jar \;

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S fitmanager && adduser -S fitmanager -G fitmanager
COPY --from=build --chown=fitmanager:fitmanager /app/app.jar app.jar

USER fitmanager
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
