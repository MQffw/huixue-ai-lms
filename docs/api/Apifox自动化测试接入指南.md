# Apifox 接入与接口自动化指南

> **状态**：现行 · **最后核对**：2026-12-07 · 文档索引导航见 [../README.md](../README.md)
>
> **口径**：本文只写当前仓库可验证的接入方式。接口定义以 [慧学通接口文档.md](慧学通接口文档.md)（v2.0，149 个接口）
> 与 `docs/api/swagger.json` / `swagger.yaml`（2026-12-07 重新导出）为准。
>
> **历史脚本已移出仓库**：`tools/export_openapi.py`、`tools/gen_openapi.py` 与 `apifox/` 资产（openapi.json、后置脚本）
> 已于 2026-11 移出，存放在 `C:\Users\mq\IdeaProjects\_hxt-archive\2026-11-13\`。其中的 `openapi.json` 含已下线接口，**不要直接导入**。

---

## 0. 两条可用接入路径

| 路径 | 做法 | 适用 |
|---|---|---|
| **A. URL 直连（推荐）** | Apifox → 导入数据 → OpenAPI/Swagger → **URL** 填 `http://localhost:8080/v3/api-docs`，可开「数据源绑定」定期同步 | 后端在本机运行，接口变更自动跟进 |
| **B. 快照文件导入** | 导入 `docs/api/swagger.json` 或 `swagger.yaml` | 后端不在本机、或需要固定版本基线 |

`/v3/api-docs/**` 已在 `WebConfig` 中被 `TokenInterceptor` 放行，**无需 token** 即可拉取。

> 限制：Apifox 网页版 / 云端项目访问不到本机 localhost，此时只能用方式 B，或先做内网穿透。

## 1. OpenAPI 分组现状（6 个分组 + 默认组）

`/v3/api-docs/swagger-config` 当前返回：

| 分组 | 地址 | 路径数 |
|---|---|---|
| 默认组（全量） | `/v3/api-docs` | **117**（覆盖全部 27 个 tag） |
| AI智能助手 | `/v3/api-docs/AI智能助手` | 7 |
| 业务管理 | `/v3/api-docs/业务管理` | 15 |
| 学生事务 | `/v3/api-docs/学生事务` | 15 |
| 教学管理 | `/v3/api-docs/教学管理` | 8 |
| 知识库管理 | `/v3/api-docs/知识库管理` | 5 |
| 系统服务 | `/v3/api-docs/系统服务` | 16 |

- **导入默认组即可拿到全量接口**；6 个分组文档是按 `@Tag` 归类的子集，路径数之和（66）小于默认组（117）。
- 中文分组名需要 URL 编码，用 Apifox URL 导入时直接填默认组地址最省事。
- 导出 YAML 用 `http://localhost:8080/v3/api-docs.yaml`。
- 接口变更后需重新导出快照（方式 B 才会更新），否则 Apifox 会保留已下线接口。

## 2. 导入

**界面**：项目设置 → 导入数据 → OpenAPI / Swagger → 上传 `docs/api/swagger.json`（或填 URL）→ 勾选「同步接口分组 / 覆盖已有接口」。

**CLI（可脚本化 / 上 CI）**：

```bash
npm i -g apifox-cli@latest --registry=https://registry.npmmirror.com/
apifox auth login --with-token <API访问令牌>     # 头像 → 账号设置 → API 访问令牌
apifox project list                              # 拿到 projectId
apifox import docs/api/swagger.json --project 123456
```

**导入后按 tag 校验（应为 27 个，与接口文档章节一一对应）**：
登录认证、员工管理、学员管理、班级管理、课程管理、考勤管理、成绩管理、考试管理、课表查询、一键排课、
培养方案、教室管理、学期、学生门户、请假审批、评教分析、学业预警、站内信、公告管理、学情报告、
AI智能助手、模型注册表、AI统计、AI调用日志、知识库管理、数据看板、报表统计。

> 若导入后出现「部门管理 / 缴费管理 / 就业管理 / 违纪管理 / 学历统计 / 性别统计」等 tag，说明用的是旧快照，必须重新导出。

## 3. 环境与鉴权

| 配置项 | 值 |
|---|---|
| 环境：本地 | 前置 URL `http://localhost:8080` |
| 鉴权方式 | API Key → **in: header**、**name: `token`**、value `{{token}}`（也支持 `Authorization: Bearer`，但项目主用 `token` 头） |
| 公开端点 | `/auth/captcha`、`/auth/login`、`/auth/refresh`、`/auth/logout`（`TokenInterceptor` 放行） |
| 令牌 | access 2 小时；refresh 7 天，**旋转一用一换**（旧 refresh 立即作废） |

