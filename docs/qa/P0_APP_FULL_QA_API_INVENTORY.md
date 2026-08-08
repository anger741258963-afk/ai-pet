# P0-APP-FULL-QA API 盘点

`PetApi` 实际使用：健康、设备/本地认证、领养、当前宠物/状态/策略/资料、事件、聊天、安全反馈、历史、共同回忆/收藏、关系记忆、触摸、进度、AI 使用、DevClock、日记生成。所有业务 `/pets/{petNo}` 路径由 `OwnedPetResolver` 授权。

| API | 客户端用途 | 读写 | 真实 QA |
|---|---|---|---|
| `GET /health`, `GET /ai/status` | 启动/开发诊断 | 读 | health 200 |
| `POST /auth/device`, local `POST /dev/mock-auth/*` | 登录 | 写 | mock 双账号真实 MySQL 200 |
| `GET /users/me/pet`, `POST /pets/adopt`, `GET/PATCH /pets/{petNo}` | Bootstrap/领养/改名 | 读写 | adopt 200；写库已核对 |
| `GET /state`, `/chat-policy`, `/progress`, `/profile-overview` | 首页/聊天/成长 | 读 | state/policy 200；403 通过 |
| `GET /events/today`, `GET /events/{id}`, `POST /events/{id}/choice`, `POST /advance` | 事件 | 读写 | today 200、404、并发 choice 200/200 |
| `GET /relationship-memories` 与 confirm/patch/delete/important | 关系记忆 | 读写 | 单测；真实跨账号覆盖待补 |
| `GET touch-profile`, `POST touch` | 触摸 | 读写 | 200、同 requestId 一行、403 |
| `GET /memories`, `GET /memories/{id}`, favorite PUT/DELETE | 共同回忆 | 读写 | Widget；真实 D01 完成链待补 |
| legacy diaries 与 favorites/first-memory | 兼容日记 | 读写 | 单测/Widget |
| `POST /replies`, `GET /chat/history`, `GET /ai-usage` | 聊天 | 读写 | 200、相同 requestId 单 user/PET/额度 |
| `POST /chat-safety/feedback` | 安全申诉 | 写 | 单测；真实待补 |
| local `/dev/clock`, `/dev/diaries`, `/dev/auth`, `/dev/chat-debug` | QA/调试 | 读写 | 仅 local；QA 使用 owner-token 能力未调用 |

接口未被 Flutter 正式路径调用：开发 owner-token、chat-debug；保留给 local QA，不能作为生产功能通过依据。
