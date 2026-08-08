# P0 Provider 调用与成本执行记录

状态：**IN PROGRESS**。主聊天的 OpenAI-compatible Provider 调用经 `PetContentService` → `ProviderCallRecorder` 记录；确定性模板和事实回答不会伪造 Provider 调用。

## 记录流程

`start` 先建立 `IN_FLIGHT` attempt，并返回数据库 `providerCallId`；每次真实远端调用（含 retry）独立一行。`success`/`failure` 写回 token、耗时、错误/HTTP 状态、结束时间和成本，并分别发出 `provider_call_succeeded`/`provider_call_failed`。Prompt 与模型回复永不写入该表。

业务请求通过 `request_id` 关联；Provider 未返回 token 时写 0 token，但价格未知时 `cost_micros=NULL`，绝不猜测或按 0 计入已知平均成本。

## 价格与公式

价格来自 `virtual-pet.analytics.pricing`；默认空配置，表示生产价格 **UNKNOWN**，不根据模型名推断。测试配置使用 `TEST/test-model/it-v1`，不代表生产价格。

所有计算使用 `BigDecimal`，最终总 micros 以 `HALF_UP` 取整，绝不使用 `double`：

```text
cost_micros = inputTokens * inputPricePerMillion
            + cachedInputTokens * cachedInputPricePerMillion
            + outputTokens * outputPricePerMillion
            + reasoningTokens * reasoningPricePerMillion
```

因为“美元/百万 token”乘“百万 micros/美元”相消，上式直接得到 micros。

| 示例（USD/百万：input 2.50、cached 1.25、output 10、reasoning 20） | 结果 |
|---|---:|
| input 1,000,000 + output 200,000 | 4,500,000 micros |
| cached 1,000,000 + reasoning 100,000 | 3,250,000 micros |
| 单 token，价格 0.5 | 0.5 micros → 1 micros（HALF_UP） |

## 范围

聊天 Provider 已接入；日记等路径尚未通过同一 attempt recorder，以免本轮扩展到后续业务阶段。未实现 Flutter 埋点、Micrometer、崩溃监控、APNs 成本或报表页面。