**登录后置脚本**（提取 accessToken，注意字段名不是 `token`）：

```js
var res = pm.response.json();
if (res.code === 1 && res.data && res.data.accessToken) {
    pm.environment.set("token", res.data.accessToken);
    pm.environment.set("refreshToken", res.data.refreshToken);
}
```

登录响应结构（`POST /auth/login`）：

```json
{
  "code": 1, "msg": "success",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "refreshToken": "eyJhbGciOiJIUzI1NiJ9...",
    "expiresIn": 7200,
    "user": { "id": 3, "type": "teacher", "role": "ADMIN", "name": "施耐庵", "username": "2026300001", "mustChangePassword": false }
  }
}
```

登录前必须先调 `GET /auth/captcha` 拿 `captchaId` + `img`，验证码一次性（TTL 5 分钟，校验后即删除）。

**测试账号**（密码均为 `123456`）：

| 账号 | 角色 | 备注 |
|---|---|---|
| `2026300001` | 管理员 | — |
| `2026200002` | 教师 / 班主任 | — |
| `2026200005` | 学工主管 | 请假二级审批 |
| `2026100001` | 学生 | 首次登录强制改密（`mustChangePassword=true`，需走 `PUT /auth/password/force`） |

## 4. 断言口径（最容易踩坑）

- **必须断言 `body.code`，不能只看 HTTP 状态码**：Controller 内 `return Result.error(403/404/500, ...)` 时 **HTTP 仍是 200**；
  只有抛异常才映射真实状态码（400/403/404/415/500/502）。
- 真实 HTTP 状态码只在这些场景出现：未登录/令牌无效 `401`、越权 `403`、参数异常 `400`、AI 限流 `429`、SSE 正常 `200 text/event-stream`。
- 成功判定是 `code === 1`（**不是 200**）。
- 分页响应只有 `total` 与 `rows`，**没有** `page` / `pageSize`。
- `PageQueryParam` 的 `pageSize` 在 `getStart()` 中被钳制为 100；`GET /scores/ledger` 传 500 也只会返回前 100 条。

```js
pm.test("业务码 code = 1", function () { pm.expect(pm.response.json().code).to.eql(1); });
pm.test("响应时间 < 2000ms", function () { pm.expect(pm.response.responseTime).to.be.below(2000); });
```

## 5. 用例设计建议

**单接口最小用例集（3 条）**：

1. 正向：合法参数 → `code=1`；
2. 参数异常：缺必填 / 类型错误 / 越界 → `code=0` 或 HTTP 400，msg 明确；
3. 鉴权异常：不带 `token` → HTTP 401。

**必须额外覆盖的三个维度**：

| 维度 | 说明 |
|---|---|
| 角色维度 | 同一接口分别用 ADMIN / TEACHER / STUDENT 三种 token 调用，核对 403 与返回差异（例如 `/reports/*` 仅 TEACHER、`/me/*` 仅 STUDENT） |
| 数据范围 | 教师只能看到「班主任带班 ∪ 任课班级」的数据、学生只能看到本人数据；当前 `/students/list`、`/clazzs/list`、考勤模块**未做范围过滤**，需按缺陷用例登记（见接口文档附录 A1/A2） |
| 错误码语义 | 区分「HTTP 200 + `code=403/404`」与「HTTP 403/404」，两类都要有用例 |

**参数边界**：项目 DTO 基本没有 JSR303 注解，校验是 Controller / Service 内手写 `if`，
边界值需按代码逐接口枚举（可参考接口文档各接口的「校验/默认值」列）。

## 6. 推荐自动化场景（全部使用现存接口）

