# CLAUDE.md

本文件为在本仓库中工作的 Claude Code 提供上下文。

## 项目概览

慧学通（Huixuetong）智能教学管理系统：Spring Boot 3.5.13 + Vue 3 + Spring AI 1.0.0-M6。
以 AI Agent 为核心，提供教务数据查询、制度问答、统计分析与业务管理。

- 后端包名：`com.huixuetong`
- 构建产物：`target/huixuetong-lms-0.0.1-SNAPSHOT.jar`
- 前端源码：仓库内 `frontend/`（Vue 3 + Vite + Element Plus）

## 构建与运行

```bash
mvn clean package -DskipTests     # 构建
mvn spring-boot:run               # 开发运行
java -jar target/huixuetong-lms-0.0.1-SNAPSHOT.jar
mvn test                          # 测试（24 个测试类 / 138 个 @Test + 5 个 @ParameterizedTest，实跑 162 通过、2 跳过）
```

## 技术栈

- Java 18、Spring Boot 3.5.13、Spring AI 1.0.0-M6、MyBatis（mybatis-spring-boot-starter 3.0.5）
- MySQL 8.0（`127.0.0.1:3307`，库 `huixuetong`，账号 `huixuetong`）、Redis（开发容器 `redis:7-alpine`，本机 8.x）
- JWT（jjwt 0.12.6，access 2h + refresh 7d 双 token）、BCrypt（spring-security-crypto）、Guava RateLimiter、SpringDoc、Actuator
- 前端：Vue 3、Vite、Element Plus、ECharts

## 后端结构

```
src/main/java/com/huixuetong/
├── HuixuetongApplication.java
├── ai/
│   ├── orchestrator/AiOrchestratorService.java   # 统一编排：安全→意图→记忆→RAG→工具→SSE→持久化
│   ├── router/{Intent,IntentRouter}.java         # 6 类意图的规则路由
│   ├── tool/
│   │   ├── StudentTools.java       # 3 个 @Tool
│   │   ├── EmployeeTools.java      # 5 个
│   │   ├── ClazzTools.java         # 2 个
│   │   ├── CourseTools.java        # 4 个
│   │   ├── AffairsTools.java       # 8 个（考勤/成绩）
│   │   ├── NoticeTools.java        # 3 个（executeQuery 的 @Tool 已注释禁用）
│   │   └── SqlQueryTools.java      # 1 个，只读 SQL 兜底（DATA_STATS / DATA_QUERY / CHAT 意图下注入）
│   │   # 7 个 Tool 类合计 26 个生效 @Tool（源码中 @Tool 字面 27 处，含 1 处已注释）
│   ├── rag/                        # KnowledgeBaseService / KnowledgeRagAdvisor / SentenceSplitter
│   ├── memory/                     # RedisChatHistoryManager 等（部分未接线）
│   ├── advisor/                    # SafeGuard / QuestionAnswer / TokenTracking / Summarization
│   ├── cache/AiAnswerCache.java    # 上下文指纹缓存
│   ├── prompt/AiPromptBuilder.java # 按意图拼装 7 个 Prompt 模板
│   ├── trace/AiTrace.java          # 全链路追踪（已接入：hxt_ai_trace + 工具日志）
│   ├── schedule/                   # 一键排课求解器
│   ├── report/                     # 学情报告生成
│   └── warning/                    # 学业预警规则扫描
├── config/
│   ├── ChatClientConfig.java       # 按注册表懒建 ChatClient
│   ├── model/                      # 模型注册表 + API Key AES-GCM 加密
│   └── AiHealthIndicator.java
├── controller/                     # 27 个 Controller
├── service/ + service/impl/        # 业务服务
├── mapper/                         # 29 个 MyBatis Mapper
├── pojo/                           # 实体与查询参数
├── interceptor/                    # TokenInterceptor / RateLimitInterceptor（DemoInterceptor 未注册）
├── aop/LogAspect.java              # 写操作审计到 emp_log
└── security/                       # @RequiresRole + PermissionAspect + ScopeHelper + SQL 沙箱
```

