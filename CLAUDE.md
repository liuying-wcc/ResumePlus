# ResumePlus 后端 —— CLAUDE.md

## 项目概述

ResumePlus 是一个在线简历编辑与 AI 诊断平台的后端服务，基于 Spring Boot 3.1.3 + Java 17 构建。

## 技术栈

- **框架**: Spring Boot 3.1.3
- **语言**: Java 17
- **ORM**: MyBatis-Plus 3.5.5
- **数据库**: MySQL 8.0 + Redis 6.x
- **安全**: Spring Security + JWT
- **文档**: Knife4j 4.5.0 (Swagger)
- **工具**: Hutool 5.8.26, FastJSON2 2.0.48, Lombok, Kaptcha 2.3.2
- **PDF**: Playwright (服务端无头浏览器渲染)

## 项目结构

Maven 多模块，依赖关系：`server → pojo → common`

```
ResumePlus/
├── common/     # 通用工具：UserContext, BaseException, Result, ResultCode
├── pojo/       # 数据载体：entity, enums, dto, vo, config (JSON TypeHandler)
└── server/     # 业务服务（唯一可执行模块）
```

## 分层架构

```
Controller（接收请求 → 返回 Result）
    ↓
Service（业务编排、事务控制）
    ↓
Repository（数据访问封装，继承 MyBatis-Plus IService）
    ↓
Mapper（MyBatis-Plus 接口 + XML）
    ↓
MySQL / Redis
```

- Controller 不做业务逻辑
- Service 不直接操作数据库
- Repository 通过继承 `ServiceImpl<M, T>` 获得通用 CRUD
- JSON 字段通过 `@TableField(typeHandler = JacksonTypeHandler.class)` + 实体 `@TableName(autoResultMap = true)` 自动序列化/反序列化
  - 结构化 JSON（模板样式等）：对应 `Config` 类（如 `ResumeStyleConfig`、`CustomStyleConfig`）
  - 任意结构 JSON（`resume_content.module_data`）：用 `Map<String, Object>`，因为各模块 schema 由前端驱动、结构不同

## 认证体系

Spring Security + JWT 双 Token（Access 2h + Refresh 7d，轮换签发）。

