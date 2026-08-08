# Unity 到 Flutter 迁移

| Unity 当前页面 | Flutter 页面 | 结果 |
| --- | --- | --- |
| LoginChoice | `/login` | 设备快速开始完整迁移；mock 入口仅非 production 显示 |
| MockPasswordLogin | `/login/mock` | 登录、注册、校验、账号切换清理完整迁移 |
| Loading / NetworkError | `/` 与统一状态组件 | Loading、产品语言错误和重试完整迁移 |
| Adoption | `/adoption` | 原生分层宠物、中文名、16 字符、草稿、禁用和防重复提交完整迁移 |
| Home | `/home` | 名字、生活天数、自然状态、displayState、精力心情、主动消息、决策、直聊完整迁移 |
| ChatHistory | `/chat` | 左右气泡、剧情卡片、日期、重载、建议、thinking、重试完整迁移 |
| Event / Result | `/today` | 今天事件、选项、完成结果与返回完整迁移 |
| DiaryList | `/diaries` | 列表、摘要、空/加载/错误态完整迁移 |
| DiaryDetail | `/diaries/:date` | 日期、标题、正文、情绪、长文滚动完整迁移 |
| 命令行 local/dev QA | `/settings` | Health、推进、DevClock、环境、认证状态、日记生成、用量检查迁移为受控菜单 |

Unity 的旧 `ShowReply` 独立回复页已不在当前主流程；Flutter 遵循当前首页直聊与聊天记录交互，没有恢复一个额外全屏等待页。

## D01-D04

Flutter 对事件编号无硬编码。D01-D04 的 `displayState`、`pendingDecision`、`quickReplies` 和 `proactiveMessage` 由 `/state` 统一展示；建议继续通过 `/replies` 提交，事件推进与事实落库由服务端完成。日记标题、摘要、正文和宠物语气完全使用服务端响应，因此 D01-D04 事实边界保持服务端权威。

## 宠物视觉迁移

- 不复制 `Assets/ThirdParty` 的 Cat/Dog FBX。
- 不迁移 Animator、待机/走路/庆祝动作和 Unity 场景。
- 不嵌入 Unity 或 Unity as a Library。
- 领养、首页和今天事件统一使用 `PetAnimatedView` 与 DOG/CAT 分层 PNG，不加载旧 `.riv` 资源。
- Flutter 不显示猫/狗选择；服务端已有 `species` 只用于解析对应视觉 config，领养协议兼容字段保持不变。

## 行为差异

- Flutter 使用滚动、自适应约束和系统键盘 inset，不复刻 Unity 绝对坐标。
- Flutter Token 使用 Keychain/Keystore；Unity 当前 Token 位于 PlayerPrefs。
- Flutter 对未知枚举提供自然语言 fallback，不显示 `HOME_IDLE`、eventId、requestId 或结构化 JSON。
- 后端历史真实上限为 10 条，因此 Flutter 与 Unity 一样无法在不改后端的前提下取得 30 条。
