# P0 宠物场景背景

## 资源契约

- 场景由服务端返回的 `scene.family`、`scene.timePeriod` 和 `scene.version` 选择；Flutter 只做资源注册表解析和未知值降级。
- 当前 family 为湖边小屋、薄雾树林和睡觉角落；每个 family 提供 morning/day/sunset/night 四个时间段。
- 最终源图位于 [background-source](background-source)，映射与版本见 [background-assets-manifest.md](background-assets-manifest.md)。运行时使用 Flutter asset 中的优化副本，不从 `docs` 读取。
- 宠物视觉、气泡和场景背景使用稳定布局约束；小屏允许整体滚动，不为单一机型硬编码位置。

## 事实边界

- 场景 family 来自真实 location/behavior 映射；Story Status 不得覆盖当前 Behavior。
- 时间段由服务端业务时区与统一时钟决定；Flutter 不用设备本地时间重算。
- 未知 family、timePeriod 或 version 使用安全 fallback，不展示内部 code，不加载网络资源。

## 验证范围

自动化覆盖 12 个资源组合、DTO 解析、未知值 fallback、3:2/小屏/大屏布局、气泡避让、地点优先级、业务时区与 DevClock。Android 和实体设备发布验收统一记录在 [../P0_RELEASE_CLOSEOUT.md](../P0_RELEASE_CLOSEOUT.md)，不在本文件保留旧设备矩阵。