- `SecurityConfig`: 配置过滤器链、URL 权限、无状态会话、密码编码器
- `JwtAuthenticationFilter`: 每个请求拦截 → 校验 typ（拒绝 Refresh 充当 Access）→ 黑名单校验（仅受保护路径，/auth/** 认证接口各自校验请求体凭证）→ 注入 SecurityContext
- `JwtUtils`: `generateAccessToken` / `generateRefreshToken`（typ claim 区分）
- `TokenBlacklistService`: 黑名单写入（登出/改密 revoke）与查询的统一收口
- 登录/注册返回双 Token；`/auth/refresh` 轮换换新（`DEL auth:refresh:{jti}` 原子抢占 + 30s 宽限键兜底多标签页并发）；`/auth/logout` 拉黑 Access + 删当前设备会话；改密码踢掉所有设备会话
- `UserContext`（`ThreadLocal`）: Service 层通过 `UserContext.getUserId()` 获取当前用户
- 三角色 RBAC：`ROLE_ADMIN` / `ROLE_RECRUITER` / `ROLE_APPLICANT`

### 路径权限

```
/auth/**        → permitAll()（refresh/logout 各自校验请求体中的 Refresh Token）
/common/**      → permitAll()
/admin/**       → hasRole("ADMIN")
/recruiter/**   → hasRole("RECRUITER")
/applicant/**   → hasRole("APPLICANT")
其他            → authenticated()
```

## 数据库表（21 张表）

### 用户与权限
`sys_user` / `sys_admin` / `company` / `recruiter` / `applicant`

### 简历管理
`resume`（元数据 + custom_style_json + is_top 置顶标记）/ `resume_content`（module_type + module_data JSON）

### 核心业务
`job` / `application` / `application_snapshot`（快照）/ `interview`

### 支付会员
`sys_product` / `pay_order` / `vip_privilege` / `recruiter_vip_privilege`

### 模板
`template`（config_json → ResumeStyleConfig）

### AI 诊断
`diagnosis`（dimension_scores + advices JSON）/ `compete_stat`（待加）/ `resume_view_log`（待加）

### 消息
`msg_inbox` / `msg_notice`

### 安全分发
`resume_share` / `resume_privacy` / `privacy_blacklist` / `sys_oper_log`（待加）

### 辅助
`sys_dictionary`（**数据字典**：前端下拉选项统一由后端维护，已建表，见下方「数据字典」）

所有表使用逻辑删除：`is_deleted`（0=未删除, 1=删除），MyBatis-Plus 全局配置。

## 简历引擎

内容与展示分离：`resume_content`（JSON 数据）→ `template.config_json`（CSS 变量）→ 前端渲染 / Playwright PDF

6 个模块类型（`ModuleTypeEnum`）：
1. **BASIC** - 基础信息（name, phone, email, location, intent{status,city,position,salary} 等）
2. **WORK** - 工作经历（company, position, startDate, endDate, description(富文本HTML) 等）
3. **EDU** - 教育信息（items[] 包含 school, major, degree, studyType, startDate, endDate；模块根级 honors 为全部教育记录共用的荣誉奖项富文本）
4. **PROJECT** - 项目经历（name, role, url, description(富文本HTML), highlights[] 等）
5. **SKILL** - 专业技能（category, skills[{name, level}] 等）
6. **CUSTOM** - 自定义模块（items[] → { title, content(富文本HTML) }，可加证书/语言/爱好等）

## 统一响应格式

```json
// 成功
{ "code": 200, "message": "success", "data": {} }
// 错误
{ "code": 4001, "message": "简历标题不能为空", "data": null }
// 分页
{ "code": 200, "message": "success", "data": { "records": [], "total": 100, "page": 1, "pageSize": 10 } }
```

对应 `Result.java`（common 模块）+ `GlobalExceptionHandler.java`（handler 包）。

## 枚举速查

| 枚举 | 用途 | 值 |
|------|------|-----|
| `UserTypeEnum` | sys_user.user_type | 1=求职者, 2=招聘者, 3=管理员 |
| `ModuleTypeEnum` | resume_content.module_type | 1=BASIC, 2=WORK, 3=EDU, 4=PROJECT, 5=SKILL |
| `AdminTypeEnum` | sys_admin.admin_type | 0=超级, 1=运营, 2=审核, 3=财务 |
| `ApplicationStatus` | application.status | 1=已投递, 2=筛选中, 3=面试中, 4=已录用, 5=不合适 |
| `JobTypeEnum` | job.job_type | 1=应届生, 2=社招, 3=实习, 4=兼职, 5=海外 |
| `RecruitmentStatusEnum` | job.status | 0=下架, 1=招聘中, 2=暂停 |
| `CompanyAuthStatusEnum` | company.auth_status | 0=未认证(草稿), 1=认证中, 2=已认证, 3=已驳回 |
| `PayTypeEnum` | pay_order.pay_type | 1=支付宝, 2=微信, 3=银行卡 |
| `OrderStatusEnum` | pay_order.status | 0=未支付, 1=已支付, 2=已取消, 3=退款中, 4=已退款 |

## Redis Key 规范

命名格式：`业务域:子域:标识符`（全小写 + 冒号分隔）

| Key | 类型 | 用途 | 过期 |
|-----|------|------|------|
| `msg:unread:{userId}` | String | 未读消息数 | 30天 |
| `msg:session:{userId}` | ZSet | 会话列表 | 永不过期 |
| `msg:stream:{conversationId}` | List | 最近 50 条消息 | LTRIM |
| `msg:online:{userId}` | String | 在线状态 | 30s |
| `captcha:{uuid}` | String | 验证码 | 5min |
| `auth:blacklist:{jti}` | String | Access Token 黑名单（登出/改密） | Token 剩余有效期 |
| `auth:refresh:{refreshJti}` | String | 每设备 Refresh Token 会话 | 7天 |
| `auth:sessions:{userId}` | Set | 用户全部设备会话集合（改密踢全部） | 7天（滚动续期） |
| `auth:refresh-grace:{旧refreshJti}` | String | 轮换宽限（多标签页并发刷新兜底） | 30s |
| `rate:login:{ip}` | String | 登录限流 | 60s |
| `rate:register:{ip}` | String | 注册限流 | 1h |
| `rate:refresh:{ip}` | String | 刷新 Token 限流 | 60s |
| `diagnosis:{resumeId}` | String | AI 诊断缓存 | 24h |
| `view:resume-daily:{recruiterId}:{yyyyMMdd}` | String | 招聘者每日查看简历计数（权益 dailyResumeLimit） | 1天 |

## AI 诊断

- 评分维度：完整度(25%) + 专业度(20%) + 量化度(25%) + 相关性(15%) + 排版(15%)
- 双通道：大模型 API（主）→ 离线规则引擎（降级，基于 `sys_dictionary` 词库）
- 缓存：`diagnosis` 表缓存 24h，相同简历不重复调用
- SSE 流式推送长任务结果

## PDF 导出

`ResumeExportService`（Playwright 无头 Chromium）：查询 resume + content + template → 构建内联 HTML（模板 configJson → CSS 变量 + **layoutType 三种布局**）→ 打印 A4 PDF → 返回流。已支持：求职意向、CUSTOM 自定义模块、教育经历内部荣誉、工作与项目描述富文本。`ResumeRichText` 按标签与格式白名单净化，保留列表、对齐、缩进和安全链接。AI 诊断本轮未调整。

- 前置条件：`playwright install chromium`（Linux 部署用官方镜像 `mcr.microsoft.com/playwright`）
- 依赖：`com.microsoft.playwright:playwright:1.60.0`
- 注意：1.60.0 的 `PdfOptions.setMargin` 参数是 `com.microsoft.playwright.options.Margin`（不是 `Page.PdfOptions.Margin`）

## 分享

- 表：`resume_share`（`share_code` 主键，一个简历保留一条有效分享）
- 生成：`POST /applicant/resumes/{id}/share` → `ResumeShareService.createShare`（密码 BCrypt 存储）
- 公开查询：`POST /share/query`（`/share/**` 已放行）→ 校验密码/过期 → `view_count+1` → 返回 `{ title, modules, templateConfig }`
- 只返回渲染数据，不泄露 userId 等敏感字段

## 数据字典

前端下拉选项统一由后端维护（`sys_dictionary` 表），避免前端写死，管理后台可增删改全站生效。对应 `SysDictionaryService` + `SysDictionaryController` 挂载于 Common/Admin。

- 表：`sys_dictionary`（type/code/label/sort/is_active，唯一 `(type,code)`，逻辑删除）
- 字典类型：`industry`（行业 24）/ `major`（专业 49）/ `company_scale` / `company_type` / `degree` / `job_degree`
- 接口：`GET /common/dicts`（公开，按 type 分组，仅启用项）→ 前端 `useDictStore` 缓存一次；`/admin/dicts` CRUD（ROLE_ADMIN）
- **存值约定**：企业信息（industry/companyScale/companyType）存**code**，展示时前端 `dictLabel` 翻译；教育专业/学历、职位学历要求存 **label**（简历正文原样展示）
- 原规划「AI 常用动词词库」未实现（AI 不依赖词库）；后续可在本表扩展 `type`（如 `strong_verb`）实现，互不影响

## 企业认证与职位

- 三表：`company`（auth_status 四态）+ `recruiter`（懒建：注册时不建，首次维护企业信息补建）+ `job`
- **企业两步式**：`POST /recruiter/company`（保存草稿，不改状态）→ `POST /recruiter/company/submit`（提交认证，状态置 1）→ 管理员审核 → 2 已认证 / 3 已驳回（带 `reject_reason`）
- **业务规则**：只有 `auth_status=2` 的企业能发布职位；职位默认 `status=1`（招聘中）；**职位数量上限**：免费默认 5 个，VIP 按套餐 `maxJobCount`，超限 4001（`JobServiceImpl.getMaxJobCount`）
- **前端拦截**：`JobListView` 查企业状态显示引导 banner + 禁用「发布职位」；`JobFormView` 进入校验未认证跳企业页；后端 `createJob`/`updateJob` 均校验 `auth_status=2`
- 管理员审核：`GET /admin/companies?status=` + `PUT /admin/companies/{id}/auth`（通过 2 / 驳回 3 + 原因必填）
- 路径权限：`/recruiter/**` → ROLE_RECRUITER，`/admin/**` → ROLE_ADMIN

## 投递闭环

- 三表：`application`（含 `is_favorite` 人才库标记）+ `application_snapshot`（投递瞬间冻结简历，防漂移）+ `interview`
- 投递：`ApplicationService.apply` → 懒建 applicant 行 → 防重复投递 → 写 application（status=1）→ 快照全量模块 + 模板样式
- 快照字段：`resume_data_json`（Map，key=moduleType）+ `style_config_json`（ResumeStyleConfig）—— 前端用 `ResumeRender` 渲染
- 状态流转：2筛选中/3面试中/4已录用/5不合适（5 必填 feedbackMsg）；创建面试自动置投递为面试中
- 公开职位广场：`GET /common/jobs`（仅招聘中，可按 city/keyword 筛）
- 权限：投递详情申请人或招聘者均可看（applicant.user_id / recruiter.user_id 匹配）
- **招聘者权益强制**：招聘者查看投递详情时 → ① 每日查看限额（Redis `view:resume-daily:{recruiterId}:{date}`，免费 20 份/天，VIP 按 `dailyResumeLimit`，超限 4029）② 无 `canViewPhone` 权益时 `candidatePhone` 脱敏为 `138****5678`
- 实体注意：`Application.applicantId`（不是 applicationId）；`ApplicationSnapshot.resumeDataJson`（不是 resumeData）

## AI 诊断

- **纯规则引擎**（`RuleScoreEngine`，离线可跑、确定性、有单测）：完整度25% + 专业度20% + 量化度25% + 相关性15% + 排版15%，总分为加权和
- 结构：`diagnosis` 表（`dimension_scores` + `advices` JSON，JacksonTypeHandler）+ 24h 缓存（最新记录 24h 内直接返回）
- 润色：`AiPolishService` 离线规则（补强动词 + 量化/STAR 建议），`ai_polish_count` 累加
- 接口：`POST /applicant/diagnosis/{id}/score`、`/polish`
- **预留大模型通道**：当前无 LLM 依赖，后续可加 `AiProvider` 实现切换

## 管理后台

- `AdminService`：仪表盘统计 + 用户冻结/解冻（status 0/1，冻结后登录被拦截）+ 全站职位下架 + 模板 CRUD + **管理员管理**
- 端点：`/admin/dashboard`、`/admin/users[/{id}/status]`、`/admin/jobs[/{id}/status]`、`/admin/templates` CRUD、`/admin/admins` CRUD
- 管理员账号：SQL 种子 `admin` / `Admin@123`（`sql/schema_phase7.sql`）+ `sql/schema_admin.sql` 关联为超级管理员
- **管理员职能（sys_admin.admin_type）**：0超级/1运营/2审核/3数据分析师；登录返回 `LoginVO.adminType`；端点用 `@RequireAdminType({...})` 注解 + AOP 校验（`RequireAdminTypeAspect`，超级恒放行，越权抛 403）
  - 超级(0)：全部 + 管理员管理；运营(1)：用户/模板/字典；审核(2)：企业/职位；数据分析师(3)：仅仪表盘
- **仪表盘（DashboardVO 已扩展）**：KPI 卡片 + 近14天注册/投递趋势 + 职位类型/投递状态分布 + 职位城市 TOP + 最新注册用户 + 最新投递（前端 ECharts 渲染）
- 延后项：AI 常用动词词库（sys_dictionary 已建为数据字典，词库类型待扩展）、订单流水（阶段九后）

## 消息通知

- 表：`msg_inbox`（`conversation_id` 为 min_max 排序对，`content` 列）+ `msg_notice`（未读汇总）
- `MsgInboxService`：send / sendSystemMessage / listConversations / listMessages / markRead / unreadCount
- 未读：Redis `msg:unread:{userId}`（30 天 TTL）为读源，`msg_notice` 持久化
- **WebSocket**：`MessageWebSocketHandler` + `WebSocketConfig`，`/ws/message?token=JWT`，`pushToUser(userId, json)` 实时推送；send 后自动推送 `{type:NEW_MESSAGE, unreadCount}`
- 业务联动：招聘者创建面试 → 自动发「面试邀请」站内信给求职者
- 依赖：`spring-boot-starter-websocket`

## 会员支付

- **模拟支付**（不接真实网关）：下单 → `UPDATE pay_order SET status=已支付 WHERE order_no=? AND status=未支付`（条件更新保证幂等）→ 激活权益
- 表：`sys_product`（`privilege_json` → `PrivilegeConfig`）+ `pay_order` + `vip_privilege`（求职者）+ `recruiter_vip_privilege`（招聘者）
- 激活：按套餐续费顺延过期时间 + 累加 AI 额度；`consumeAiCredit` 用原子条件更新 `ai_credits-1 WHERE ai_credits>0`
- AI 润色联动：VIP 用户每次润色扣 1 点额度，不足抛 4001
- **权益强制落点**（`getMyPrivilege` 读取，各 Service 消费）：
  - `isTopResume` → `ResumeServiceImpl.setTopResume`（置顶需权益）+ 列表 `is_top DESC` 排序
  - `templateAccess=all` → `ResumeServiceImpl.checkTemplateAccess`（premium 模板需解锁）
  - `maxJobCount` → `JobServiceImpl.createJob`（职位数量上限，免费默认 5）
  - `canViewPhone` / `dailyResumeLimit` → `ApplicationServiceImpl.getApplicationDetail`（招聘者视角脱敏 + 每日限额）
- 实体注意：`PayOrder.payType`（不是 pay_type）；`SysProduct.privilegeJson` 有 JacksonTypeHandler

## 安全风控

- **接口限流**：`@RateLimit(key, limit, window)` + AOP + Redis INCR/TTL；key 支持 `{ip}`/`{userId}` 占位；应用于登录（5次/60s）、注册（5次/60s）
- **敏感词过滤**：`SensitiveWordFilter`（DFA 字典树），消息发送时 content 过滤为 `***`，词库内置可扩展
- **操作审计**：`@AuditLog("描述")` + AOP 写 `sys_oper_log`（登录/支付/管理操作）
- **登录态失效统一处理**：Token 缺失/过期/黑名单 → HTTP 401（`AuthenticationEntryPointImpl` / `JwtAuthenticationFilter.writeUnauthorized`，黑名单拦截仅受保护路径）；业务抛 `BaseException(code=401)` 由 `GlobalExceptionHandler` 也映射为 HTTP 401。前端 axios 拦截器识别 HTTP 401 或 body code=401 → 先用 Refresh Token 静默刷新并重放原请求（仅 `/auth/*` 自身的 401 不刷新）；刷新失败才登出 + 弹窗 + 跳登录
- 依赖：`spring-boot-starter-aop`；日志拦截器已做密码/Token 脱敏
- 前端角色守卫：按路径前缀（/admin→3、/recruiter→2、/applicant→1）拦截越权访问

## 开发命令

```bash
mvn clean install -DskipTests              # 编译
cd server && mvn spring-boot:run           # 启动（端口 8080）
# API 文档：http://localhost:8080/doc.html
```

## 📌 开发守则

### 文档同步（务必遵守）

以下文件与代码必须保持实时同步，新增或修改后**立即更新**对应文档：

| 变更类型 | 需同步的文档 |
|:---|:---|
| API 接口新增/修改 | `../docs/设计/API 文档.md` |
| Redis Key 新增/修改 | `../docs/设计/API 文档.md` — 附录 Redis Key 一览 |
| 请求/响应字段变更 | `../docs/设计/API 文档.md` — 对应接口的请求体/响应体说明 |
| 枚举值变更 | `../docs/设计/项目设计文档.md` — 枚举值速查 |
| 数据库表变更 | `../docs/设计/项目设计文档.md` — 数据库表章节 |
| 认证流程变更 | `../docs/设计/API 文档.md` — JWT Token 结构 + 执行顺序
