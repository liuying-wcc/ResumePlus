# ResumePlus

ResumePlus 是本机个人简历工作台。Java 负责所有者认证、简历编辑、模板、字典、PDF 及只读 CLI 授权。AI 助手可选，使用本人配置的模型。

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

开发默认配置位于 [application-dev.yml](server/src/main/resources/application-dev.yml)，生产配置位于 [application-prod.yml](server/src/main/resources/application-prod.yml)。开发环境的敏感值放在被 Git 忽略的本地 `server/application-local.yml`，不写入已跟踪的配置文件。物理字段和索引见[数据库设计](docs/后端架构.md#5-数据库与-redis-数据设计)，本地数据库记录不随仓库提供。

## 本地启动

### 1. 配置连接

开发默认使用 dev profile。首次启动前在本机创建 `server/application-local.yml`，填写四个顶层键：`SPRING_DATASOURCE_PASSWORD`、`SPRING_DATA_REDIS_PASSWORD`、`JWT_SECRET`、`AI_INTERNAL_SERVICE_TOKEN`，值只保存在本机。该文件已被 Git 忽略，由 `application-dev.yml` 作为可选配置导入，并为其中的占位符提供值；也可以用同名环境变量提供这些值，或用下列 Spring 环境变量覆盖其他配置。

| 环境变量 | 配置含义 |
| --- | --- |
| SPRING_DATASOURCE_URL | JDBC URL 与目标库 |
| SPRING_DATASOURCE_USERNAME / PASSWORD | 数据库认证 |
| SPRING_DATA_REDIS_HOST / PORT / PASSWORD / DATABASE | Redis 地址、认证与库号 |
| UPLOAD_DIR | 头像上传根目录，默认 `./uploads` |
| RESUME_PRINT_PAGE_URL | 打印页，默认 `http://localhost:5173/print/resume` |

上传相对路径以服务工作目录为基准；切换启动位置时应确认文件目录。敏感值由本地被忽略配置或环境变量提供，不随仓库分发。

本机 Redis 使用已有的 `redis-7.2-local`，地址为 `127.0.0.1:6380`。启动前确认 MySQL 业务库和 Redis 已就绪。

开发环境的 Redis DB 0 只使用 `resumeplus:` 前缀。Java 默认仅监听回环地址。CLI 授权见 [只读客户端](../ResumePlusCLI/README.md)。

启用 AI 助手时，Java 与 Python 使用同一数据库。Python 管理五张 AI 表，Java 管理简历、会话绑定和模块建议。两端配置相同的 `AI_INTERNAL_SERVICE_TOKEN`。Java 的 `AI_SERVICE_BASE_URL` 默认指向 `http://127.0.0.1:8000`。开发环境将该 Token 与其他敏感值统一放在本地 `server/application-local.yml` 中配置，勿提交凭证。

### 2. 构建并运行后端

在本仓库根目录先安装内部模块，在同一目录启动以复用 ./uploads。

```bash
mvn install -DskipTests
java -jar server/target/server-0.0.1-SNAPSHOT.jar
```

服务默认监听 `http://127.0.0.1:8080`。MySQL 和 Redis 应先就绪；Java 修改后重新构建并重启进程生效。

### 3. 启动配套服务

启用 AI 助手时，先按 [Python 启动说明](../ResumePlusAI/README.md) 运行单 Worker 服务。

两个仓库并排放置时，在组合工作区根目录另开终端运行前端。

```bash
cd ResumePlusFront
npm ci --legacy-peer-deps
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
location /uploads/ {
    proxy_pass http://127.0.0.1:8080;
}
location / {
    try_files $uri $uri/ /index.html;
}
```

页面路由和 `/print/resume` 使用 SPA fallback；API 前缀剥离，保留文件路径。上传目录与 MySQL 需备份并验证恢复，Redis 会话丢失会影响刷新登录。

当前没有随仓库交付的完整 Docker/Compose、systemd 或 CI 配置；运行拓扑和资源边界见[部署设计](docs/后端架构.md#7-部署与运行设计)。
