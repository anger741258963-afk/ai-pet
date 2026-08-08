# P0-APP-FULL-QA 数据副作用矩阵

| 触发 | 主表 | 关键约束/校验 | QA 核查 |
|---|---|---|---|
| 本地注册 | `user` | `uk_test_code`、`uk_device_id` | 两个同密码账号可创建；重复注册返回 409 |
| 领养 | `pet`, `pet_state`, 初始 `pet_memory`/事件 | 一用户当前宠物、所有权 | QA 数据创建成功 |
| 改名 | `pet.name` | 16 字符、所有权 | Widget/服务层 |
| 聊天 | `pet_chat_session`, `pet_chat_message`, `chat_usage_record`, `ai_usage_daily`, `analytics_event`, 可选记忆 | requestId 幂等、额度、安全先行 | 同 requestId：USER=1、PET=1、usage=1 |
| 事件建议 | `pet_event_record`, `pet_state`, inventory/NPC/memory/diary/proactive | 乐观/幂等与合法选项 | 同 requestId 并发 200/200，事件仅一行 |
| 共同回忆收藏 | `shared_memory_favorite` | `(pet_id,memory_id)` 唯一 | Widget/单测；真实完成事件后待补 |
| 关系记忆 | `pet_memory` | version 乐观锁、status/confirmed | 单测；真实并发待补 |
| 触摸 | `pet_touch_interaction`, `pet_touch_preference`, relation state/可选主动消息 | `(pet_id,request_id)` 唯一 | 同 requestId=1 行、403 不写 |
| 安全反馈 | `chat_safety_feedback` | audit/user/request 关联 | 服务层测试 |
| DevClock | 内存/开发时钟状态 | local profile | 测试结束必须 reset |

所有业务数据按 `user -> pet` 外键清理；QA 账号使用 `MOCK:qa_full_app_%`，最终清理后复核每张表为 0 行。
