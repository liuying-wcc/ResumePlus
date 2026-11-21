# ResumePlus —— 后端服务

> 在线简历编辑与 AI 诊断平台 · 后端服务

---

## 📋 项目简介

**ResumePlus** 是一款面向求职者的在线简历编辑与诊断工具，后端基于 Spring Boot 3.1 构建，采用 Maven 多模块（common / pojo / server）四层架构（Controller → Service → Repository → Mapper）。系统通过"排版与内容分离"的理念，提供结构化编辑、多模板切换以及基于 AI 的简历诊断功能。

---

## 🧱 技术栈

| 类别 | 技术 | 版本 | 用途 |
| :--- | :--- | :--- | :--- |
| 核心框架 | Spring Boot | 3.1.3 | 自动装配，快速开发 |
| 语言 | Java | 17 | LTS 版本 |
| 持久层 | MyBatis-Plus | 3.5.5 | 增强型 ORM，通用 CRUD |
| 数据库 | MySQL | 8.0 | 关系型主数据库 |
| 缓存 | Redis | 6.x | 缓存、分布式会话、接口限流 |
| 安全认证 | Spring Security + JWT | — | 认证授权、密码加密、RBAC |
| API 文档 | Knife4j | 4.5.0 | OpenAPI 3 增强（Swagger） |
| 验证码 | Kaptcha | 2.3.2 | 图形验证码 |
| 工具库 | Hutool | 5.8.26 | 通用工具集 |
| JSON | FastJSON2 | 2.0.48 | 高性能序列化 |
| PDF 渲染 | Playwright | — | 服务端无头浏览器，A4 标准 PDF |

## 应用配置

自定义配置使用 `@ConfigurationProperties` 属性类，在 `ServerApplication` 中通过
`@EnableConfigurationProperties` 注册，业务类通过构造方法注入使用。

| 属性类 | 配置项 | 默认值 / 来源 |
| :--- | :--- | :--- |
| `JwtProperties` | `jwt.secret` | 各环境配置提供；生产环境使用 `JWT_SECRET` |
| `JwtProperties` | `jwt.expiration` | `7200000` 毫秒（2 小时）；生产环境可用 `JWT_EXPIRATION` 覆盖 |
| `JwtProperties` | `jwt.refresh-expiration` | `604800000` 毫秒（7 天）；生产环境可用 `JWT_REFRESH_EXPIRATION` 覆盖 |
| `ResumePlusProperties` | `resumeplus.upload-dir` | `./uploads`；可用 `UPLOAD_DIR` 覆盖 |
| `ResumePlusProperties.Export` | `resumeplus.export.print-page-url` | `application.yml` 提供 `http://localhost:5173/print/resume`；可用 `RESUME_PRINT_PAGE_URL` 覆盖 |

属性类位于 `server/src/main/java/com/wcc/server/config/properties/`。
上传服务和 Web MVC 静态资源映射共用 `ResumePlusProperties` 中的上传目录。
打印页面地址为必需配置，缺失时导出服务创建失败。

---

## 📁 项目目录结构

