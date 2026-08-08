# P0 服务端事件目录

所有事件版本均为 `1`，数据库名称为小写下划线。允许属性以 `AnalyticsEventType` 为准；未列出的属性和任意正文均被拒绝。

| 事件 | 触发条件 | 推荐幂等键原文 | 允许属性 |
|---|---|---|---|
| `adoption_completed` | 宠物及初始状态已落库 | `{userId}:{adoptionId}` | adoption_id, pet_id, species |
| `chat_request_accepted` | 用户消息已持久化 | `{messageId}` | message_id, pet_id, source |
| `chat_reply_succeeded` | 最终可展示回复已保存 | `{messageId}` | message_id, pet_id, reply_mode, feature, latency_ms |
| `chat_reply_failed` | 最终失败出口 | `{messageId}` | message_id, pet_id, error_type, feature, retry_count |
| `memory_created` | 新记忆行成功创建 | `{memoryId}` | memory_id, memory_type, displayable, candidate, source_type |
| `memory_confirmed` | 候选记忆确认 | `{memoryId}` | memory_id, memory_type |
| `memory_forgotten` | 记忆移除/失效 | `{memoryId}` | memory_id, memory_type |
| `proactive_message_created` | 主动消息已保存 | `{messageId}` | message_id, message_type, target_type, event_record_id |
| `push_notification_created` | push outbox 创建 | `{notificationId}` | notification_id, notification_type |
| `push_send_succeeded` | Provider 确认模拟/真实发送 | `{notificationId}` | notification_id, platform |
| `push_send_failed` | push 最终失败 | `{notificationId}` | notification_id, error_type, platform |
| `push_notification_opened` | 客户端将来可信回传 | `{notificationId}` | notification_id |
| `push_notification_replied` | 客户端将来可信回传 | `{notificationId}` | notification_id |
| `shared_memory_created` | `shared_memory` 新行创建 | `{sharedMemoryId}` | shared_memory_id, event_record_id, memory_type |
| `event_advice_submitted` | 建议匹配并写入规则事实 | `{eventRecordId}` | event_record_id, event_type, advice_type |
| `event_completed` | 事件状态已变 COMPLETED | `{eventRecordId}` | event_record_id, event_type, result_type |
| `provider_call_succeeded` | 单次远端 attempt 成功 | `{providerCallId}` | provider, model, feature, status, latency_bucket, retry_count, pricing_known |
| `provider_call_failed` | 单次远端 attempt 失败 | `{providerCallId}` | provider, model, feature, status, error_type, latency_bucket, retry_count, pricing_known |

当前已接入前九类中的领养、聊天、记忆、主动消息、共同回忆、故事建议/完成，以及两类 Provider 事件。push open/reply 需要未来客户端可信回调，故仅有目录，不伪造事实。
