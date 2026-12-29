# 1) 빌드: JDK로 실행 파일(jar)을 만든다.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
RUN ./gradlew bootJar --no-daemon

# 2) 실행: 빌드 도구 없이 실행에 필요한 것만 담는다.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system app && mkdir uploads && chown app uploads
COPY --from=build /app/build/libs/*.jar app.jar
USER app
ENTRYPOINT ["java", "-Duser.timezone=Asia/Seoul", "-jar", "app.jar"]
# 시간대: 빠지면 서버가 UTC로 돌아 마감 시각이 9시간 어긋남.
# USER app: 관리자(root)가 아닌 계정으로 실행해, 뚫렸을 때의 피해를 줄임.