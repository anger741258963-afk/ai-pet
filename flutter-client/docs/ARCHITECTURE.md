# Flutter 客户端架构

## 边界

Flutter 只负责展示、输入、请求、加载与错误状态。`displayState`、`pendingDecision`、`proactiveMessage`、事件结果、NPC/地点事实和日记正文全部来自服务端；客户端不推断或补写剧情事实。

## 分层

- `config/`：读取 `APP_ENV` 与唯一的 `API_BASE_URL`。
- `core/api/`：Dio、Bearer 拦截器、HTTP 错误翻译、真实接口实现和可替换网关。
- `core/storage/`：Token 安全存储与普通偏好存储。
- `pet/animation`：对业务暴露 mood、talking、sleeping、tap、blink 语义并维护原生动画时间线。
- `pet/config`：声明 DOG/CAT 的真实分层资源、能力与归一化旋转 pivot。
- `pet/view`：用统一 1600×1600 画布、Stack、Transform 和 Opacity 合成宠物。
- `models/`：按 Java `ApiModels` 手写的 nullable JSON 模型和自然语言 fallback。
- `features/auth`：Token、userNo、petNo 和账号切换生命周期。
- `features/bootstrap`：恢复会话、校验已保存宠物并分流登录/领养/首页。
- `features/home`：PetState、HomeState、首页展示与直聊组合。
- `features/chat`：临时消息、发送、重试、历史刷新和去重。
- `features/events`：今天事件与旧事件选择接口。
- `features/diary`：日记列表与详情。
- `features/settings`：账号退出及受环境限制的开发工具。

## 状态与并发

AuthState、PetState、HomeState、ChatState、DiaryState、EventState 分开维护。首页、聊天和日记加载使用请求版本号，较旧请求不会覆盖较新结果；发送与领养期间会禁用重复操作。401 由拦截器清理全部认证，账号变化会重置宠物、首页、聊天、事件和日记内存状态。

聊天发送先加入带 requestId 的临时用户消息并立即进入 thinking。成功后加入临时回复，再以服务端历史替换；若历史刷新失败，已确认的本地回复保留到下一次刷新。去重顺序为 `messageId`、`requestId`、角色/类型/时间/内容签名。

## 路由

`/` 启动，`/login` 与 `/login/mock` 认证，`/adoption` 领养，`/home` 首页，`/chat` 历史，`/today` 事件，`/diaries` 与 `/diaries/:date` 日记，`/settings` 设置。路由守卫基于 BootstrapState 与 AuthState，不能以客户端 userId 绕过归属校验。

## 响应式

所有页面位于 SafeArea；内容使用 ListView、SingleChildScrollView、Wrap 与约束宽度，不使用 Unity 的绝对锚点。首页和聊天输入区固定在可用视口底部，Scaffold 在键盘出现时自动缩放，长内容独立滚动。

## 宠物视觉

业务层通过 `PetAnimationController` 控制宠物，不依赖渲染实现。`PetAnimatedView` 根据服务端已有 `species` 选择 DOG/CAT config，运行时只使用 Flutter SDK 动画与项目内 PNG；睡眠覆盖心情，Talking、Blink、Tap 作为 overlay。测试环境默认关闭持续动画以保证 Widget 测试可稳定 settle，并单独覆盖资源、状态、CAT 无 sad mouth 回退和销毁生命周期。

当前服务端 `AdoptRequest` 仍强制要求旧 `species` 字段，所以领养页仍在协议层发送兼容值 `CAT`；已存在的 DOG/CAT 服务端值都可以解析到对应视觉 config。