```
ResumePlus/                              # Maven 根项目（pom）
│
├── pom.xml                              # 父 POM，模块编排 + 公共依赖
│
├── common/                              # === 通用工具模块（com.wcc:common）===
│   └── src/main/java/com/wcc/common/
│       ├── context/
│       │   └── UserContext.java        # 用户上下文（ThreadLocal 持有当前用户 ID）
│       ├── exception/
│       │   └── BaseException.java      # 业务异常基类（含 code + message）
│       ├── result/
│       │   ├── Result.java             # 统一响应体 {code, message, data}
│       │   └── ResultCode.java         # 状态码枚举
│       └── utils/                      # 通用工具方法
│
├── pojo/                                # === POJO 模块（com.wcc:pojo）===
│   └── src/main/java/com/wcc/pojo/
│       ├── config/                     # JSON 字段 TypeHandler 映射类
│       │   ├── ModuleDataConfig.java   # 简历模块数据 JSON 结构定义
│       │   ├── ResumeStyleConfig.java  # 模板样式配置（字体/颜色/布局）
│       │   ├── CustomStyleConfig.java  # 用户自定义样式
│       │   ├── AdvicesConfig.java      # AI 诊断建议
│       │   ├── DimensionScoreConfig.java # 维度评分
│       │   ├── ResumeDataConfig.java   # 简历全量数据快照
│       │   └── PrivilegeConfig.java    # 会员权益清单
│       ├── dto/
│       │   └── LoginDTO.java           # 登录请求 DTO
│       ├── entity/                     # 数据库实体（与表一一映射）
│       │   ├── SysUser.java            # 统一用户表
│       │   ├── SysAdmin.java           # 后台管理员
│       │   ├── Applicant.java          # 求职者
│       │   ├── Recruiter.java          # 招聘者
│       │   ├── Company.java            # 企业信息
│       │   ├── Resume.java             # 简历主表
│       │   ├── ResumeContent.java      # 简历内容明细（JSON）
│       │   ├── Template.java           # 模板
│       │   ├── Job.java                # 职位需求
│       │   ├── Application.java        # 投递记录
│       │   ├── ApplicationSnapshot.java# 投递快照
│       │   ├── Interview.java          # 面试日程
│       │   ├── Diagnosis.java          # AI 诊断记录
│       │   ├── PayOrder.java           # 支付订单
│       │   ├── VipPrivilege.java       # 求职者权益
│       │   ├── RecruiterVipPrivilege.java # 招聘者权益
│       │   ├── SysProduct.java         # 商品/套餐
│       │   ├── MsgInbox.java           # 站内信
│       │   ├── MsgNotice.java          # 通知未读计数
│       │   ├── ResumeShare.java        # 简历分享
│       │   ├── ResumePrivacy.java      # 简历隐私设置
│       │   └── PrivacyBlacklist.java   # 简历黑名单
│       ├── enums/                      # 枚举定义（共 17+ 个）
│       │   ├── UserTypeEnum.java       # 用户类型
│       │   ├── ModuleTypeEnum.java     # 简历模块类型
│       │   ├── AdminTypeEnum.java      # 管理员类型
│       │   ├── ApplicationStatus.java  # 投递状态
│       │   ├── JobStatusEnum.java      # 职位状态
│       │   ├── JobTypeEnum.java        # 招聘类型
│       │   ├── InterviewStatusEnum.java# 面试状态
│       │   ├── OrderStatusEnum.java    # 订单状态
│       │   ├── PayTypeEnum.java        # 支付方式
│       │   ├── MsgTypeEnum.java        # 消息类型
│       │   ├── MsgStatusEnum.java      # 消息状态
│       │   ├── NoticeTypeEnum.java     # 通知分类
│       │   ├── VipPrivilegeEnum.java   # VIP 等级
│       │   ├── PackageTypeEnum.java    # 套餐类型
│       │   ├── PhoneVisibleEnum.java   # 手机号可见范围
│       │   ├── AddressVisibleEnum.java # 地址可见范围
│       │   └── RecruitmentStatusEnum.java # 求职状态
│       └── vo/
│           └── LoginVO.java            # 登录返回 VO
│
├── server/                              # === 业务服务模块（com.wcc:server，唯一可执行）===
│   └── src/main/java/com/wcc/server/
│       ├── ServerApplication.java      # Spring Boot 启动入口
│       ├── config/                     # 配置类
│       │   ├── SecurityConfig.java     # Spring Security 安全配置
│       │   └── KaptchaConfig.java      # 图形验证码配置
│       ├── controller/                 # 控制器层（接收请求 → 返回 Result）
│       │   ├── AuthController.java     # 认证（登录/验证码）
│       │   ├── AdminController.java    # 后台管理
│       │   ├── ApplicantController.java# 求职者端
│       │   ├── RecruiterController.java# 招聘者端
│       │   └── CommonController.java   # 公共接口
│       ├── handler/
│       │   └── GlobalExceptionHandler.java # 全局异常处理
│       ├── mapper/                     # MyBatis-Plus Mapper（23 个）
│       │   ├── SysUserMapper.java
│       │   ├── ResumeMapper.java
│       │   ├── ResumeContentMapper.java
│       │   ├── TemplateMapper.java
│       │   ├── JobMapper.java
│       │   ├── ApplicationMapper.java
│       │   ├── InterviewMapper.java
│       │   ├── DiagnosisMapper.java
│       │   ├── PayOrderMapper.java
│       │   ├── CompanyMapper.java
│       │   ├── ApplicantMapper.java
│       │   ├── RecruiterMapper.java
│       │   ├── SysAdminMapper.java
│       │   ├── SysProductMapper.java
│       │   ├── VipPrivilegeMapper.java
│       │   ├── RecruiterVipPrivilegeMapper.java
│       │   ├── MsgInboxMapper.java
│       │   ├── MsgNoticeMapper.java
│       │   ├── ResumeShareMapper.java
│       │   ├── ResumePrivacyMapper.java
│       │   ├── PrivacyBlacklistMapper.java
│       │   ├── ApplicationSnapshotMapper.java
│       │   └── ...
│       ├── repository/                 # 仓储层接口
│       │   ├── SysUserRepository.java
│       │   ├── ResumeRepository.java
│       │   └── ...（每个实体对应一个）
│       │   └── impl/                   # 仓储层实现
│       │       ├── SysUserRepositoryImpl.java
│       │       └── ...（继承 ServiceImpl）
│       └── service/                    # 服务层接口
│           ├── SysUserService.java
│           ├── ResumeService.java
│           ├── DiagnosisService.java
│           └── ...（每个业务模块对应一个）
│           └── impl/
│               ├── SysUserServiceImpl.java
│               └── ...
│
└── ../docs/设计/项目设计文档.md              # 完整项目设计文档（docs/ 目录）
```

