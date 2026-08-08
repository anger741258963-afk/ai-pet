# P0 Provider Token Budget

## 原因

`deepseek-v4-flash` 默认会输出 `reasoning_content`。旧的统一 200 Token 配置及 300 Token 代码上限会让推理耗尽预算，响应以 `finish_reason=length` 结束且没有最终 `content`。该情况现在明确归类为 `OUTPUT_TRUNCATED`，不会再归为 `UNKNOWN`。

## 任务预算

| 任务 | 初始 Token | 截断重试上限 | thinking |
| --- | ---: | ---: | --- |
| `INTENT_CLASSIFICATION` | 512 | 1024 | disabled |
| `CHAT_REPLY` | 1024 | 2048 | disabled |
| `MEMORY_EXTRACTION` | 1024 | 2048 | disabled |
| `STRUCTURED_OUTPUT` | 1024 | 2048 | disabled |
| `COMPLEX_REASONING` | 4096 | 8192 | enabled |

全局硬上限为 8192；所有配置和重试预算都会被该值限制。DeepSeek OpenAI 兼容接口支持 `thinking.type=enabled/disabled`，因此请求会发送真实字段，不使用无效的本地开关。

## 结束原因与重试

- `stop`：解析正常响应。
- `length`：`OUTPUT_TRUNCATED`，使用同一业务 requestId 重试一次；下一次预算为当前值两倍，并受任务重试上限和 8192 限制。
- 空 `content` 且非 `length`：`PROVIDER_EMPTY_RESPONSE`。
- 超时：`PROVIDER_TIMEOUT`。
- JSON 或结构解析失败：`PROVIDER_INVALID_RESPONSE`。

`reasoning_content` 不作为业务回复、不写入普通日志或数据库。仅从 usage 中记录 reasoning token 数。当前聊天意图识别和记忆提取均为确定性规则，没有辅助 Provider 分类调用；因此不存在“分类 Provider 失败导致聊天 503”的路径。主聊天 Provider 两次截断或最终失败时保留明确的可重试错误码，例如 `CHAT_PROVIDER_OUTPUT_TRUNCATED`。

## 观测与验证

`provider_call_log.feature` 记录任务类型，`retry_count` 记录重试序号，新增 `configured_max_tokens` 和 `finish_reason`；既有字段记录输入、输出、推理 Token、状态、失败码和延迟。未保存推理正文、用户聊天正文或系统 Prompt。

修改文件：`AiTaskType`、`AiTokenBudgetPolicy`、`AiProviderRequestOptions`、Provider 请求/解析、Provider 调用记录、analytics schema、配置与测试。

测试：`mvn -f server-java/pom.xml test`。

## 未解决问题

Provider 的上游可用性、配额和模型行为仍属于外部依赖；两次截断后会停止重试并返回明确业务错误，不会无限重试。
