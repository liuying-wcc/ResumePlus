# ResumePlus 后端

本机个人简历工作台后端（Java 17 / Spring Boot / Maven / MySQL 8.0 / Redis），负责认证、简历编辑、模板、字典、PDF 导出。

## 环境与配置

- 依赖：JDK 17、Maven、MySQL 8.0、Redis（本地默认 `127.0.0.1:6380`）。
- 首次启动前创建被 Git 忽略的 `server/application-local.yml`，填写 `SPRING_DATASOURCE_PASSWORD`、`SPRING_DATA_REDIS_PASSWORD`、`JWT_SECRET`、`AI_INTERNAL_SERVICE_TOKEN` 与可选的 `AI_CRYPTO_MASTER_KEY`（32 字节 Base64 或 64 位十六进制，独立于 `JWT_SECRET`，用于 AES-256-GCM 加密本机保存的 AI API Key；未配置时不影响非 AI 启动，也可通过同名环境变量传入）。
- 常用覆盖变量：`SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATA_REDIS_HOST` / `PORT` / `DATABASE`、`UPLOAD_DIR`（默认 `./uploads`）、`RESUME_PRINT_PAGE_URL`（默认 `http://localhost:5173/print/resume`）、`AI_SERVICE_BASE_URL`（默认 `http://127.0.0.1:8000`）。

## 快速启动

在 `ResumePlus` 根目录执行（服务监听 `http://127.0.0.1:8080`）：

```bash
mvn install -DskipTests
java -jar server/target/server-0.0.1-SNAPSHOT.jar
```

配套前端和 AI 服务启动方式见 [前端 README](../ResumePlusFront/README.md) 与 [AI README](../ResumePlusAI/README.md)。

## PDF 导出环境（可选）

在 `server` 目录安装匹配的无头 Chromium（Linux 需额外安装中文字体与浏览器系统依赖）：

```bash
mvn exec:java "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install chromium --only-shell"
```

## 数据库迁移

**V3 为破坏性升级。** 先停止写入，确认唯一有效所有者，完整备份并在隔离库验证迁移和恢复。V3 仅保留该账号及其简历，删除其他账号、对应简历和旧平台表。请先核对[数据范围和回退方式](../docs/ResumePlus-个人求职工作台重构方案.md#data)。旧 CLI、分享与审计表不再可用。

使用 `server` 模块的 `flyway-maven-plugin` 手动执行，脚本位于 `server/src/main/resources/db/migration/`（当前存量库为 `V1`，后续新增 `V2__描述.sql`、`V3__描述.sql`，不改历史脚本）。

在 `ResumePlus/server` 目录下执行：

```powershell
# 首次标记现有库为 V1 基线（仅执行一次）
mvn flyway:baseline "-Dflyway.password=你的数据库密码"

# 查看迁移状态 / 执行迁移
mvn flyway:info "-Dflyway.password=你的数据库密码"
mvn flyway:migrate "-Dflyway.password=你的数据库密码"
```

非默认库或账号可追加 `"-Dflyway.url=..."` 与 `"-Dflyway.user=..."`。

## 构建与生产运行

```bash
mvn -pl server -am package -DskipTests
java -jar server/target/server-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

生产环境变量：`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`、`REDIS_DB`、`JWT_SECRET`、`JWT_EXPIRATION`、`JWT_REFRESH_EXPIRATION`、`UPLOAD_DIR`、`RESUME_PRINT_PAGE_URL`。

反向代理需将 `/api/v1/` 转发至 `http://127.0.0.1:8080/`（AI 流式接口关闭缓冲与压缩，超时 > 240s），`/uploads/` 转发至 `http://127.0.0.1:8080`，前端路由配置 SPA fallback；禁止对外暴露 Python 端口及内部接口。

## 文档导航

- [后端架构](docs/后端架构.md)：系统机制、数据库与 Redis 设计、部署与技术问题清单。

## 私人岗位

按 [Flyway 迁移说明](server/src/main/resources/db/migration/README.md) 确认 V1 基线和 V2 岗位结构，再按上述要求执行 V3。已标记基线的库无需重复标记。V2 依赖既有简历表。岗位归属及写入幂等见 [后端架构](docs/后端架构.md)。
