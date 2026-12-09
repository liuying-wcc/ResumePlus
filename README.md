# ResumePlus

ResumePlus 是一个在线简历与招聘流程项目，覆盖简历制作、规则诊断、职位投递、招聘处理和平台管理。求职者可以维护结构化内容、切换模板、导出 PDF 和分享；招聘者可以完成企业认证、发布职位、处理投递并安排面试。

后端位于本仓库，前端配套项目为 `ResumePlusFront`。当前诊断和润色使用离线规则，支付流程为模拟支付。目标扩展为求职者 Agent 诊断与润色，以及招聘者的简历质量和 JD 匹配报告，详见[智能分析设计](docs/后端架构.md#43-简历智能诊断润色与岗位匹配)。

## 项目功能

项目以三类登录角色组成业务闭环，公开分享和公共数据可由访客访问。

| 角色 | 主要功能 |
| --- | --- |
| 求职者 | 六类简历内容、模板与置顶、实时预览、自动保存、PDF、密码分享、规则评分与润色、职位搜索、投递和面试查看 |
| 招聘者 | 企业草稿与认证、职位维护、上下架、投递接收箱、快照、收藏与反馈、面试邀约、企业会员权益 |
| 管理员 | 指标仪表盘、用户冻结、企业审核、全站职位、模板、字典和子管理员职能 |
| 访客 | 注册登录、公开模板/职位/字典、满足密码和期限条件的分享 |

业务按账户、简历、诊断、企业职位、投递面试、会员、消息和管理八组组织。

![系统功能组成](docs/assets/architecture/business-modules.drawio.png)

投递时保存内容和模板快照，原简历后续编辑不会改变已投递版本。分享和 PDF 则读取当前内容，适合展示和下载最新简历。

### 核心能力

以下能力反映当前实现，实际验收范围见架构中的测试与限制章节。

| 能力 | 实现特点 |
| --- | --- |
| 内容与样式分离 | 六类模块 JSON 独立于模板布局、颜色和字体 |
| 编辑保存 | 模块与元信息分别保存，脏数据修订号、队列及失败状态 |
| 简历展示与导出 | 编辑预览、分享、投递快照与 PDF 使用一致的排版 |
| 投递版本固定 | application 与快照在数据库事务内写入 |
| 双 Token 会话 | Access/Refresh 分工，Lua 并发轮换、登出撤销 |
| 角色与数据权限 | 路径角色、管理员职能、资源归属和业务资格分层检查 |
| 权益消费 | 模板、置顶、职位数、日查看额度及 AI 额度 |
| 消息通知 | MySQL 持久化、Redis 未读计数、WebSocket 在线通知 |

## 总体架构

前端使用 Vue，负责页面展示和交互；后端使用 Spring Boot，提供业务接口和实时通知。MySQL 保存业务数据，Redis 保存验证码、会话和计数。

![系统总体架构](docs/assets/architecture/system-overview.drawio.png)

后端为单个可执行服务，负责访问 MySQL 和 Redis。组件关系及后端分层见[总体架构设计](docs/后端架构.md#2-总体架构设计)。

## 工程结构

仓库目录按基础工具、数据载体与业务服务组织。

```text
ResumePlus/
├── common/                     通用结果、异常、上下文和工具
├── pojo/                       实体、DTO、VO、枚举、JSON 配置
├── server/
│   ├── src/main/java/          控制器、服务、仓储、Mapper、安全与配置
│   ├── src/main/resources/     环境配置、Mapper SQL、Lua 脚本
│   └── src/test/               单元与部分集成测试
├── docs/
│   ├── 后端架构.md             系统设计与数据模型
│   ├── assets/architecture/    架构、流程、时序和 ER 配图
│   └── 参考/                   历史设计、开发记录和学习材料
└── pom.xml                     多模块依赖与构建配置
```

主要调用链为 Controller → Service → Repository → Mapper。现有部分用户服务直接调用 Mapper；具体模块职责、事务和数据关系见[后端架构](docs/后端架构.md)。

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

### 2. 构建并运行后端

在本仓库根目录先安装内部模块，再从 server 启动。

```bash
mvn install -DskipTests
cd server
mvn spring-boot:run
```

服务默认监听 `http://localhost:8080`。MySQL 和 Redis 应先就绪；Java 修改后重新构建并重启进程生效。

### 3. 运行配套前端

两个仓库并排放置时，在组合工作区根目录另开终端运行前端。

```bash
cd ResumePlusFront
npm ci
npm run dev
```

页面默认 `http://localhost:5173`，浏览器 API 默认加 `/api`，Vite 转发后移除前缀；配置详见[前端 README](../ResumePlusFront/README.md)。

### 4. 检查服务

验证码可作为包含 Redis 的基本检查，随后应执行真实登录和角色页面操作。

```bash
curl http://localhost:8080/auth/captcha
```

预期 JSON code 为 200，data 含 captchaKey 与 captchaImage。Knife4j 依赖存在，但安全配置没有匿名放行 `/doc.html` 和 OpenAPI 路径，不能默认匿名打开。

本地 Redis 使用 Docker 中的 Redis 7.2 容器，通过 Docker Desktop 的 Containers 页面管理。已创建的 `redis-7.2` 容器可用 `docker start redis-7.2` 启动；后端启动前确认容器运行，连接地址、端口、认证与库号同开发配置一致。数据保存在 `redis-data` 数据卷中，清理容器时应保留该数据卷。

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

前端构建默认使用 `/api/v1`。下例展示同机部署的路径分工，域名、TLS 和静态目录按环境配置。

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

## 测试与排障

后端测试在仓库根执行。跳过测试的打包命令不代表测试通过。

```bash
mvn -pl server -am test
```

仅验证本次详情、隐私与错误合同，可在开发 MySQL/Redis 就绪后执行以下命令。接口测试启动独立随机端口实例，创建专属测试记录并在结束后清理，不重用真实用户数据；未显式启用 resumeplus.apiTests 时跳过该集成测试。

```bash
mvn -pl server -am test -Dtest=ChangedApiIntegrationTest,SnapshotContactsTest,ErrorContractTest,SecurityDependencyTest -Dresumeplus.apiTests=true -Dsurefire.failIfNoSpecifiedTests=false
```

Refresh 会话测试需 TEST_REDIS_PORT 指向专用测试 Redis，缺失时跳过。现有 ResumeService 测试的初始模块数断言仍需与六模块实现核对；测试覆盖和业务验收矩阵见[测试章节](docs/后端架构.md#8-测试与质量验证)。

常见故障可先按下面的依赖定位。

| 现象 | 检查方向 |
| --- | --- |
| 验证码失败 | Redis 连通性、认证、后端日志 |
| 页面刷新收到 401 JSON | API/页面代理边界和 history fallback |
| HTTP 200 但业务未成功 | JSON code/message 与页面处理 |
| 图片不可见 | 上传工作目录、权限、持久化和 `/uploads` 路径 |
| PDF 失败 | Chromium、字体、打印页、图片资源和超时 |
| 消息未读或多标签异常 | 未读键回源/TTL、单用户 WS 映射 |

## 当前范围与文档

简历文件导出仅支持 PDF，不支持 Word 或其他文件格式，也不将其他格式导出列为待开发功能。

招聘者投递详情已使用招聘者接口；响应按手机号权益、求职者隐私设置和企业认证条件净化快照。求职者可通过隐私设置接口读取和保存手机号、地址可见性。异常处理按请求解析、参数校验、业务、认证授权、数据访问与依赖、系统兜底六组组织，通过 ErrorCode 统一返回 HTTP 状态与业务码。

当前仍存在诊断内容版本、部分表映射和计数等已知问题，详见[问题清单](docs/后端架构.md#已知问题与后续能力)。企业屏蔽、隐私设置前端入口、真实支付/退款、竞争力分析、大模型及跨实例消息分发尚未完成。

各文档分别说明系统设计、运行部署和页面使用方式。

| 文档 | 内容 |
| --- | --- |
| [后端架构](docs/后端架构.md) | 九章系统设计、业务流程、角色权限、完整表设计及 Redis 数据 |
| [前端 README](../ResumePlusFront/README.md) | 安装、构建、联调与静态部署 |
| [页面与交互](../ResumePlusFront/docs/页面与交互.md) | 页面功能、操作与接口映射、界面结构与视觉 |

跨仓库链接按两个仓库并排放置的工作区布局编写。配图为本地 PNG，包含可编辑 draw.io 数据；多页源图稿位于 [resumeplus-architecture.drawio](docs/assets/architecture/resumeplus-architecture.drawio)。历史设计、开发记录与学习资料在 docs/参考/，其阅读基准以各文件为准。

## 许可证

当前仓库未包含 LICENSE 文件，尚未明确项目的开源授权条款。