## AI 调用链路

```
前端（携带 sessionId + token）
  → POST /ai/chat（SSE）
  → AiChatController
  → AiOrchestratorService
      1. SafeGuardAdvisor 正则注入检测
      2. IntentRouter 规则路由（DATA_STATS / DATA_QUERY / KNOWLEDGE_RAG / TEXT_GEN / CHAT / GREETING）
      3. 读 Redis 历史（ai:chat:session:{userId}:{sessionId}，40 条 / 24h）
      4. 按意图选 Tool Bean，Spring AI 执行 Function Calling
      5. 无工具意图走 token 级流式；工具意图先执行工具再分块推送
      6. 异步写 hxt_ai_chat_record、估算 Token 写 hxt_token_usage
```

## 数据库

业务基础表：`emp`、`clazz`、`student`、`course`、`course_schedule`、`attendance`、`exam`、`score`、`notice`、`emp_log`。

业务扩展表：`hxt_term`、`hxt_program`、`hxt_program_course`、`hxt_room`、`hxt_leave`、`hxt_leave_approval`、
`hxt_evaluation`、`hxt_warning_rule`、`hxt_warning`、`hxt_message`、`hxt_report`。

AI 扩展表（`src/main/resources/db/schema-extend.sql`）：
`hxt_ai_chat_record`、`hxt_token_usage`、`hxt_ai_trace`、`hxt_tool_call_log`、
`hxt_knowledge_doc`、`hxt_knowledge_chunk`、`hxt_user_ai_profile`。

实库共 **28 张业务表**（另有 `schema_version` 与 `bak_sched_20261202`、`bak_orphan_sched_20261204` 两张备份表）；
迁移脚本在 `src/main/resources/db/migration/`（V2–V15，14 个）。完整数据字典见
`docs/design/数据库设计说明.md`。

已下线的表：`dept`、`emp_expr`、`payment`、`employment`、`violation_log`（V3 删表、V4 字段精简）。

账号口径（V7 起，统一 10 位）：
`4 位年份 + 1 位身份码 + 5 位顺序号`
- 身份码：`1` 学生 / `2` 教师 / `3` 管理员
- 学生 `student.no`：如 2026100001；教师/管理员 `emp.emp_no`：如 2026200001 / 2026300001
- 学号里的年份是「生成年份」，**年级看 `student.enroll_year`**（V8 起，如 2022 级）；新增学生默认当年
- 后端 `AccountNoUtils` 校验格式与身份码；新增学生学号留空会自动生成
- 两表都无 `username`；登录接口的 `username` 字段只是请求参数名

字段映射：
- gender：1=男，2=女
- job：1=班主任，2=讲师，3=学工主管，4=教研主管，5=咨询师
- subject：1=Java，2=前端，3=大数据，4=Python，5=Go，6=嵌入式
- 已删除：emp.salary / emp.image / emp.entry_date；
  student.id_card / address / is_college / degree / graduation_date

## 主要接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/auth/captcha` | 图形验证码（Redis 5min，一次性） |
| POST | `/auth/login` | 登录（工号或学号 + 密码 + 验证码），返回双 token |
| POST | `/auth/refresh` | 用 refreshToken 换新 token（旋转） |
| POST | `/auth/logout` | 撤销 refreshToken |
| PUT | `/auth/password` | 修改密码（需旧密码） |
| PUT | `/auth/password/force` | 强制改密（仅「必须改密」状态，免旧密码） |
| PUT | `/auth/reset-password` | 管理员重置密码为 123456（ADMIN，重置后强制改密） |