### 分层调用链路

```
┌─────────────────────────────────────────────────┐
│  Controller       请求接收，参数校验，返回 Result  │
│       ↓ 调用                                       │
│  Service          业务编排，事务控制                │
│       ↓ 调用                                       │
│  Repository       数据访问封装（继承 IService）     │
│       ↓ 调用                                       │
│  Mapper           MyBatis-Plus 接口 + XML SQL      │
│       ↓ 读写                                       │
│  MySQL / Redis    数据存储                         │
└─────────────────────────────────────────────────┘
```

每层职责清晰：Controller 不做业务逻辑、Service 不直接操作数据库、Repository 封装所有数据访问。

### Maven 模块依赖

```xml
server → pojo → common
```

- **common**：无任何业务依赖，纯工具类和公共组件
- **pojo**：依赖 common，所有数据载体（实体/枚举/DTO/VO/配置类）
- **server**：依赖 common + pojo，唯一可运行模块，包含所有业务代码

---

## 🏗️ 系统架构

```mermaid
graph TB
    subgraph 客户端
        WEB[Vue 3 SPA]
    end
    subgraph 接入层
        NODE[Spring Boot 3.1]
        WSS[WebSocket]
    end
    subgraph 业务层
        USER[用户中心]
        RESUME[简历引擎]
        TEMPLATE[模板服务]
        DIAGNOSIS[AI 诊断]
        PAY[支付中心]
        MSG[消息系统]
    end
    subgraph 数据层
        MYSQL[(MySQL)]
        REDIS[(Redis)]
    end
    subgraph 基础设施
        PDF[Playwright PDF]
        AI[规则评分引擎]
        OSS[对象存储]
    end
    WEB --> NODE
    WEB --> WSS
    NODE --> USER & RESUME & TEMPLATE & DIAGNOSIS & PAY & MSG
    USER & RESUME & TEMPLATE & PAY & MSG --> MYSQL
    USER & RESUME & MSG --> REDIS
    DIAGNOSIS --> AI
    RESUME --> PDF
```

### 核心架构决策

| 决策 | 选择 | 理由 |
| :--- | :--- | :--- |
| 内容存储 | JSON 字段 + 关系列混合 | 简历模块结构易变，JSON 避免频繁 DDL；元数据用关系列保证查询性能 |
| PDF 生成 | 服务端 Playwright | 精确控制分页、字体嵌入，输出 ATS 可解析的真实文本 PDF |
| 认证框架 | Spring Security + JWT | 生态丰富，支持方法级安全注解、OAuth2 扩展 |
| 缓存策略 | Cache-Aside + 主动失效 | 读多写少场景使用缓存，简历内容写操作实时失效 |
| 消息系统 | MySQL 持久化 + Redis 实时流 | 持久化保证不丢消息，Redis 支撑毫秒级未读计数 |

---

## 🔐 认证与授权（Spring Security + JWT）

### 流程

```
请求 → JwtAuthenticationFilter → 解析 Token → SecurityContextHolder → Controller
                                                                       ↓
                                                              UserContext.setUserId()
                                                                       ↓
                                                              Service 层 getUserId()
```

### 核心组件

| 组件 | 类名 | 职责 |
| :--- | :--- | :--- |
| 安全配置 | `SecurityConfig` | 过滤器链、URL 权限规则、无状态会话、密码编码器 |
| JWT 过滤器 | `JwtAuthenticationFilter` | 每个请求解析 Token → 注入 SecurityContext |
| JWT 工具 | `JwtUtils` | Token 创建/解析/校验/过期处理 |
| 用户加载 | `UserDetailsServiceImpl` | 从 `sys_user` 加载用户 + 角色 |
| 认证入口 | `AuthenticationEntryPointImpl` | 未授权 → 401 |
| 拒绝处理器 | `AccessDeniedHandlerImpl` | 无权限 → 403 |

### 路径权限

