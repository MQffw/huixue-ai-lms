# 🎓 慧学通智能教学管理系统

<div align="center">

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.13-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0.0--M6-blue.svg)](https://docs.spring.io/spring-ai)
[![Java](https://img.shields.io/badge/Java-18-blue.svg)](https://www.oracle.com/java)
[![Vue](https://img.shields.io/badge/Vue.js-3.x-4FC08D.svg)](https://vuejs.org)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-orange.svg)](https://www.mysql.com)
[![Redis](https://img.shields.io/badge/Redis-7.x-red.svg)](https://redis.io)
[![License](https://img.shields.io/badge/license-MIT-yellow.svg)](LICENSE)

**基于 Spring Boot 3.5 + Vue 3 + Spring AI 的现代化培训管理系统 —— 以 AI Agent 为核心的智能教务中台**

[API 文档](docs/api/慧学通接口文档.md) · [问题反馈](https://github.com/MQffw/huixue-ai-lms/issues)

</div>

---

## 项目简介

慧学通是一款面向培训机构的智能教学管理系统，集成了基于 Spring AI 的 AI Agent 智能助手，支持：

- 自然语言查询/统计教务业务数据（员工、班级、学生、考勤、成绩、课表等）；
- 知识库 RAG 检索（制度、流程、通知文档）；
- 多模型动态接入与切换（模型注册表，新增模型零代码改动）；
- 多轮对话上下文消歧（"那教研部有谁"这类隔轮指代）；
- 工具未覆盖时走受控只读 SQL 兜底（四层沙箱 + 角色数据范围防护）。

---

## 功能特性

### 核心业务

系统按最终功能结构收敛为四大模块、三角色（ADMIN / TEACHER / STUDENT）：

| 模块 | 功能 |
|------|------|
| AI 智能体服务 | 智能问答（制度 RAG + 教务数据工具）、智能分析（学业预警 / 学情报告 / 评教分析） |
| 教师 | 教学管理（课程 / 我的课表 / 考勤 / 请假审批 / 学业预警 / 评教分析 / 学情报告）、成绩管理（成绩录入 / 考试维护 / 成绩台账） |
| 学生 | 学业查询（成绩 / 考勤 / 我的课表 / 请假申请 / 学业预警）、教学评价（课程评价 / 教师评价） |
| 管理员 | 系统管理（账号 / 师生班级信息）、AI 配置（文档 / 模型接入配置 / 用量统计）、数据统计 |

### AI 智能助手

```
┌─────────────┐    POST /ai/chat (SSE)    ┌──────────────────┐
│   前端       │ ──────────────────────────→ │ AiChatController │
└─────────────┘                             └────────┬─────────┘
                                                     │
                                                     ▼
                                          ┌──────────────────────┐
                                          │  AiOrchestrator      │
                                          │  (统一编排层)         │
                                          └────────┬─────────────┘
                                                   │
              ┌──────────┬──────────┬───────────────┼──────────────┐
              ▼          ▼          ▼               ▼              ▼
         ┌────────┐ ┌───────┐ ┌────────┐    ┌──────────┐   ┌──────────┐
         │ Guard  │ │Memory │ │Intent  │    │   Tool   │   │  SQL兜底  │
         │安全拦截│ │上下文 │ │Router  │    │ Function │   │ 只读查询  │
         └────────┘ └───────┘ └────────┘    └──────────┘   └──────────┘
```

#### AI 核心能力（已实现）

- **混合流式输出** — 无工具意图（寒暄/文本生成/知识库）走 token 级真流式 SSE；工具意图先同步执行工具、再分块推送最终答案；
- **意图路由** — 规则优先分流（统计/查询/RAG/生成/闲聊），6 类域工具按需注入；
- **多轮上下文消歧** — 最近 2-3 轮对话（含助手回答）注入上下文，"男的分别有谁"可正确承接上一问的"学生"；
- **Function Calling** — Spring AI 原生工具调用，模型自动选择并执行业务工具；
- **只读 SQL 兜底** — 工具未覆盖的问题由模型生成只读 SQL，经四层沙箱（表白名单/只读/危险关键字/子查询深度）校验后执行；
- **知识库 RAG** — 文档上传 → 解析分块 → MySQL 检索 → Re-rank Top3（`embedding_json` 字段已预留向量化升级）；
- **模型注册表** — 模型配置外置 `config/models.json`，支持运行期热更新（`/ai/models` 接口 + 前端配置界面），新增模型零代码改动；
- **密钥加密存储** — API Key 支持环境变量占位或用户输入，明文保存时自动 AES-GCM 加密落盘，接口返回统一脱敏；
- **缓存上下文隔离** — AI 回答缓存 key 含会话 + 上下文指纹，不同上下文互不污染；仅缓存无工具意图的回答；
- **数据脱敏** — 流式链路中实时脱敏手机号/身份证号；
- **会话隔离** — 前端生成 sessionId，每个对话独立存储；
- **异步持久化** — 对话记录异步写入 MySQL，不阻塞响应；
- **AI 用量统计** — 24 小时 Token 趋势、模型占比、总览卡片；
- **全链路追踪** — `AiTrace` 记录一次对话的意图/耗时/工具调用，`TracedToolCallback` 记录每次工具调用，落 `hxt_ai_trace` 与 `hxt_tool_call_log`，`/ai-logs` 可查。

#### 智能分析（已实现）

- **学业预警** — 规则扫描（缺勤次数 / 出勤率 / 挂科数 / 平均分），定时 cron（每日 08:00）+ 手动触发，命中生成预警并给班主任/学生发站内信，教师可处理；
- **学情分析报告** — 班级 / 课程 / 个人三类，AI 生成正文（失败降级为模板），支持导出 docx；
- **评教分析** — 基于教学评价的维度均值、留言汇总与改进建议。

#### 规划中 / 预留

- 语义记忆（LLM 摘要、用户画像）：`hxt_user_ai_profile` 表已建、接口预留，功能未接线；
- 故障自动降级：目前仅客户端创建时降级，请求失败未做二次切换。

### 安全特性

- **统一登录 `/auth/*`** — 图形验证码（Redis 一次性）+ 工号/学号同一入口自动识别；
- **双 token** — access 2 小时（无状态 JWT）+ refresh 7 天（Redis 白名单，旋转一用一换）；
- **登录失败锁定** — 30 分钟滑动窗口内连错 5 次锁 15 分钟（Redis + DB 双写，窗口/锁定时长可配，自动清零）；
- **密码安全** — BCrypt 存储；管理员重置后首次登录强制改密；新增师生由系统代设默认密码并强制改密；
- **接口权限控制** — 拦截器 + `@RequiresRole` 注解 + AOP，越权统一 HTTP 403；
- **数据范围控制** — `ScopeHelper` 两条授权边（班主任带班 ∪ 任课班级×课程）；学生只能访问本人数据；AI 工具层同规则加固（学生禁用自由 SQL，教师禁触学生明细表）；
- **操作日志** — AOP 自动记录到 `emp_log`（不存对话内容）；
- **SQL 多层安全** — 白名单表、只允许 SELECT、DDL/DML 拦截、危险关键字拦截、子查询深度限制、SQL 长度限制；
- **密钥加密** — 模型 API Key 使用 AES-GCM 加密存储，加密密钥来自环境变量 `MODEL_KEY_SECRET`（未配置时使用开发默认密钥并启动告警）；
- **数据验证** — 参数校验目前以 Controller / Service 内手写判断与 `IllegalArgumentException` 为主，DTO 基本未使用 JSR303 注解（前端另有表单校验）；
- **限流防护** — 仅对 `/ai/**` 限流（Guava 单机令牌桶，默认 10 次/秒，超限 HTTP 429），其余业务接口不限流。

---

## 技术栈

### 后端

| 技术 | 版本 | 说明 |
|------|------|------|
| Java | 18 | 编程语言 |
| Spring Boot | 3.5.13 | 应用框架 |
| Spring AI | 1.0.0-M6 | AI 框架（Function Calling + 流式 + Tool） |
| MyBatis | 3.0.5 | ORM 框架（mybatis-spring-boot-starter） |
| MySQL | 8.0 | 数据库 |
| Redis | 7.x（容器） | 对话历史 + AI 回答缓存 + 验证码/刷新令牌 |
| JWT (jjwt) | 0.12.6 | 认证方案（双 token） |
| spring-security-crypto | — | BCrypt 密码哈希（仅 crypto 模块） |

### 前端

| 技术 | 说明 |
|------|------|
| Vue 3 | 渐进式 JavaScript 框架 |
| Vite | 极速构建工具 |
| Element Plus | Vue 3 UI 组件库 |
| ECharts | 可视化图表库 |
| Axios | HTTP 客户端 |
| Vue Router | 路由管理 |
| Pinia | 状态管理 |

### AI 模型

模型通过注册表动态管理，**以 `config/models.json` 为准**（首次启动自动从 `models.json.example` 生成）。默认内置示例：

| 标识 | 默认模型 | 提供商 |
|------|----------|--------|
| deepseek | deepseek-v4-pro | DeepSeek |
| mimo | mimo-v2.5-pro | 小米 |
| longcat | LongCat-2.0 | 美团 |

新增模型：登录后在侧栏 **AI 配置管理 → 模型接入配置** 填写，或 `POST /ai/models`，保存即生效，无需重启。

---

## 快速开始

### 环境要求

| 依赖 | 版本 | 说明 |
|---|---|---|
| JDK | 18+ | 必需 |
| Maven | 3.6+ | 必需 |
| Node.js | 18+ | 前端必需 |
| Docker Desktop | 较新版本 | **推荐**：MySQL / Redis 由容器提供 |
| 一个 OpenAI 兼容模型的 API Key | — | AI 功能必需 |

不用 Docker 时也可在本机装 MySQL 8.0（`127.0.0.1:3307`）与 Redis（`6379`），见方式 B。

### 1. 克隆项目

```bash
git clone https://github.com/MQffw/huixue-ai-lms.git
cd huixue-ai-lms
```

### 2. 配置环境变量（可选）

```bash
cp .env.example .env      # Windows: copy .env.example .env
```

`.env` 已被 gitignore，用于覆盖数据库密码、`MODEL_KEY_SECRET` 等。**不建也能跑**：`application.yml` 里是
`optional:file:./.env`，文件不存在时直接用默认值（此时 `MODEL_KEY_SECRET` 为空，启动会打印一条开发默认密钥告警）。

### 3. 启动依赖（MySQL + Redis）

**方式 A：Docker（推荐）**

```bash
docker compose -f docker-compose.dev.yml up -d --wait
```

容器为 `restart: unless-stopped` 且 Docker Desktop 开机自启，所以**日常开机后无需执行任何命令**，
仅首次创建或执行过 `down` 之后才需要上面这条（`--wait` 会阻塞到健康检查通过）。
首次启动用 `deploy/mysql-init/01-huixuetong.sql` 初始化 `huixuetong` 库（实库 28 张业务表，另有 `schema_version` 与两张 `bak_*` 备份表）。
IDEA 里直接 Run 即可，**不需要任何 `-D` 参数**（应用侧自动启停逻辑已于 2026-11 移除）。

> **全新克隆需要注意**：该 dump 含真实业务数据，已被 `.gitignore` 排除，仓库里只有 `.gitkeep` 占位。
> 也就是说干净克隆后 `deploy/mysql-init/` 是空的，`up` 出来是**空库**。
> 请自备 dump 放进该目录，或改用下面的手工导入，详见 [`docs/env/本地Docker开发环境.md`](docs/env/本地Docker开发环境.md)。

**方式 B：本机依赖**

```sql
CREATE DATABASE huixuetong DEFAULT CHARACTER SET utf8mb4;
USE huixuetong;
SOURCE src/main/resources/db/schema-extend.sql;   -- AI 模块扩展表
```

> `schema-extend.sql` 仅含 AI 模块扩展表；业务基础表（emp/dept/student 等）需从现有库导出导入。

Redis 手工启动：

```bash
D:/Redis-8.8.0-Windows-x64-cygwin/redis-server.exe D:/Redis-8.8.0-Windows-x64-cygwin/redis.conf
```

### 4. 启动后端

```bash
mvn spring-boot:run
```

或在 IDEA 里 Run `HuixuetongApplication`。后端默认端口 `8080`，首次启动会从 `models.json.example` 生成 `config/models.json`。

### 5. 配置模型与密钥

登录系统后，打开侧栏 **AI 配置管理 → 模型接入配置**，编辑模型并填写真实 API Key（保存时自动 AES 加密），或直接编辑 `config/models.json`：

```json
{
  "models": [
    {
      "type": "deepseek",
      "name": "DeepSeek V4 Pro",
      "baseUrl": "https://api.deepseek.com",
      "apiKey": "sk-xxx 或 ${ENV_NAME}",
      "model": "deepseek-v4-pro",
      "temperature": 0.3,
      "maxTokens": 1024,
      "enabled": true
    }
  ]
}
```

- 编辑模型时 **API Key 留空 = 不修改**；
- 生产环境务必设置环境变量 `MODEL_KEY_SECRET`（密钥加密），未设置会降级为开发默认密钥并打印告警；
- `config/models.json` 已被 .gitignore 忽略，不会提交密钥。

### 6. 启动前端

```bash
cd frontend
npm install
npm run dev
```

前端默认端口 `5173`。

### 7. 访问

| 场景 | 地址 | 说明 |
|---|---|---|
| 前端（开发） | http://localhost:5173 | `npm run dev`，`/api` 由 Vite 代理到 8080 |
| 后端 API / Swagger | http://localhost:8080/swagger-ui.html | 直连后端 |
| 前端 + 后端（容器全栈） | http://localhost:8088 | Nginx 反代，单端口，见下方说明 |

**给别人访问 / 交付演示**：全栈容器只暴露 8088，可再挂公网隧道：

```bash
mvn -B -DskipTests package
docker compose -f docker-compose.yml -f docker-compose.local.yml up -d   # 应用 8088
scripts\tunnel.bat                                                       # 可选：公网临时地址（Ctrl+C 或 scripts\tunnel-down.bat 关闭）
```

### 8. 测试账号

| 账号 | 密码 | 角色 |
|--------|------|------|
| 2026300001 | 123456 | 管理员（施耐庵） |
| 2026200002 | 123456 | 教师/班主任（卢俊义） |
| 2026200005 | 123456 | 学工主管（扈三娘，请假二级审批） |
| 2026100001 | 123456 | 学生（段誉，首次登录强制改密） |

> 账号格式：`4 位年份 + 1 位身份码（1 学生 / 2 教师 / 3 管理员）+ 5 位顺序号`，见 `CLAUDE.md`。

---

## 项目结构

```
huixue-ai-lms/
├── src/                              # Spring Boot 后端源码
│   ├── main/java/com/huixuetong/
│   │   ├── ai/
│   │   │   ├── orchestrator/         # AiOrchestratorService 统一编排层
│   │   │   ├── tool/                 # 6 个域 Tool 类 + SQL 兜底工具
│   │   │   ├── advisor/              # Advisor 链（SafeGuard/TokenTracking）
│   │   │   ├── memory/               # 上下文记忆（Redis 历史）
│   │   │   ├── rag/                  # RAG 知识检索
│   │   │   ├── prompt/               # Prompt 模板（7 个）
│   │   │   ├── router/               # IntentRouter 规则意图路由
│   │   │   ├── cache/                # AI 回答缓存（上下文隔离）
│   │   │   ├── schedule/             # 一键排课求解器（贪心+重启+均匀度优化）
│   │   │   ├── trace/                # AI 全链路追踪（AiTrace + TracedToolCallback）
│   │   │   ├── report/               # 学情报告生成
│   │   │   └── warning/              # 学业预警规则扫描
│   │   ├── config/model/             # 模型注册表 + 密钥加密
│   │   ├── controller/               # 27 个控制器（认证/业务/排课/预警/报告等）
│   │   ├── security/                 # @RequiresRole + ScopeHelper 数据范围 + SQL 四层沙箱
│   │   ├── interceptor/              # TokenInterceptor / RateLimitInterceptor
│   │   └── aop/                      # 操作日志切面
│   ├── main/resources/
│   │   ├── prompts/                  # 按意图拆分的 Prompt 模板
│   │   ├── db/migration/             # V2–V15 版本化迁移脚本（建表/字段/编号规则演进；未接入 Flyway，靠 schema_version 手工记账）
│   │   ├── models.json.example       # 模型注册表模板
│   │   └── application.yml           # 配置文件
│   └── test/java/                    # 单元测试
├── frontend/                         # Vue 3 前端源码
├── deploy/                           # 部署资产：nginx 反代、mysql-init、Maven 镜像、MySQL8 模板
├── scripts/                          # tunnel / tunnel-down 两个批处理（容器启停改用 docker 命令）
├── docs/                             # 工程文档，索引见 docs/README.md
│   ├── api/                          # 接口文档（现行 v2.0 + 分角色）+ Apifox 自动化测试接入 + swagger 快照
│   ├── design/                       # 系统架构、数据库设计、权限与安全设计
│   ├── test/                         # 单元测试、接口自动化测试、性能压测方案
│   ├── env/                          # Docker 开发环境、MySQL 8 安装与切换
│   ├── analysis/                     # 系统现状与改进路线、排课与培养方案实施方案
│   ├── ai/                           # AI 目标形态与动工顺序（archive/ 为历史稿）
│   └── sql/                          # 演示数据脚本
├── docker-compose.{yml,dev,debug,host,local}.yml
├── Dockerfile / Dockerfile.runtime / Dockerfile.web
├── config/models.json                # 模型注册表（运行时生成，gitignore）
├── pom.xml
└── README.md
```

> `CLAUDE.md` 是 AI 编程助手的约定文件，必须留在根目录。文档导航见 [`docs/README.md`](docs/README.md)。

---

## AI 模块扩展表

| 表名 | 用途 | 状态 |
|------|------|------|
| `hxt_knowledge_doc` | 知识库文档主表 | 使用中 |
| `hxt_knowledge_chunk` | 文档分块（RAG 核心） | 使用中（`embedding_json` 预留向量化） |
| `hxt_token_usage` | Token 统计 | 使用中 |
| `hxt_ai_chat_record` | 对话记录 | 使用中 |
| `hxt_user_ai_profile` | 用户画像 | 预留（功能未接线） |
| `hxt_ai_trace` | AI 全链路追踪（一次对话一行） | 使用中（`AiTrace` 已接入 `/ai/chat*`，`/ai-logs` 可查） |
| `hxt_tool_call_log` | 工具调用日志 | 使用中（`TracedToolCallback` 包装工具后落表） |
| `hxt_leave` / `hxt_leave_approval` | 请假 + 两级审批流水 | 使用中 |
| `hxt_evaluation` | 教学评价（单表五维打分） | 使用中 |
| `hxt_warning_rule` / `hxt_warning` | 学业预警规则与记录 | 使用中 |
| `hxt_message` | 站内信 | 使用中 |
| `hxt_report` | 学情分析报告 | 使用中 |

---

## API 参考

### 认证说明

登录后获取 JWT 令牌，后续请求需在 Header 中携带：

```
token: eyJhbGciOiJIUzI1NiJ9...
```

### AI 助手

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/ai/chat` | 流式对话（SSE） |
| POST | `/ai/chat/sync` | 同步对话（测试用） |
| GET | `/ai/history?sessionId=xxx` | 加载对话历史 |
| POST | `/ai/cache/clear` | 清除当前用户 AI 缓存 |
| GET | `/ai/models` | 模型列表（apiKey 脱敏） |
| POST | `/ai/models` | 新增/修改模型（保存即生效） |
| DELETE | `/ai/models/{type}` | 删除模型 |

**对话请求体：**

```json
{
  "message": "各班级学生人数统计",
  "modelType": "longcat",
  "sessionId": "550e8400-e29b-41d4-a716-446655440000",
  "history": []
}
```

### AI 统计

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/ai-stats/overview` | 总览统计 |
| GET | `/ai-stats/tokens-24h` | 24 小时 Token 趋势 |
| GET | `/ai-stats/model-distribution` | 模型 Token 占比 |

### 业务接口

| 模块 | 路径 | 权限 |
|------|------|------|
| 认证 | `/auth/*`（验证码/登录/刷新/登出/改密/强制改密/重置） | 公开 + 仅登录 + 重置为 ADMIN |
| 员工 | `/emps` | ADMIN |
| 班级 | `/clazzs` | ADMIN（`/clazzs/list` 放行教师） |
| 学生 | `/students` | ADMIN（`/students/list` 放行教师） |
| 课程 | `/courses` | ADMIN / TEACHER |
| 考勤 | `/attendance` | TEACHER |
| 成绩 | `/scores`（录入/台账/统计） | TEACHER |
| 考试 | `/exams` | TEACHER |
| 课表 | `/schedules` | TEACHER |
| 一键排课 | `/schedules/auto-plan/*` | ADMIN |
| 请假审批 | `/leaves` | TEACHER |
| 学生门户 | `/me/*`（成绩/考勤/课表/请假/评价/预警/培养方案） | STUDENT |
| 评教分析 | `/evaluations/analysis` | ADMIN / TEACHER |
| 学业预警 | `/warnings` | ADMIN / TEACHER |
| 站内信 | `/messages` | 仅登录 |
| 学情报告 | `/reports`（AI 生成 + docx 导出） | TEACHER |
| 培养方案 | `/programs` | ADMIN / TEACHER |
| 教室 | `/rooms` | 读：仅登录；写：ADMIN |
| 学期 | `/terms` | 仅登录 |
| 公告 | `/notices` | ADMIN |
| 报表统计 / 操作日志 | `/report/*` | ADMIN |
| 数据看板 | `/stats/*` | ADMIN |
| AI 对话 | `/ai/chat`、`/ai/chat/sync`、`/ai/history` | 仅登录 |
| 模型注册表 | `/ai/models` | ADMIN（`/available` 仅登录） |
| AI 统计 / 调用日志 | `/ai-stats`、`/ai-logs` | ADMIN |
| 知识库 | `/knowledge` | ADMIN |

详细请求参数与响应格式见 [慧学通接口文档.md](docs/api/慧学通接口文档.md)（v2.0，27 个 Controller / 149 个接口），
按角色查阅见 [分角色接口文档.md](docs/api/分角色接口文档.md)。

---

## 贡献指南

1. Fork 本仓库
2. 创建功能分支 (`git checkout -b feature/AmazingFeature`)
3. 提交更改 (`git commit -m 'Add some AmazingFeature'`)
4. 推送分支 (`git push origin feature/AmazingFeature`)
5. 提交 Pull Request

---

## 许可证

本项目基于 [MIT](LICENSE) 许可证开源。

---

<div align="center">

**🎉 感谢使用 慧学通！**

Made with ❤️ by 慧学通 Team

</div>