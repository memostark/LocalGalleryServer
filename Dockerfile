# Stage 1: Build the executable Spring Boot JAR
FROM eclipse-temurin:27-jdk-alpine AS build
WORKDIR /workspace

COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew dependencies --no-daemon

COPY src src
RUN ./gradlew bootJar --no-daemon && \
    rm -f build/libs/*-plain.jar && \
    mv build/libs/*.jar build/libs/app.jar

# Stage 2: Runtime image with FFmpeg & FFprobe
FROM eclipse-temurin:27-jre-alpine

# Install latest ffmpeg version using static builds
RUN wget https://johnvansickle.com/ffmpeg/builds/ffmpeg-git-amd64-static.tar.xz && \
    tar xvf ffmpeg*.xz -C /opt && \
    rm ffmpeg*.xz && \
    ln -s /opt/ffmpeg-*-static/ffmpeg /usr/local/bin/ffmpeg && \
    ln -s /opt/ffmpeg-*-static/ffprobe /usr/local/bin/ffprobe

VOLUME /tmp
COPY --from=build /workspace/build/libs/app.jar /app.jar

ENTRYPOINT ["java", "-jar", "/app.jar"]