```
/auth/**               → 无需认证（登录/注册/验证码）
/common/**             → 无需认证（模板列表等）
/admin/**              → ROLE_ADMIN
/recruiter/**          → ROLE_RECRUITER
/applicant/**          → ROLE_APPLICANT
其他                   → 需登录
```

### 用户上下文

认证通过后，`JwtAuthenticationFilter` 将用户 ID 写入 `UserContext`（`ThreadLocal`）：

```java
// 设置
UserContext.setUserId(userId);
// 获取（Service 层）
Long currentUserId = UserContext.getUserId();
// 清理（Filter finally）
UserContext.remove();
```

---

## 🎯 业务角色与权限

### 三大角色

| 角色 | 数据库表 | Spring Security 角色 | 核心职责 |
| :--- | :--- | :--- | :--- |
| 管理员 | `sys_admin` | `ROLE_ADMIN` | 平台维护、内容审核、权限分配 |
| 招聘者 | `recruiter` | `ROLE_RECRUITER` | 企业认证、发布职位、筛选简历 |
| 求职者 | `applicant` | `ROLE_APPLICANT` | 制作简历、投递岗位、追踪流程 |

### 角色关系

```
管理员 ──审核──→ 招聘者（企业认证 + 职位审核）
管理员 ──管理──→ 求职者（违规监管 + 会员服务）
招聘者 ←──投递──→ 求职者（职位 ↔ 简历）
```

---

## 📝 简历引擎设计

### 内容与展示分离

```
数据层（resume_content JSON）→ 样式层（template CSS 变量）→ 渲染层（Vue 预览 + Playwright PDF）
```

### 6 大模块 JSON Schema

#### BASIC（基础信息，含求职意向）
```json
{
  "name": "张三",
  "phone": "13800138000",
  "email": "zhangsan@example.com",
  "location": "北京",
  "title": "高级 Java 工程师",
  "summary": "8年Java开发经验，精通Spring Cloud微服务架构...",
  "intent": { "status": "离职-随时到岗", "city": "北京", "position": "Java 开发工程师", "salary": "20k-30k" }
}
```

#### WORK（工作经历）
```json
[{
  "company": "字节跳动",
  "position": "高级后端工程师",
  "department": "抖音电商",
  "startDate": "2020-03",
  "endDate": "至今",
  "current": true,
  "description": "负责电商订单系统的架构设计与优化",
  "achievements": [
    "主导订单中心重构，系统 QPS 从 5000 提升至 20000",
    "设计分布式事务方案，保证率达到 99.99%"
  ]
}]
```

#### EDU（教育信息）
```json
[{
  "school": "北京大学",
  "major": "计算机科学与技术",
  "degree": "本科",
  "startDate": "2014-09",
  "endDate": "2018-06",
  "gpa": "3.8/4.0",
  "description": "主修：数据结构、操作系统、计算机网络"
}]
```

#### PROJECT（项目经历）
```json
[{
  "name": "智能推荐平台",
  "role": "技术负责人",
  "startDate": "2022-01",
  "endDate": "2022-12",
  "techStack": ["Spring Cloud", "Redis", "Elasticsearch"],
  "description": "基于用户行为数据的实时推荐系统",
  "highlights": [
    "日处理 1 亿+ 用户行为事件",
    "推荐点击率提升 35%"
  ],
  "url": "https://github.com/example/recommend"
}]
```

#### SKILL（专业技能）
```json
[{
  "category": "后端开发",
  "skills": [
    {"name": "Java", "level": "精通"},
    {"name": "Spring Boot", "level": "精通"},
    {"name": "MySQL", "level": "熟练"}
  ]
}]
```

#### CUSTOM（自定义区块：证书/语言/爱好等）
```json
[{
  "title": "证书与语言",
  "content": "<p><b>CET-6</b>（雅思 7.0）</p><ul><li>PMP 项目管理认证</li></ul>"
}]
```
> 教育 `gpa`、自定义 `content` 为富文本 HTML；渲染/导出时已做净化。

### 模板渲染机制

模板的 `config_json`（对应 `ResumeStyleConfig` 类）存储**布局 + CSS 变量**：

```json
{
  "layoutType": "classic",
  "font": {
    "family": "'Source Han Serif', 'Noto Serif SC', serif",
    "size": "14px",
    "lineHeight": 1.6
  },
  "colors": {
    "primary": "#1a73e8",
    "text": "#333333",
    "background": "#ffffff",
    "headerBg": "#1a73e8"
  },
  "layout": {
    "marginTop": "20mm", "marginBottom": "15mm",
    "marginLeft": "20mm", "marginRight": "20mm"
  },
  "section": {
    "titleFontSize": "18px",
    "titleBorderBottom": "2px solid #1a73e8"
  }
}
```

