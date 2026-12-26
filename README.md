# ResumePlus

ResumePlus 提供在线简历编辑、PDF 导出、分享、职位投递、招聘和平台管理。Java 后端负责业务接口、认证和资源权限，AI 多轮对话由配套的 Python 服务提供。

## 环境准备

运行后端需准备下列环境。只运行前端静态页不能完成登录或业务操作。

| 依赖 | 要求 / 说明 |
| --- | --- |
| JDK | 17 |
| Maven | 能构建本项目父 POM 与三个模块 |
| MySQL | 8.0；准备与实体及表设计相符的数据库 |
| Redis | 本地或可访问实例，认证与库号正确 |
| Node.js | 配套前端要求 `^22.18.0 || >=24.12.0` |
| Chromium | 仅 PDF 所需，版本应匹配 Playwright |
| 中文字体 | Linux PDF 需可用中文字体及浏览器系统依赖 |

开发默认配置位于 [application-dev.yml](server/src/main/resources/application-dev.yml)，生产配置位于 [application-prod.yml](server/src/main/resources/application-prod.yml)。物理字段和索引见[数据库设计](docs/后端架构.md#5-数据库与-redis-数据设计)，本地数据库记录不随仓库提供。

## 本地启动

### 1. 配置连接

开发默认使用 dev profile。根据本机环境设置数据库、Redis 连接，可使用以下 Spring 环境变量覆盖配置。

| 环境变量 | 配置含义 |
| --- | --- |
| SPRING_DATASOURCE_URL | JDBC URL 与目标库 |
| SPRING_DATASOURCE_USERNAME / PASSWORD | 数据库认证 |
| SPRING_DATA_REDIS_HOST / PORT / PASSWORD / DATABASE | Redis 地址、认证与库号 |
| UPLOAD_DIR | 头像上传根目录，默认 `./uploads` |
| RESUME_PRINT_PAGE_URL | 打印页，默认 `http://localhost:5173/print/resume` |

上传相对路径以服务工作目录为基准；切换启动位置时应确认文件目录。敏感值由本机环境或受保护的部署配置提供。

本机 Redis 使用已有的 `redis-7.2-local`，地址为 `127.0.0.1:6379`。启动前确认 MySQL 业务库和 Redis 已就绪。

启用 AI 助手时，Java 和 Python 连接同一数据库。按[数据库结构快照](docs/assets/architecture/database-schema.json)准备五张 AI 表以及 `resume_ai_conversation` 和 `resume_ai_suggestion`。Java 查询 `ai_run` 和 `ai_conversation`，管理简历、会话绑定和模块建议。Python 读写五张 AI 表，包括清理消息所需的 `DELETE`。三端需同步部署。

<details>
<summary>MySQL 8 新建模块建议表（仅缺表时执行）</summary>

```sql
CREATE TABLE resume_ai_suggestion (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL,
 resume_id BIGINT NOT NULL,
 conversation_id BIGINT NOT NULL,
 request_id VARCHAR(36) NOT NULL,
 operation VARCHAR(12) NOT NULL,
 content_id BIGINT NULL,
 module_type INT NULL,
 payload JSON NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 INDEX ix_suggestion_request(request_id),
 INDEX ix_suggestion_owner(user_id,resume_id,conversation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

升级时移除旧表 `resume_version`、`resume_ai_stage` 和字段 `resume.ai_version_seq`、`ai_run.publication_pending`。旧版数据不导入建议表。保留正式简历、会话、消息及投递快照。

</details>

两端配置相同的 `AI_INTERNAL_SERVICE_TOKEN`。Java 的 `AI_SERVICE_BASE_URL` 默认指向 `http://127.0.0.1:8000`。开发环境可在本地 `server/.resumeplus-ai-dev.properties` 中配置，勿提交凭证。

### 2. 构建并运行后端

在本仓库根目录先安装内部模块，再从 server 启动。

```bash
mvn install -DskipTests
cd server
mvn spring-boot:run
```

服务默认监听 `http://localhost:8080`。MySQL 和 Redis 应先就绪；Java 修改后重新构建并重启进程生效。

### 3. 启动配套服务

启用 AI 助手时，先按 [Python 启动说明](../ResumePlusAI/README.md) 运行单 Worker 服务。

两个仓库并排放置时，在组合工作区根目录另开终端运行前端。

```bash
cd ResumePlusFront
npm ci
npm run dev
```

页面默认 `http://localhost:5173`，浏览器 API 默认加 `/api`，Vite 转发后移除前缀；配置详见[前端 README](../ResumePlusFront/README.md)。

## PDF 配置

由运行后端的同一系统用户，在 server 目录提前安装匹配的无头 Chromium。

```bash
mvn exec:java "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install chromium --only-shell"
```

Linux 还需浏览器系统依赖和中文字体。配置 PLAYWRIGHT_BROWSERS_PATH 时，安装与服务运行使用相同路径；应用不会在导出请求中自动下载浏览器。

RESUME_PRINT_PAGE_URL 必须能从后端机器访问。打印页复用前端模板、字体和图片；导出成功返回 PDF 字节流。缺少浏览器或打印页不可用报业务 503，其他渲染异常报业务 500。

## 构建与生产运行

在仓库根目录打包 server，然后使用 prod profile 运行。

```bash
mvn -pl server -am package -DskipTests
java -jar server/target/server-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

生产环境通过变量提供以下配置。dev 和 prod 的默认库名不同，应显式设置 DB_URL。

| 变量 | 作用 |
| --- | --- |
| DB_URL / DB_USERNAME / DB_PASSWORD | 生产数据库连接 |
| REDIS_HOST / REDIS_PORT / REDIS_PASSWORD / REDIS_DB | 生产 Redis |
| JWT_SECRET | JWT 签名密钥 |
| JWT_EXPIRATION / JWT_REFRESH_EXPIRATION | Access/Refresh 有效期，毫秒 |
| UPLOAD_DIR | 可写且持久化的上传目录 |
| RESUME_PRINT_PAGE_URL | 后端可达的前端打印页 |

### 反向代理

前端构建默认使用 `/api/v1`。同机部署时，AI 流式发送与重连接口都需关闭代理缓冲和压缩，读取超时应超过 240 秒。禁止对外开放 Python 端口及内部接口。

```nginx
location /api/v1/ {
    proxy_pass http://127.0.0.1:8080/;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
}
location /ws/ {
    proxy_pass http://127.0.0.1:8080;
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
}
location /uploads/ {
    proxy_pass http://127.0.0.1:8080;
}
location / {
    try_files $uri $uri/ /index.html;
}
```

页面路由和 `/print/resume` 使用 SPA fallback；API 前缀剥离，文件和 WS 路径保持。HTTPS 页面使用 WSS。上传目录与 MySQL 需备份并验证恢复，Redis 会话丢失会影响刷新登录。

当前没有随仓库交付的完整 Docker/Compose、systemd 或 CI 配置；运行拓扑和资源边界见[部署设计](docs/后端架构.md#7-部署与运行设计)。
