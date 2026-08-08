# API 映射

所有 `/pets/**` 请求自动携带 `Authorization: Bearer {token}`。领养请求仍按现有 DTO 发送 `userNo`，服务端使用 Token 的 currentUserId 与 `OwnedPetResolver.requireUserNo` 二次校验；宠物接口继续以 currentUserId + petNo 校验归属。

| Flutter 页面/能力 | 方法与路径 | 请求模型 | 响应模型 | 认证 |
| --- | --- | --- | --- | --- |
| 快速开始 | POST `/auth/device` | `DeviceLoginRequest` | `UserView` | 否 |
| local/dev 注册 | POST `/dev/mock-auth/register` | `MockPasswordRequest` | `UserView` | 否 |
| local/dev 登录 | POST `/dev/mock-auth/login` | `MockPasswordRequest` | `UserView` | 否 |
| 领养 | POST `/pets/adopt` | `AdoptRequest` | `PetView` | 是 |
| 宠物初始化 | GET `/pets/{petNo}` | - | `PetView` | 是 |
| 首页状态 | GET `/pets/{petNo}/state` | - | `StateView` | 是 |
| 生活天数 | GET `/pets/{petNo}/progress` | - | `ProgressView` | 是 |
| 首页/历史聊天 | POST `/pets/{petNo}/replies` | `PetReplyRequest` | `PetReplyView` | 是 |
| 聊天历史 | GET `/pets/{petNo}/chat/history` | - | `ChatHistoryView` | 是 |
| 今天事件 | GET `/pets/{petNo}/events/today` | - | `EventView` | 是 |
| 事件选择 | POST `/pets/{petNo}/events/{recordId}/choice` | `ChoiceRequest` | `ChoiceResult` | 是 |
| 日记列表 | GET `/pets/{petNo}/diaries?limit=20&beforeDate=` | - | `DiaryListView` | 是 |
| 日记详情 | GET `/pets/{petNo}/diaries/{date}` | - | `DiaryDetailView` | 是 |
| 每日额度状态 | GET `/ai/status` | - | `AiStatusView` | 否 |
| 已用额度 | GET `/pets/{petNo}/ai-usage` | - | `AiUsageView` | 是 |
| Health | GET `/health` | - | `HealthView` | 否 |
| 推进状态 | POST `/pets/{petNo}/advance` | `AdvanceRequest` | `StateView` | 是 |
| DevClock 设置/重置 | POST/DELETE `/dev/clock` | `ClockOverrideRequest` | `ClockOverrideView` | 环境限制 |
| 开发日记生成 | POST `/dev/diaries/{petNo}/generate?diaryDate=` | query | `DiaryDetailView` | 是且环境限制 |

## 状态码

- 401：清理 Token、userNo、petNo 和所有用户作用域内存状态，回登录。
- 403：展示归属错误；启动读取到跨账号 petNo 时清除 petNo 并回领养。
- 404：展示内容不存在；启动宠物不存在时同样回领养。
- 409：提示状态已变化并允许刷新。
- 429：展示今日聊天次数已用完。
- 500+：统一为服务暂时不可用并提供重试。
- 超时/断网/解析失败：分别使用产品语言，不记录或展示完整 Token。

## 已知后端兼容边界

当前 `PetService.chatHistory` 固定 `LIMIT 10`，且 `ChatMessageView` 不返回 requestId。Flutter 会展示全部实际返回消息，并保留 messageId/requestId 去重与未来分页接口，但不修改后端来伪造“最近 30 条”。

当前 `AdoptRequest` 仍要求 `species` 且服务端只接受既有枚举。Flutter 产品层已统一为单一宠物，领养请求暂固定发送 `CAT` 作为协议兼容值；界面、状态与业务逻辑均不再使用猫/狗分支。