- `layoutType`：`classic`（经典单栏）/ `banner`（顶部横幅）/ `sidebar`（侧边栏双栏），前端 `ResumeRender` 与 PDF 导出均支持
- `colors.headerBg`：横幅/侧栏背景色（不填默认取 primary）

用户个性化覆盖存储在 `Resume.customStyleJson`（对应 `CustomStyleConfig`）：
```json
{
  "fontSize": "15px",
  "colorPrimary": "#ff6b35",
  "sectionOrder": ["basic", "work", "project", "edu", "skill"],
  "hiddenModules": []
}
```

---

## 📄 PDF 导出流程

### 方案选择

| 对比 | 服务端 Playwright | 客户端 html2canvas |
| :--- | :--- | :--- |
| 文字可选中 | ✅ 真实文本 | ❌ 图片 PDF |
| ATS 可解析 | ✅ | ❌ |
| 分页控制 | ✅ 精确 | ⚠️ 有限 |
| 服务器资源 | 需要 | 不需要 |

### 流程

```
用户点击导出 → Vue → POST /applicant/resumes/{id}/export
  → 后端查询简历数据 + 模板配置
  → Playwright 启动 Chromium
     → 打开前端 /print/resume，注入已通过归属校验的模块数据与模板配置
     → 复用 ResumeRender.vue，等待 Vue、字体和图片加载完成
     → 打印 A4 PDF
  → 返回 PDF 下载
```

> 预览与导出共用 `ResumeRender.vue` / `ResumeSections.vue` 及前端富文本净化逻辑，后端不再拼接第二套简历 HTML/CSS。打印页本身不公开查询简历数据。

### 打印页面部署

- 本地默认访问 `http://localhost:5173/print/resume`，导出时需要启动前端。
- 生产环境设置 `RESUME_PRINT_PAGE_URL` 为后端服务器可访问的前端打印页地址，例如 `https://resume.example.com/print/resume`。部署在子目录时，地址应包含该目录。
- 前端静态托管需将打印页路径回退到 `index.html`，并保证对应 JS/CSS 资源可访问。
- 后端 Chromium 与用户浏览器需能加载同一字体；跨系统部署建议在模板中使用随前端托管的 Web 字体，避免系统字体回退导致换行变化。
- 保留既有自动分页行为；连续长简历的屏幕预览尚未模拟 PDF 的逐页分页。

### 分页 CSS

```css
@page { size: A4; margin: 20mm 15mm; }
.page-break { page-break-after: always; }
p, li { orphans: 2; widows: 2; }
```

---

## 🤖 AI 智能服务

### 架构

```
Controller → 诊断编排器 → [缓存命中] → 直接返回
                         → [缓存未命中] → RuleScoreEngine（纯离线规则引擎）→ 写入诊断表
```

### 核心功能

| 功能 | 说明 |
| :--- | :--- |
| **多维度评分** | `RuleScoreEngine` 加权：完整度 25% + 专业度 20% + 量化度 25% + 相关性 15% + 排版 15%，输出总分 + 各维度分 |
| **AI 润色** | `AiPolishService` 离线规则：识别弱表达 → 补强动词 + 量化 / STAR 建议，VIP 用户消耗 AI 额度 |
| **结果缓存** | `diagnosis` 表缓存 24h，同份简历重复评分直接复用 |

### 可扩展设计

- **预留大模型通道**：抽象 `AiProvider`，当前实现为纯规则引擎（离线可跑、确定性、有单测）；后续接入 LLM 只需新增实现类，主通道失败可降级回规则引擎
- 无 JD 匹配 / 错别字检测 / SSE（规划中，未实现）

---

## 💳 会员与支付

### 求职者（黄金月卡 ¥29.9 / 专业季卡 ¥79.9）

| 维度 | 免费 | VIP（套餐） |
| :--- | :--- | :--- |
| 简历数量 | 无限制 | 无限制 |
| AI 评分 | ✅ | ✅ |
| AI 润色 | ✅ | ✅ 且消耗套餐 AI 额度（30 / 100 次），额度用完 4001 |
| 模板 | 免费模板 | 全部模板（`templateAccess=all` 解锁 VIP 模板） |
| 简历置顶 | ❌ | ✅（`isTopResume` 权益，列表置顶优先） |
| PDF 导出 | ✅（Playwright A4） | ✅ |

### 招聘者（企业基础版 ¥199.9 / 专业版 ¥599.9）

