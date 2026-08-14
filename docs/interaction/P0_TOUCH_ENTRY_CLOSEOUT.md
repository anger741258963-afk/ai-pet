# P0 Touch Entry Closeout

## 正式入口

- Touch 的主要产品入口是首页 Care 区域的“摸摸”。
- 点击后只出现 `摸摸头顶` / `轻碰脸颊` BottomSheet；选择后立即关闭。
- 继续调用现有 `TOUCH_HEAD` / `TOUCH_CHEEK` Care Action，复用服务端幂等、反应、习惯和偏好链路。
- 成功后在首页场景播放现有效果，并使用服务端 `responseText` 显示宠物气泡；不使用结果弹窗。

## 兼容页

- `/interaction` 保留给旧路由兼容，不再作为正式入口。
- 兼容页完整显示“轻轻摸摸它的头顶或脸颊，看看它会有什么反应。”，宠物与操作紧邻排列，小屏使用滚动布局。

## 验证

- Flutter Widget：覆盖 BottomSheet 两个区域、`TOUCH_HEAD` 提交、首页气泡、无跳页、兼容路由与 320x568 无 overflow。
- iPhone 16 Pro Simulator：`flutter drive` 通过 1 项视觉流程。
- 截图：
  - `docs/qa/evidence/P0_TOUCH_INSIGHT_CLOSEOUT/after_home_touch_sheet.png`
  - `docs/qa/evidence/P0_TOUCH_INSIGHT_CLOSEOUT/after_home_touch_feedback.png`

本轮开始前没有可用的同设备基线截图，因此未伪造“修复前”图片；旧错误行为由回归测试固定。
