FROM amazoncorretto:21.0.13-al2023 AS build
WORKDIR /src
RUN dnf install -y unzip tar && dnf clean all
COPY backend/ .
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -ntp -DskipTests package

FROM amazoncorretto:21.0.13-al2023
WORKDIR /opt/intelli
COPY --from=build --chown=10001:10001 /src/exam-boot/target/intelli-exam.jar app.jar
USER 10001:10001
ENTRYPOINT ["java","-XX:MaxRAMPercentage=60","-jar","app.jar"]
