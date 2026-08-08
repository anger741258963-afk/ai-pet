# P0-APP-FULL-QA 路由盘点

盘点日期：2026-07-19。来源为 `flutter-client/lib/app.dart`、`app_route_guard.dart` 与各页面实际导航调用；不是需求文档推测。

| 路由 | 页面/性质 | 可达入口 | 守卫与参数 | QA 状态 |
|---|---|---|---|---|
| `/`, `/splash` | 启动 | 应用冷启动 | Bootstrap 完成前只允许 splash | 自动化覆盖；模拟器待验收 |
| `/auth`, `/auth/local` | 正式登录、本地测试登录 | 启动守卫 | 未认证可达；`local` 仅 local/dev | 自动化覆盖；真机待验收 |
| `/login`, `/login/mock` | 兼容重定向 | 旧深链 | 重定向到 auth | 静态通过 |
| `/legal/privacy`, `/legal/terms` | 法律文本 | 登录/隐私/关于页 | 未认证可达 | Widget 覆盖 |
| `/onboarding/pet` | 引导 1 | 未领养用户 | 按 onboarding step 强制 | Widget 覆盖 |
| `/onboarding/profile` | 引导 2/领养 | 引导 1 | `from` 保留 | Widget 覆盖 |
| `/onboarding/first-chat` | 首次聊天 | 成功领养 | 仅当前 step | Widget 覆盖 |
| `/onboarding/first-memory` | 首次共同回忆 | 首次聊天 | 仅当前 step | Widget 覆盖 |
| `/adoption` | 兼容重定向 | 旧入口 | 重定向至 onboarding/pet | 静态通过 |
| `/home` | 首页 Tab | shell Tab、各 CTA | 已认证、已领养、完成引导 | Widget 覆盖；模拟器待验收 |
| `/chat` | 聊天 Tab | shell Tab、首页/空状态 CTA | 同上 | Widget 覆盖；模拟器待验收 |
| `/profile` | 我的 Tab | shell Tab | 同上 | Widget 覆盖；模拟器待验收 |
| `/memories` | 共同回忆列表 | 我的/收藏 CTA | root navigator | Widget 覆盖 |
| `/memories/:date` | 共同回忆详情 | 列表、收藏、成长里程碑 | 参数为日期或 shared-memory id | Widget 覆盖 |
| `/diary`, `/diaries`, `/diary/:date`, `/diaries/:date`, `/profile/memories` | 兼容重定向 | 旧深链 | 指向 memories | 静态通过 |
| `/profile/favorites` | 收藏 | 我的 | root navigator | Widget 覆盖 |
| `/profile/pet/edit` | 宠物资料编辑 | 我的宠物卡 | root navigator | Widget 覆盖 |
| `/profile/remembered` | 它记得的事 | 我的 | root navigator | Widget 覆盖 |
| `/profile/privacy`, `/profile/account`, `/profile/about` | 二级资料页 | 我的 | root navigator | Widget 覆盖 |
| `/growth` | 成长记录 | 我的 | 已认证后可达 | Widget 覆盖；关系记忆不得误深链 |
| `/interaction` | HEAD/CHEEK 互动 | 首页/主动消息 | 已认证后可达 | Widget/手势覆盖；模拟器待验收 |
| `/events/notification/:id` | 事件通知 | 兼容/通知入口 | event id 必填 | 静态可达，端到端待验收 |
| `/events/:id` | 当前或历史事件详情 | 首页、聊天、成长 | event record id 必填 | Widget/真实 HTTP 覆盖 |
| `/today` | 今日事件兼容入口 | 首页无 record id 时 | 服务端今日事件 | Widget 覆盖 |
| `/settings` | 本地开发设置 | 本地开发入口 | 页面内限制；生产不应露出入口 | Widget/静态；prod 待环境验收 |

发现并修复：关系里程碑原本把 `pet_memory.id` 当作 `shared_memory.id` 传给 `/memories/:id`，会导致 404。现在关系事实没有详情箭头；仅真实共同回忆或事件保留跳转目标。

未实现能力（不纳入 PASS）：手机号验证码、微信、Apple 登录、完整多设备/refresh token/绑定解绑、语音/图片/文件/社区/好友/多宠物群聊、照片生成宠物、外观 DIY、Rive 未支持区域互动。
