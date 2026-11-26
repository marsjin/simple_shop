# 构建阶段：使用 Maven + JDK 21 编译并打包
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY pom.xml .
COPY src ./src
# 跳过测试（测试在 CI 中执行），产物为可执行 jar
RUN mvn -B -q -DskipTests package

# 运行阶段：仅保留 JRE，减小镜像体积
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# 非 root 运行，降低容器逃逸风险
RUN addgroup -S app && adduser -S app -G app \
    && mkdir -p /app/uploads && chown -R app:app /app

COPY --from=build /build/target/*.jar /app/app.jar
RUN chown app:app /app/app.jar

# demo 样例图随镜像打包：导入演示数据后，商品引用的 /uploads/demo/*.jpg 可正常访问
COPY --chown=app:app uploads/demo /app/uploads/demo

USER app
EXPOSE 8080

# 通过环境变量注入数据库与 JWT 配置（见 docker-compose.yml）
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