| 场景 | 步骤 | 关键断言 |
|---|---|---|
| **SC01 登录鉴权链路** | `GET /auth/captcha` → `POST /auth/login` → `GET /emps`（带 token）→ `GET /emps`（不带 token）→ `POST /auth/refresh` → `POST /auth/logout` | 401 拦截、refresh 旋转后旧令牌失效 |
| **SC02 班级-学员主流程** | `GET /clazzs/list` → `POST /students` → `GET /students?page=1&pageSize=10` → `PUT /students` → `DELETE /students/{ids}` | 增删改查闭环 + 清理 |
| **SC03 教师数据范围** | 教师 token 调 `GET /clazzs/list`、`GET /students/list`、`GET /attendance`、`GET /scores` | 预期按 `ScopeHelper` 过滤；当前为已知越权风险 |
| **SC04 学生门户** | 学生 token 调 `/me/profile`、`/me/scores`、`/me/attendance`、`/me/schedule`、`/me/warnings`；再用教师 token 调 `/me/profile` | 仅本人数据；教师访问 `/me/*` 必 403 |
| **SC05 请假两级审批** | 学生 `POST /me/leaves` → 教师 `GET /leaves/pending` → `POST /leaves/{id}/approve` → 学生 `GET /me/leaves/{id}` | 状态流转与审批流水一致 |
| **SC06 预警与站内信** | `POST /warnings/scan` → `GET /warnings` → `POST /warnings/{id}/handle` → `GET /messages/unread-count` → `POST /messages/read-all` | 扫描幂等性（当前仅按「未处理」去重，见 A14） |
| **SC07 学情报告** | `POST /reports/generate` → `GET /reports` → `GET /reports/{id}` → `GET /reports/{id}/export` | docx 下载；管理员 token 预期 403 |
| **SC08 AI 链路** | `POST /ai/chat/sync` → `GET /ai/history` → `GET /ai-logs` → `GET /ai-logs/{traceId}`；SSE 另测 `POST /ai/chat` | SSE 帧序列 `meta` → `cite` → `delta` → `done` |
| **SC09 数据看板口径** | `GET /stats/dashboard` 分别传不同 `termId` | 核对各主题是否随学期变化（已知口径不一致，见 A11） |
| **SC10 模型与知识库** | `GET /ai/models`（apiKey 脱敏）→ `POST /knowledge/upload` → `GET /knowledge/search` → `DELETE /knowledge/documents/{id}` | 密钥不落明文、检索命中分块 |

**变量传递**：步骤「后置操作 → 提取变量」把响应字段存为环境变量，下一步用 `{{varName}}` 引用。
**数据清理**：删除步骤放场景末尾，并在场景设置勾选「即使前序步骤失败也执行」。

## 7. 运行与接入 CI

```bash
apifox run -t <scenarioId> -e <envId> -r cli,html          # 本地跑
apifox run -t <scenarioId> -e <envId> -d ./testdata.csv    # 数据驱动
```

- 断言全过退出码 `0`，有失败为非零 → 流水线可直接卡点。
- 报告格式：`cli` / `html` / `json` / `junit`。
- CI 里不要用登录态令牌，改用 `--access-token <Secret>`。

## 8. 本项目需要注意的坑

| 项 | 说明 |
|---|---|
| 鉴权头是 `token` | `TokenInterceptor` 读 `token` 头（也兼容 `Authorization: Bearer`），不是只认 Bearer |
| 限流只作用于 AI | `rate-limiter.ai-paths` 默认仅 `/ai/**`，10 次/秒，超限 HTTP 429；**其余业务接口不限流**（历史文档写「普通接口 100 次/秒」已不成立） |
| AI 用例依赖模型 | 需先在 `config/models.json` 配好可用模型与 API Key，否则 AI 用例必然失败 |
| SSE 断言 | `POST /ai/chat` 是 `text/event-stream`，自动化断言改用 `POST /ai/chat/sync`；SSE 单独做帧序列校验 |
| 批量删除参数位置不统一 | `DELETE /emps?ids=1,2`（query）、`DELETE /students/{ids}`（path）、`DELETE /clazzs/batch/{ids}`、`/scores/batch/{ids}`、`/attendance/batch/{ids}`、`/notices/batch/{ids}`、`/rooms/batch/{ids}`、`/courses/batch/{ids}`（path） |
| 静默成功 | `DELETE /scores/{id}`、`DELETE /exams/{id}` 对不存在的 ID 直接返回成功，断言不能只看不报错 |
| 无 JSR303 | 参数校验为手写 `if`，边界用例需按代码枚举 |
| 快照会过期 | `docs/api/swagger.json` 是 2026-12-07 导出的快照；接口变更后需重新导出再导入 |
| 演示拦截器未启用 | `DemoInterceptor` 类存在但未注册到 `WebConfig`，不会限制写操作 |

## 9. 资产位置

| 位置 | 内容 | 是否可直接用 |
|---|---|---|
| `docs/api/swagger.json`、`swagger.yaml` | 2026-12-07 导出的全量快照（117 路径 / 27 tag） | 是 |
| `docs/api/慧学通接口文档.md` | 149 个接口的参数、响应、权限与已知风险 | 是（文档基准） |
| `docs/api/分角色接口文档.md` | 三角色接口清单与权限矩阵 | 是 |
| `C:\Users\mq\IdeaProjects\_hxt-archive\2026-11-13\apifox\` | 历史 `openapi.json` 与后置脚本模板 | 否（含已下线接口，脚本已不在仓库） |
| `C:\Users\mq\IdeaProjects\_hxt-archive\2026-11-13\backup\` | 历史数据库备份 | 否 |
