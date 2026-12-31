# 后端开发约定

遵循工作区根目录的 CLAUDE.md，本文件只补充后端规则。

项目使用 Java 、Spring Boot 和 Maven，包含 common、pojo、server 三个模块，只有 server 可执行；具体依赖以 pom.xml 为准。

## 开发

- 沿用对应模块的现有分层，主要调用链为 Controller → Service → Repository → Mapper，部分现有服务直接调用 Mapper。
- 接口变更时检查参数校验、权限、数据归属和返回结构，并同步受影响的前端调用。
- 涉及多表写入、重复提交或模型调用记录时，按需处理事务、幂等和并发一致性。
- 修改简历内容或模板时，联查编辑、渲染、AI 建议和 PDF；未采纳建议不写正文或进入导出。自动保存覆盖当前稿，不生成历史版本。
- 业务能力和限制以实际实现为准，不将规划、教学示例或历史记录描述为已经可用的功能。

## 数据库迁移

- 使用 `server` 模块的 `flyway-maven-plugin` 手动管理 MySQL 表结构变更（不随应用启动执行），脚本放在 `server/src/main/resources/db/migration/`。
- 当前已有数据库作为基线版本 `V1`；后续变更一律新增 `V2__xxx.sql`、`V3__xxx.sql`（双下划线），不得修改已执行的历史脚本。
- 在 `ResumePlus/server` 目录通过命令行执行（密码通过 `-Dflyway.password=...` 或环境变量传入，禁止写入 `pom.xml`）：
  - 首次标记基线：`mvn flyway:baseline -Dflyway.password=<密码>`
  - 查看迁移状态：`mvn flyway:info -Dflyway.password=<密码>`
  - 执行待定迁移：`mvn flyway:migrate -Dflyway.password=<密码>`

## 测试

- 按改动范围选择并运行相关测试；新增关键业务或修复缺陷时，补充覆盖正常、异常和边界行为的回归用例。
- 涉及 MySQL、Redis 等真实依赖的测试，运行前核对连接配置和启用条件，使用独立测试数据，结束后清理本次测试记录。
- 需要真实接口或页面联调时，先重新构建并重启后端，确认使用新版本，再验证受影响的调用流程。
- 分别报告本次构建、测试和联调结果，注明执行范围、失败、跳过及未验证项。
