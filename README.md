# ResumePlus 后端

本机个人简历工作台后端（Java 17 / Spring Boot 3.1.3 / Maven / MySQL 8.0 / Redis 7.2），负责唯一所有者认证、基础简历素材、私人岗位库、正式简历编辑与双层乐观锁、简历模板、PDF 导出、多供应商 AI 模型加密配置及 AI 业务网关。

## 环境与配置

- 依赖：JDK 17、Maven 3.9+、MySQL 8.0（Flyway `V8` 基线）、Redis 7.2（本地默认 `127.0.0.1:6380`）。
- 首次启动前创建被 Git 忽略的 `server/application-local.yml`，填写 `SPRING_DATASOURCE_PASSWORD`、`SPRING_DATA_REDIS_PASSWORD`、`JWT_SECRET`、`AI_INTERNAL_SERVICE_TOKEN` 与可选的 `AI_CRYPTO_MASTER_KEY`（32 字节 Base64 或 64 位十六进制，独立于 `JWT_SECRET`，用于 AES-256-GCM 加密本机保存的 AI API Key；未配置时不影响非 AI 启动，也可通过同名环境变量传入）。
- 常用覆盖变量：`SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATA_REDIS_HOST` / `PORT` / `DATABASE`、`UPLOAD_DIR`（默认 `./uploads`）、`RESUME_PRINT_PAGE_URL`（默认 `http://localhost:5173/print/resume`）、`AI_SERVICE_BASE_URL`（默认 `http://127.0.0.1:8000`）。

## 快速启动与测试

在 `ResumePlus` 根目录执行（服务监听 `http://127.0.0.1:8080`）：

```bash
mvn -pl server -am package -DskipTests
java -jar server/target/server-0.0.1-SNAPSHOT.jar
```

运行测试：

```bash
# 离线单元测试（无需 MySQL / Redis）
mvn -pl server test

# 含真实 MySQL + Redis + 8080 内部接口的端到端回归测试（需已启动依赖，测完自动清理测试数据）
mvn -pl server test -Dlive.db.test=true
```

配套前端和 AI 服务启动方式见 [前端 README](../ResumePlusFront/README.md) 与 [AI README](../ResumePlusAI/README.md)。

## PDF 导出环境（可选）

在 `server` 目录安装匹配的无头 Chromium（Linux 需额外安装中文字体与浏览器系统依赖）：

```bash
mvn exec:java "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install chromium --only-shell"
```

## 数据库迁移（Flyway V1–V8）

使用 `server` 模块的 `flyway-maven-plugin` 手动管理 MySQL 表结构变更（不随应用启动执行），脚本位于 `server/src/main/resources/db/migration/`。当前最新基线为 **`V8`**（共 16 张业务表）；后续变更一律新增 `V9__描述.sql`，严禁修改已执行的历史脚本。

在 `ResumePlus/server` 目录下执行：

```powershell
# 查看迁移状态 / 校验脚本完整性 / 执行待定迁移
mvn flyway:info "-Dflyway.password=你的数据库密码"
mvn flyway:validate "-Dflyway.password=你的数据库密码"
mvn flyway:migrate "-Dflyway.password=你的数据库密码"
```

非默认库或账号可追加 `"-Dflyway.url=..."` 与 `"-Dflyway.user=..."`。

## 构建与生产运行

```bash
mvn -pl server -am package -DskipTests
java -jar server/target/server-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

生产环境变量：`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`、`REDIS_DB`、`JWT_SECRET`、`JWT_EXPIRATION`、`JWT_REFRESH_EXPIRATION`、`UPLOAD_DIR`、`RESUME_PRINT_PAGE_URL`、`AI_INTERNAL_SERVICE_TOKEN`、`AI_CRYPTO_MASTER_KEY`。

反向代理需将 `/api/v1/` 转发至 `http://127.0.0.1:8080/`（AI 流式接口关闭缓冲与压缩，超时 > 240s），`/uploads/` 转发至 `http://127.0.0.1:8080`，前端路由配置 SPA fallback；禁止对外暴露 Python 端口（`8000`）及 `/internal/ai/**` 内部接口。

## 文档导航

- [后端架构](docs/后端架构.md)：系统拓扑、用例图、核心业务时序、AI 隐私与 409 安全采纳、V8 数据模型 ER 与 Redis 缓存机制。
- [开发约定](CLAUDE.md)：后端分层、迁移与测试规范。
