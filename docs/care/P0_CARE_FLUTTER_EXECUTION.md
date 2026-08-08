# P0 单人照顾闭环 Flutter 执行记录

首页从服务端 `care-state` 读取当前需求、可照顾性、可执行动作与推荐动作；不在客户端推断规则。只要 `careAvailable=true`，首页就展示 `availableActions` 中的照顾入口；推荐项仅做高亮，`NONE` 状态仍显示四类可执行互动。`careAvailable=false` 时不展示动作，并说明当前不可互动。

FEED、PLAY、KEEP_COMPANY 直接使用统一 `care-actions` 请求和服务端 requestId；“摸摸”先打开头部／脸颊选择，再分别提交 `TOUCH_HEAD`／`TOUCH_CHEEK`。请求进行中会阻止重复点击。结果不再使用底部弹层：场景反馈完成后，服务端自然反馈显示在宠物气泡中，随后刷新首页状态。

## P0 轻量动作反馈

`care-actions` 额外返回稳定的 `reactionCode` 与 `repeatStage`，例如 `ENJOYED`、`SATISFIED`、`PLAYFUL`、`RELAXED`、`SATURATED`、`ALREADY_SATISFIED`、`TIRED` 以及 `FRESH`／`FAMILIAR`／`SATURATED`。服务端不返回资源文件名。

首页在收到该响应后，先播放本地 Flutter 反馈，再显示服务端文案：喂食显示食盆，首次摸头或摸脸颊显示爱心，饱和或敏感触摸显示休息提示，陪玩显示玩具，陪伴休息显示场景微暗和柔和光晕。宠物本体只使用短暂缩放和偏移；未修改 `pet.riv`。