| 维度 | 免费 | 基础版 | 专业版 |
| :--- | :--- | :--- | :--- |
| 可发布职位数 | 5 个 | 10 个 | 50 个 |
| 每日查看简历 | 20 份 | 100 份 | 500 份 |
| 候选人手机号 | 脱敏 `138****5678` | 脱敏 | 完整可见 |

> 以上为当前代码真实强制规则（`maxJobCount` / `dailyResumeLimit` / `canViewPhone` / `isTopResume` / `templateAccess`），免费额度默认值为 Service 顶部常量，可调。

---

## 📡 API 接口

### 统一响应格式

```json
// 成功
{ "code": 200, "message": "success", "data": {} }
// 错误
{ "code": 4001, "message": "简历标题不能为空", "data": null }
// 分页
{ "code": 200, "message": "success", "data": { "records": [], "total": 100, "page": 1, "pageSize": 10 } }
```

### 状态码

| 码值 | 含义 |
| :--- | :--- |
| 200 | 成功 |
| 401 | 未授权/Token 失效 |
| 403 | 权限不足 |
| 4000-4009 | 参数校验 |
| 4020-4029 | 资源不存在 |
| 4030-4039 | 业务冲突 |
| 500 | 服务端异常 |

### 端点概览

| 模块 | Controller | 路径前缀 | 已实现 |
| :--- | :--- | :--- | :--- |
| 认证 | `AuthController` | `/auth` | ✅ 验证码、登录、注册、改密 |
| 公共 | `CommonController` | `/common` | ✅ 模板列表、职位广场、**数据字典 dicts** |
| 个人中心 | `UserProfileController` | `/user` | ✅ 个人资料 GET/PUT + 头像上传 |
| 求职者 | `ApplicantController` | `/applicant` | ✅ 简历 CRUD、置顶、导出 PDF、分享、投递、面试 |
| 招聘者 | `RecruiterController` | `/recruiter` | ✅ 企业认证、职位管理、简历接收箱、面试邀约 |
| 管理后台 | `AdminController` | `/admin` | ✅ 仪表盘、用户、企业审核、职位、模板 |
| 支付 | `PayController` | `/pay` | ✅ 套餐、下单、模拟支付、我的订单、会员权益 |
| 消息 | `MsgController` | `/msg` | ✅ 会话列表、消息、未读数 |
| AI 诊断 | `DiagnosisController` | `/applicant/diagnosis` | ✅ 评分、润色 |
| 分享 | `ShareController` | `/share` | ✅ 分享查询 |

---

## 🔑 Redis Key 索引

| 业务 | Key | 类型 | 说明 | 过期 |
| :--- | :--- | :--- | :--- | :--- |
| 未读消息 | `msg:unread:{userId}` | String | 红点数字 | 30 天 |
| 会话列表 | `msg:session:{userId}` | ZSet | 按时间排序 | 永不过期 |
| 消息流 | `msg:stream:{conversationId}` | List | 最近 50 条 | LTRIM 维护 |
| 在线状态 | `msg:online:{userId}` | String | `"1"` 在线 | 30s 心跳 |
| 验证码 | `captcha:{uuid}` | String | 验证码文本 | 5 分钟 |
| 登录限流 | `rate:login:{ip}` | String | 尝试次数 | 60s |
| 注册限流 | `rate:register:{ip}` | String | 尝试次数 | 1h |
| AI 缓存 | `diagnosis:{resumeId}` | String | 诊断结果 | 24h |

> 命名规范：`业务域:子域:标识符`，全小写 + 冒号分隔

---

## 🛡️ 安全与风控

| 防线 | 实现 | 说明 |
| :--- | :--- | :--- |
| 事前预防 | AOP + `@Sensitive` 脱敏 | 手机号中间 4 位 `****` |
| 事中控制 | Redis + `@RateLimiter` | 滑动窗口限流 |
| 事前预防 | DFA + Trie 树过滤 | 敏感词实时拦截 |
| 事后追溯 | AOP + `@Log` | 异步写入 `sys_oper_log` |

---

## 🗄️ 数据库表全览

### 用户与权限（5 张表）

| 表名 | 实体 | 说明 |
| :--- | :--- | :--- |
| `sys_user` | `SysUser` | 统一用户（`user_type` 区分角色） |
| `sys_admin` | `SysAdmin` | 管理员（`admin_type` 区分职能） |
| `company` | `Company` | 企业（法人主体 + 认证状态） |
| `recruiter` | `Recruiter` | 招聘者（关联用户 + 企业） |
| `applicant` | `Applicant` | 求职者（画像信息） |

### 简历管理（2 张表）

