# VirtualAIPet

虚拟 AI 宠物 MVP，当前方向定义为“一只有自己生活的陪伴型 AI 宠物”。已实现 S5 Spring Boot 最小服务端、S6 Unity 联调、S7 AI 表达和 S7.1 首页直聊/记忆连接。

当前已进入 Feature Freeze。只接受缺陷修复、一致性修复、生产基础设施和发布 QA；发布门禁与尚需外部凭据完成的步骤见 [`docs/P0_RELEASE_CLOSEOUT.md`](docs/P0_RELEASE_CLOSEOUT.md)。

## 启动

数据库结构以 `docs/ddl.sql` 为准。确认本机 MySQL 已创建 `ai_pet` 后运行：

```bash
./tools/start-server.sh
```

服务端健康检查：`http://127.0.0.1:8080/api/health`。

默认使用模板。如需启用 DeepSeek OpenAI-compatible Provider，启动前配置：

```bash
export VIRTUAL_PET_AI_MODE=provider
export VIRTUAL_PET_AI_BASE_URL=https://api.deepseek.com
export VIRTUAL_PET_AI_API_KEY='your-api-key'
export VIRTUAL_PET_AI_MODEL=deepseek-v4-flash
./tools/start-server.sh
```

AI 状态可通过 `http://127.0.0.1:8080/api/ai/status` 查询。API Key 只从环境变量读取，不写入仓库或数据库。

当前产品闭环：

- 打开首页即可看到宠物地点、动作和最近一句话
- 首页输入框可直接陪伴聊天
- 服务端保存最近聊天历史
- 明确的用户事实、建议和承诺会沉淀为候选记忆
- 宠物事件、日记和聊天共享同一套记忆上下文
- 每晚 21:00 后生成一篇仅基于已落库事实的共同日记
- 次日访问首页或日记列表时最多补齐最近 3 天；Provider 不可用时仍生成安全模板
- 宠物身份、状态、时间、能力与记忆指令先由数据库和规则回答，不交给 Provider 猜测

## 客户端

项目保留两套客户端，并共用同一套 `server-java` 后端、DTO、认证和世界事实：

- `client-unity/`：现有 Unity 客户端与 3D 表现基线。
- `flutter-client/`：Android、iOS、macOS 独立 Flutter 客户端，已迁移登录、统一宠物领养、Rive 互动模型、首页直聊、聊天历史、事件、D01-D04 状态与共同日记。

Flutter 本地运行示例：

```bash
cd flutter-client
flutter run \
  --dart-define=APP_ENV=local \
  --dart-define=API_BASE_URL=http://127.0.0.1:8080/api
```

使用 Unity `6000.5.2f1` 打开 `client-unity/`，运行场景：

```text
Assets/Game/Scenes/PetSmokeTest.unity
```

也可直接运行已构建的 macOS 应用：

```text
client-unity/Builds/macOS/VirtualAIPet.app
```

## 验证

服务启动后执行：

```bash
./tools/s5-s6-smoke.sh
```

脚本会真实完成设备登录、领养、获取第一天事件、提交选择并查询进度。

S7/S7.1 表达、首页聊天、历史和成本统计可运行：

```bash
./tools/s7-ai-smoke.sh
```

真实 Provider 冒烟只会在完整环境变量存在时调用外部模型：

```bash
./tools/s11-ai-provider-smoke.sh
```

共同日记模板冒烟使用 DevClock，不修改系统时间：

```bash
CLEANUP=1 ./tools/s12-daily-diary-smoke.sh
```

聊天事实边界与记忆隔离验证：

```bash
CLEANUP=1 ./tools/s13-chat-truth-memory-smoke.sh
```

D02「受伤的小翎」两次行动冒烟：

```bash
CLEANUP=1 ./tools/s14-xiaoling-story-smoke.sh
```

```text
GET /api/pets/{petNo}/diaries?limit=20&beforeDate=YYYY-MM-DD
GET /api/pets/{petNo}/diaries/{diaryDate}
```

## 认证

宠物接口需要设备登录返回的 Bearer Token。服务端必须从环境变量配置不提交到仓库的认证密钥：

```bash
export VIRTUAL_PET_AUTH_SECRET='至少 32 字符的随机密钥'
./tools/start-server.sh
```

`POST /api/auth/device` 返回 `accessToken`；后续宠物请求发送 `Authorization: Bearer <accessToken>`。

## 本地账号密码测试

正常的“无权访问这只宠物”表示 Token 已有效，但当前账号并不是该 `petNo` 的主人。Unity 会自动清除失效或跨账号保存的 `petNo` 并回到领养页。

标准的 `./tools/start-server.sh` 会在 `local` Profile 自动开启 mock 登录模块。若未设置认证密钥，脚本会为本次本地服务进程生成一个临时随机密钥；服务重启后旧 Token 会失效。

```bash
./tools/start-server.sh
```

如需跨重启保留登录状态，可自行设置至少 32 位的 `VIRTUAL_PET_AUTH_SECRET`。如需关闭该本地测试入口，启动前设置 `VIRTUAL_PET_MOCK_PASSWORD_AUTH_ENABLED=false`。

使用 Unity 启动参数 `-mockPasswordLogin` 可显示本地测试登录页。账号为 3-32 位字母、数字或下划线，密码至少 4 位；注册或登录后会签发正常 Bearer Token，宠物仍只允许主人访问。

该接口仅会在 `local/dev/test` Profile 且 `VIRTUAL_PET_MOCK_PASSWORD_AUTH_ENABLED=true` 时存在：

```text
POST /api/dev/mock-auth/register
POST /api/dev/mock-auth/login
```

若需要临时打开某一只现有测试宠物，可额外启用 `VIRTUAL_PET_DEV_AUTH_ENABLED=true`，并使用 Unity 参数 `-localDevOwnerToken`。这同样仅适用于 local/dev，生产环境不存在该接口。

## TEXT_FIRST 表现

默认 `VIRTUAL_PET_PRESENTATION_MODE=TEXT_FIRST`：Unity 保留当前模型表现，Flutter 使用统一的 Rive 宠物；外出提议、行动、回家讲述、事实追问与共同日记通过文字呈现。后台地点、NPC、库存和事件仍保留为结构化事实，不需要场景切换或对应 3D 模型。

D02 在 D01 完成后的下一业务日由宠物自主调查触发。小翎是纯文字 NPC：用户可自由建议带回、原地帮助、保持距离或自主决定，宠物按规则完成帮助并把已确认的结果写入聊天、关系和共同日记。