**学生门户 `/me/*`（仅 STUDENT，studentId 取登录态）**

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/me/profile` | 基本信息（含班级） |
| GET | `/me/scores` | 我的成绩 |
| GET | `/me/attendance?start&end` | 我的考勤 |
| GET | `/me/schedule?begin&end` | 我的课表（默认全部） |
| GET/POST | `/me/leaves` | 我的请假 / 提交请假 |
| GET | `/me/leaves/{id}` | 我的请假详情（approval chain，仅本人） |
| GET | `/me/evaluable` | 可评价的课程与教师（带已评标记） |
| GET/POST | `/me/evaluations` | 我的评价 / 提交评价 |
| GET | `/me/program` | 我的培养方案（按学期分组 + 已修/在读/未修） |
| GET | `/me/warnings` | 我的学业预警 |

**请假审批 `/leaves/*`（TEACHER）**：`GET /leaves/pending`、`GET /leaves/handled`、`GET /leaves/{id}`、`POST /leaves/{id}/approve`
（≤3 天班主任终审；>3 天班主任通过后转 `emp.job=3` 学工主管）

**审批链路**：`GET /leaves/{id}`、`GET /me/leaves/{id}` 统一返回
`{ leave, chain[], approvals[], currentNode, canApprove, finished }`，
`chain` 为可视化节点（0提交 / 1班主任 / 2学工主管），每节点带
`status ∈ done|current|waiting|rejected|skipped`、处理人、时间、意见。
**可见性**：ADMIN、本班班主任、学工主管、参与过审批的教师可见；学生仅本人。其他人 403。

**其它常用接口**（完整 149 个接口、参数与响应见 `docs/api/慧学通接口文档.md`；按角色见 `docs/api/分角色接口文档.md`）

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/ai/chat` | 仅登录 | SSE 流式对话 |
| POST | `/ai/chat/sync` | 仅登录 | 同步对话（调试） |
| GET | `/ai/history?sessionId=` | 仅登录 | 会话历史 |
| POST | `/ai/cache/clear` | 仅登录 | 清除当前用户 AI 缓存 |
| GET/POST/DELETE | `/ai/models` | ADMIN（`/available` 全角色） | 模型注册表 |
| GET | `/ai-stats/overview\|tokens-24h\|model-distribution` | ADMIN | 用量统计 |
| GET | `/ai-logs`、`/ai-logs/{traceId}` | ADMIN | AI 调用日志（`hxt_ai_trace`） |
| GET/POST/PUT/DELETE | `/attendance` | TEACHER | 考勤 |
| GET/POST/PUT/DELETE | `/courses` | ADMIN / TEACHER | 课程 |
| GET/POST/PUT/DELETE | `/scores` | TEACHER | 成绩（`GET /scores/ledger?clazzId=` 台账） |
| GET/POST/PUT/DELETE | `/exams` | TEACHER | 考试 |
| GET | `/schedules`、`/schedules/clazz/{id}` | TEACHER | 课表查询 |
| POST | `/schedules/auto-plan/check\|preview\|apply` | ADMIN | 一键排课 |
| GET/POST/PUT/DELETE | `/programs` | ADMIN / TEACHER | 培养方案 |
| GET/POST/PUT/DELETE | `/rooms` | 读仅登录，写 ADMIN | 教室 |
| GET | `/terms` | 仅登录 | 学期字典 |
| GET/POST/PUT/DELETE | `/notices` | ADMIN | 公告 |
| GET/POST | `/warnings` | ADMIN / TEACHER | 学业预警（`POST /warnings/scan` 手动扫描） |
| GET/POST | `/reports` | TEACHER | 学情报告（`GET /reports/{id}/export` 导出 docx） |
| GET | `/evaluations/analysis` | ADMIN / TEACHER | 评教分析 |
| GET/POST | `/messages` | 仅登录 | 站内信 |
| GET | `/stats/dashboard` | ADMIN | 数据看板 |
| GET | `/report/empJobData\|studentCountData\|log/page` | ADMIN | 报表统计与操作日志 |
| GET/POST/DELETE | `/knowledge/*` | ADMIN | 知识库上传/检索/文档管理 |

## 配置

- `application.yml`：数据源 `jdbc:mysql://127.0.0.1:3307/huixuetong`、Redis `localhost:6379`
- `config/models.json`：模型注册表（OpenAI 兼容协议），API Key 以 `enc:` AES-GCM 存储
- 环境变量：`DB_PASSWORD`、`MODEL_KEY_SECRET`、`JWT_SECRET`
- 旧变量 `deepseek-api` / `mimo-api` 仍可用于本机密钥注入

## 前端

```bash
cd frontend
npm install
npm run dev      # 5173，/api 代理到 8080
npm run build    # 产物 dist/
```

## 已知问题（改动前先看）

1. MySQL 5.5 已停用，所有配置统一指向 8.0（`127.0.0.1:3307`）；历史 5.5 仅作回滚，见 `docs/env/MySQL8.0安装与切换手册.md`。
2. 密码已改 BCrypt（`runner/PasswordMigrator` 启动时把存量明文/空密码一次性重哈希），默认密码 `123456`；旧 `/login` 与 `/emps/password` 已下线，统一走 `/auth/*`。
3. `AnswerValidator`、`UserProfileMemory` 尚未接入主链路（`AiTrace`、`KnowledgeRagAdvisor` 已接入）。
4. 角色三档已落地：`ADMIN` 系统管理/AI 配置/数据统计；`TEACHER` 教学与成绩；`STUDENT` 学业查询。
   `@RequiresRole` 支持类/方法级（**方法级优先**），越权返回 HTTP 403；数据范围由 `security/scope/ScopeHelper` 控制
   （教师=当班主任的班 ∪ 任课的班，学生=本人，ADMIN 不限）。注意 ADMIN 访问考勤/成绩/考试/课表整模块会 403（类级为 TEACHER）。
5. 限流只覆盖 `/ai/**`（`rate-limiter.ai` 默认 10 QPS，超限 429），其余接口不限流；`DemoInterceptor` 未在 `WebConfig` 注册。
6. DTO 基本未用 JSR303 注解，校验靠 Controller/Service 手写 + `IllegalArgumentException`；
   `Map<String,Object>` 返回值的键取 SQL 列标签，未写别名时是下划线。
7. **P0 安全问题**：`aop/LogAspect` 用 `Arrays.toString(joinPoint.getArgs())` 记录入参，切点覆盖所有 Controller 的 POST/PUT/DELETE，
   因此 `POST /auth/login`（`LoginRequest` 是 Lombok `@Data`，`toString()` 含 password）与 `PUT /auth/password*`（`Map` 含明文密码）
   会把**明文密码**写进 `emp_log.method_params`，ADMIN 经 `GET /report/log/page` 可读。修复前不要在生产库上跑登录/改密。
8. 完整风险清单与待修问题见 `docs/api/慧学通接口文档.md` 附录 A（A1–A23）与 `docs/design/权限与安全设计.md`（S1–S9），
   现状评估见 `docs/analysis/系统现状与改进路线.md`。

## 约束

- 不提交 `target/`、`logs/`、`.iml`、`.env`、`config/models.json`
- 日志不得输出密码、手机号、API Key
- SQL 必须参数化，禁止字符串拼接
- 分页统一走 `PageQueryParam`（`page` 默认 1、`pageSize` 默认 10，`getStart()` 会把 `pageSize` 钳制到 100）
  → mapper `LIMIT/OFFSET` + `countPage` → `PageResult`（只有 `total` / `rows`）；禁止 `findAll()` + `subList()`（不引入 PageHelper，保证离线构建）
- 接口变更后同步更新 `docs/api/慧学通接口文档.md` 与 `docs/api/分角色接口文档.md`；已下线接口不得再出现在任何文档或用例里
- 修改 AI 链路后至少回归：登录、`/ai/chat/sync`、`/ai/chat`（SSE）、`/knowledge/upload`
