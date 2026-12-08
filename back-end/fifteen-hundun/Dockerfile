# 构建阶段：编译后端并打出 jar
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# 先只拷 pom，依赖层可以缓存，源码改动时不必重新下载依赖
COPY pom.xml ./
COPY docker/settings.xml /root/.m2/settings.xml
RUN mvn -B -q -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package

# 运行阶段：只保留 JRE 与 jar
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar

# 服务器内存有限，限制堆上限；时区与国内使用一致。
# 容器内没有 IPv6 出口：强制走 IPv4，否则访问带 AAAA 记录的网站会先卡在 IPv6 连接上直到超时（影响链接预览）
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Djava.net.preferIPv4Stack=true"
EXPOSE 5757
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