| 表名 | 实体 | 说明 |
| :--- | :--- | :--- |
| `resume` | `Resume` | 简历主表（元数据 + 自定义样式 JSON） |
| `resume_content` | `ResumeContent` | 内容明细（模块类型 + JSON 数据） |

### 核心业务（4 张表）

| 表名 | 实体 | 说明 |
| :--- | :--- | :--- |
| `job` | `Job` | 职位需求（JD + 薪资 + 要求） |
| `application` | `Application` | 投递记录（状态流转） |
| `application_snapshot` | `ApplicationSnapshot` | 投递快照（防简历漂移） |
| `interview` | `Interview` | 面试日程 |

### 模板（1 张表）

| 表名 | 实体 | 说明 |
| :--- | :--- | :--- |
| `template` | `Template` | 模板配置（CSS 变量 JSON） |

### 支付与会员（4 张表）

| 表名 | 实体 | 说明 |
| :--- | :--- | :--- |
| `sys_product` | `SysProduct` | 套餐定义（价格 + 权益 JSON） |
| `pay_order` | `PayOrder` | 订单（支付方式 + 状态） |
| `vip_privilege` | `VipPrivilege` | 求职者权益（额度 + 过期时间） |
| `recruiter_vip_privilege` | `RecruiterVipPrivilege` | 招聘者权益 |

### AI 诊断（3 张表）

| 表名 | 实体 | 说明 |
| :--- | :--- | :--- |
| `diagnosis` | `Diagnosis` | 诊断记录（评分 + 建议 JSON） |
| `compete_stat` | — | 竞争力分析（待加） |
| `resume_view_log` | — | 浏览足迹（待加） |

### 消息（2 张表）

| 表名 | 实体 | 说明 |
| :--- | :--- | :--- |
| `msg_inbox` | `MsgInbox` | 站内信（发送/接收/已读） |
| `msg_notice` | `MsgNotice` | 未读计数汇总 |

### 安全与分发（4 张表）

| 表名 | 实体 | 说明 |
| :--- | :--- | :--- |
| `resume_share` | `ResumeShare` | 分享链接（UUID + 密码 + 过期） |
| `resume_privacy` | `ResumePrivacy` | 隐私设置（手机号/地址可见范围） |
| `privacy_blacklist` | `PrivacyBlacklist` | 屏蔽公司（防熟人） |
| `sys_oper_log` | `SysOperLog` | 操作审计日志（`@AuditLog` 写入）✅ |

### 辅助（1 张表 ✅）

| 表名 | 说明 |
| :--- | :--- |
| `sys_dictionary` | **数据字典**（type/code/label/sort/is_active）—— 前端下拉选项统一由后端维护（行业/专业/规模/性质/学历），`GET /common/dicts` + `/admin/dicts` CRUD；原规划「AI 常用动词词库」未实现，后续可在本表扩展 type |

### 个人中心（挂 sys_user 扩展列）

`sys_user` 增加 `gender` / `birth_date` / `phone` 通用个人字段；接口 `/user/profile` GET/PUT + `/user/avatar` 上传（`/uploads/**` 静态映射，`resumeplus.upload-dir` 配置）。

