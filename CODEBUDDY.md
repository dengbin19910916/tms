# CODEBUDDY.md

This file provides guidance to CodeBuddy Code when working with code in this repository.

## 项目概述

`tms` 是一个基于 Spring Boot 4.1 / Java 26 的微服务（group `io.xxx`，artifact `tms`）。仓库当前处于早期阶段——只包含 Spring Boot Initializer 生成的脚手架和一组精心挑选的依赖，尚未编写任何业务代码。下文描述的技术栈应作为后续新增首批模块时的目标基础。

## 构建与运行

项目自带 Maven Wrapper（`./mvnw` / `mvnw.cmd`），需要 Java 26。

```bash
# 运行应用（默认激活 dev profile）
./mvnw spring-boot:run

# 仅编译
./mvnw compile

# 打包
./mvnw package

# 运行全部测试
./mvnw test

# 运行单个测试类
./mvnw test -Dtest=TmsApplicationTests

# 运行单个测试方法
./mvnw test -Dtest=TmsApplicationTests#contextLoads

# GraalVM 原生镜像构建（需要 GraalVM 25+）
./mvnw native:compile -Pnative
./mvnw test -PnativeTest
```

Lombok 在 `maven-compiler-plugin` 的 `default-compile` 与 `default-testCompile` 两个执行中均注册为注解处理器，并由 `spring-boot-maven-plugin` 从重新打包的 jar 中排除。

Protobuf 源码由 `io.github.ascopes:protobuf-maven-plugin` 编译输出到 `src/main/generated`，再通过 `build-helper-maven-plugin` 将该目录加入源码根。生成代码不应手动编辑。

## 架构与技术栈

这是一个单模块 Spring Boot 应用（入口 `io.xxx.tms.TmsApplication`），定位为云原生服务。已配置（未必已实现）的能力包括：

- **Web**：Spring WebMVC 监听 `18001`（HTTP），Spring gRPC server 监听 `9090`，开启响应压缩，开启虚拟线程（`spring.threads.virtual.enabled=true`）。
- **配置来源**：Consul config（`optional:consul:`，yaml 格式，挂在 `tms` context 下）和 HashiCorp Vault（`optional:vault://`，dev 环境默认关闭）。Vault database backend 已接好，用于动态数据库凭据。
- **服务发现**：Consul discovery，注册到 `guangzhou` zone；Spring Cloud LoadBalancer 配置为 zone-preference。
- **持久层**：MySQL，使用 MyBatis-Plus（`mybatis-plus-spring-boot4-starter`）+ MyBatis Spring Boot Starter；Flyway 迁移脚本放在 `src/main/resources/db/migration`。SQL 日志通过 p6spy / datasource-proxy / flexy-pool（gavlyukovskiy starters）链路。注意：MyBatis-Flex 在版本号属性中存在，但在 pom 中被注释掉，实际采用 MyBatis-Plus。
- **缓存**：Caffeine（本地）缓存名为 `views`、`release_views`（`maximumSize=1000, expireAfterWrite=60m, recordStats`）；Redis（Lettuce 连接池）也在 classpath 上。
- **搜索**：Spring Data Elasticsearch。
- **消息**：Apache Pulsar（`spring-boot-starter-pulsar`）以及 Spring Integration（grpc、http、jdbc、mail、redis 模块）。
- **调度**：Quartz（`spring-boot-starter-quartz`）与 JobRunr（`jobrunr-spring-boot-4-starter`），后者使用 SQL 后台 job server（5 个 worker，虚拟线程，dev 环境开启 dashboard）。
- **HTTP 客户端**：Spring Cloud OpenFeign + Resilience4j 熔断/重试/超时（分组启用）。`application-dev.yaml` 中预配置了 `search-recommend-service` 熔断组。同时可用 RestClient。
- **可观测性**：OpenTelemetry 通过 OTLP HTTP 上报 trace（端点在 `application-dev.yaml`），Micrometer + Prometheus，Spring Boot Actuator 暴露全部端点，logstash 结构化日志写入 `log/app.log`。
- **API 文档**：springdoc-openapi（dev 环境 开启 Swagger UI）。
- **其他**：Spring Mail、Spring Cache 抽象、Spring Boot DevTools（runtime）、Caffeine、commons-pool2、fastjson2、hutool-all、redisson。

### Profile

- `application.yaml` — 基础配置，默认激活 `dev` profile。
- `application-dev.yaml` — 本地基础设施（MySQL `cms` schema 在 `localhost:3306`、Redis `127.0.0.1`、Vault 关闭、OTLP 端点 `localhost:4318`），开启 Swagger/JobRunr dashboard，自定义线程池（`views`、`words`），外部 gRPC 端点（`hello.grpc.address`、`audience.grpc.address`）。

### 默认 JSON / 地区

Jackson 配置为 `zh_CN`、`GMT+8`、`yyyy-MM-dd HH:mm:ss`、`non_null` 包含策略。Spring messages basename 为 `i18n/messages`。

## 目录结构

```
src/main/java/io/xxx/tms/        # 应用代码（目前仅 TmsApplication.java）
src/main/proto/                   # .proto 源码，编译输出到 src/main/generated
src/main/generated/               # protobuf-maven-plugin 输出（git 忽略的生成代码）
src/main/resources/
  application.yaml                # 基础配置
  application-dev.yaml            # dev profile
  db/migration/                   # Flyway SQL 迁移脚本
  graphql/                        # GraphQL schema（Spring for GraphQL 在 classpath）
  static/, templates/             # 静态资源 / 视图模板
src/test/java/io/xxx/tms/         # 测试
```

## 值得了解的约定

- 默认激活的 Spring profile 为 `dev`——本地 MySQL、Redis、OTLP collector 需按 `application-dev.yaml` 中的地址可达。
- 服务端口：`18001`（HTTP）、`9090`（gRPC）。
- Consul discovery tag 中包含联系邮箱（`ben.deng@walmart.com`）；新增服务元数据时应保留此模式。
- 缓存名 `views`、`release_views` 与线程池名 `views`、`words` 已在配置中引用，应视为保留名。