> 完整字段定义见[项目设计文档](../docs/设计/项目设计文档.md#数据库表)

---

## 📖 枚举值速查

### 角色与用户

| 枚举类 | Code | Name |
| :--- | :--- | :--- |
| `UserTypeEnum` | 1/2/3 | 求职者/招聘者/管理员 |
| `AdminTypeEnum` | 0/1/2/3 | 超级/运营/审核/财务 |

### 简历模块

| 枚举类 | Code | Name |
| :--- | :--- | :--- |
| `ModuleTypeEnum` | 1/2/3/4/5/6 | BASIC/WORK/EDU/PROJECT/SKILL/CUSTOM |

### 投递与面试

| 枚举类 | Code | Name |
| :--- | :--- | :--- |
| `ApplicationStatus` | 1-5 | 已投递/筛选中/面试中/已录用/不合适 |
| `InterviewStatusEnum` | 0/1/2 | 待面试/已完成/已取消 |

### 职位

| 枚举类 | Code | Name |
| :--- | :--- | :--- |
| `JobTypeEnum` | 1/2/3 | 校招/社招/实习 |
| `JobStatusEnum` | 0/1/2 | 下架/招聘中/暂停 |

### 支付

| 枚举类 | Code | Name |
| :--- | :--- | :--- |
| `PayTypeEnum` | 1/2/3 | 支付宝/微信/银行卡 |
| `OrderStatusEnum` | 0-4 | 未支付/已支付/已取消/退款中/已退款 |
| `VipPrivilegeEnum` | 1/2 | 普通/超级 |
| `PackageTypeEnum` | 1/2/3 | 基础/专业/企业 |

### 消息

| 枚举类 | Code | Name |
| :--- | :--- | :--- |
| `MsgTypeEnum` | 1/2/3 | 系统/求职者→招聘者/招聘者→求职者 |
| `MsgStatusEnum` | 0/1/2 | 正常/撤回/删除 |
| `NoticeTypeEnum` | system/biz/chat | 系统/业务/会话 |

### 隐私

| 枚举类 | Code | Name |
| :--- | :--- | :--- |
| `PhoneVisibleEnum` | 0/1/2 | 隐藏/仅企业/所有人 |
| `AddressVisibleEnum` | 0/1/2 | 隐藏/仅城市/详细 |

---

## 🚀 开发指南

### 环境要求

- JDK 17+
- MySQL 8.0
- Redis 6.x
- Chrome / Chromium（Playwright 依赖）

### 快速启动

```bash
# 1. 克隆项目
git clone <repo-url>
cd ResumePlus

# 2. 编译（跳过测试）
mvn clean install -DskipTests

# 3. 配置数据库
# 修改 server/src/main/resources/application.yml
# spring.datasource.url / username / password
# spring.data.redis.password

# 4. 启动
cd server
mvn spring-boot:run

# 5. 访问
# API: http://localhost:8080
# 文档: http://localhost:8080/doc.html
```

PDF 导出只使用 Chromium 无头浏览器。应用不会自动下载浏览器，缺失或无法启动时直接返回服务不可用错误。
请由管理员在部署阶段、使用运行后端的同一系统用户，在 `server` 目录中手动执行：

```bash
mvn exec:java "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install chromium --only-shell"
```

该命令仅安装 Chromium 无头浏览器及所需辅助组件，不安装 Firefox 和 WebKit。
若配置 `PLAYWRIGHT_BROWSERS_PATH`，安装时与运行后端时必须使用相同路径。
升级 Playwright 后，也应由管理员提前安装对应版本，不会在导出请求中补装。

### application.yml 关键配置

双 Token 的刷新会话由 `RefreshTokenSessionService` 管理。Redis Lua 原子完成旧会话校验、轮换结果缓存和新会话保存；同一旧 Refresh Token 在 30 秒内重试时返回同一对 token，不会签发多份并发会话。Redis 会话 TTL 按 JWT 的实际剩余有效期计算。登出及修改密码会撤销会话集合中的有效性标记，宽限缓存不能恢复已撤销的会话。

定向回归测试为 `RefreshTokenSessionServiceTest`：设置 `TEST_REDIS_PORT` 后连接本机专用测试 Redis，验证并发刷新和会话撤销；未设置时跳过。测试只清理自身生成的随机 token 和负数用户会话，不清空 Redis 数据库。

```yaml
server:
  port: 8080

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://localhost:3306/resume?serverTimezone=GMT%2B8&characterEncoding=utf-8
    username: root
    password: 123456
  data:
    redis:
      host: localhost
      port: 6379
      password: 123456
      database: 0
      lettuce:
        pool:
          max-active: 20
          max-idle: 10

mybatis-plus:
  mapper-locations: classpath:mapper/*.xml
  type-aliases-package: com.wcc.pojo
  global-config:
    db-config:
      id-type: assign_id
      logic-delete-field: is_deleted
      logic-delete-value: 1
      logic-not-delete-value: 0

# 原 sa-token 配置已迁移至 Spring Security
```

### Docker 部署

```yaml
# docker-compose.yml
version: '3.8'
services:
  mysql:
    image: mysql:8.0
    environment:
      MYSQL_ROOT_PASSWORD: root123
      MYSQL_DATABASE: resume
    ports:
      - "3306:3306"
  redis:
    image: redis:6-alpine
    ports:
      - "6379:6379"
  app:
    build: .
    ports:
      - "8080:8080"
    depends_on: [mysql, redis]
```

---

## 📚 参考项目

| 项目 | Stars | 技术栈 | 借鉴点 |
| :--- | :--- | :--- | :--- |
| [Reactive Resume](https://github.com/AmruthPillai/Reactive-Resume) | 37K+ | NestJS + React | JSON 存储、MCP 扩展 |
| [超级简历 WonderCV](https://www.wondercv.com) | 商业 | — | 自动一页纸、AI 评分、ATS 校准 |
| [smart-resume](https://github.com/OrtonY/smart-resume) | — | Spring Boot + React | Playwright PDF、AI 评分 |
| [best-resume-ever](https://github.com/salomonelli/best-resume-ever) | 16K+ | Vue | 内容-展示分离 |

---

## 📄 License

MIT
