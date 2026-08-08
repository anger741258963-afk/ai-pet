# P0 宠物场景背景设计

## 职责边界

12 张稳定背景作为 Flutter 本地资源：首屏不依赖网络、离线仍可展示，且本轮不引入 CDN、下载队列或磁盘缓存。Java 只根据真实宠物状态返回语义协议 `scene={family,timePeriod,version}`；物理路径、图片裁切和视觉锚点只存在于 Flutter。未来如改为 CDN，可由服务端给出 versioned manifest，客户端校验 SHA-256、写入磁盘缓存，并保留本地 WebP fallback。

## 服务端事实规则

`PetSceneResolver` 是唯一场景规则入口，并由 `PetService.state` 组装进 `StateView`。项目实际地点码显式映射如下：`MIST_FOREST`、`MIST_FOREST_EDGE`、`MIST_FOREST_INNER_PATH`、`FOREST`、`FOREST_EDGE` 为森林；`LAKE_HOUSE`、`LAKE_HOUSE_OUTSIDE` 为小屋。实际行为码包含 `IDLE`、`SIT`、`WALK`、`OBSERVE`、`SLEEP`；只有小屋地点的 `SLEEP`/`SLEEPING` 映射到 `SLEEP_CORNER`。森林地点永远优先于睡觉行为。未知地点先使用最后一条已完成事件中的可信地点，再降级 `LAKE_HOUSE`。

`AppClock`（含开发覆盖时钟）按宠物已保存的 IANA 时区计算：05:00–08:59 为 `MORNING`、09:00–16:59 为 `DAY`、17:00–19:59 为 `SUNSET`、20:00–04:59 为 `NIGHT`；空或非法时区使用 `Asia/Shanghai`。协议版本恒为 `1`。

## Flutter 资源与视觉模型

`SceneAssetRegistry` 是唯一资源映射表。未知 family 降级湖边小屋、未知 timePeriod 降级白天；未知版本整体降级 `LAKE_HOUSE_DAY`。每个 `SceneSpec` 使用归一化 `Alignment`，无设备像素定位。卡片内部固定 3:2，手机使用可用宽度，平板/桌面最大 720dp；显示和预加载均通过宽度不超过源图 1536px 的 `ResizeImage`。

Rive 审计结果：`assets/models/pet.riv` 的 artboard 为 `Catbot`，有 9 个 animation 和 1 个 state machine；artboard 含作者制作的深色背景，并非 Flutter 生成。P0 不修改 `.riv`，也不伪造睡眠动画。`PetRiveView` 统一提供 `visualScale`、`visualOffset` 作为资产边界补偿；场景 `petAnchor` 只负责落点，二者不混用。

## 十二张独立 SceneSpec

| Key | petAnchor | petWidth | visual scale / offset | speechBubbleAnchor | statusAnchor |
| --- | --- | ---: | --- | --- | --- |
| lake_house_morning | (-0.02, 0.37) | 0.34 | 1.00 / (0, 0.01) | (0.62, -0.56) | (0, 0.85) |
| lake_house_day | (0.00, 0.39) | 0.34 | 1.00 / (0, 0.01) | (0.64, -0.57) | (0, 0.85) |
| lake_house_sunset | (0.04, 0.40) | 0.34 | 1.00 / (0, 0.01) | (0.63, -0.56) | (0, 0.85) |
| lake_house_night | (0.02, 0.40) | 0.34 | 1.00 / (0, 0.01) | (0.62, -0.56) | (0, 0.85) |
| mist_forest_morning | (-0.08, 0.42) | 0.32 | 0.98 / (0, 0.015) | (0.62, -0.56) | (0, 0.85) |
| mist_forest_day | (-0.06, 0.43) | 0.32 | 0.98 / (0, 0.015) | (0.63, -0.56) | (0, 0.85) |
| mist_forest_sunset | (-0.04, 0.44) | 0.32 | 0.98 / (0, 0.015) | (0.63, -0.56) | (0, 0.85) |
| mist_forest_night | (-0.05, 0.44) | 0.32 | 0.98 / (0, 0.015) | (0.62, -0.56) | (0, 0.85) |
| sleep_corner_morning | (0.08, 0.53) | 0.28 | 0.94 / (0, 0.04) | (-0.55, -0.55) | (0, 0.85) |
| sleep_corner_day | (0.08, 0.53) | 0.28 | 0.94 / (0, 0.04) | (-0.54, -0.55) | (0, 0.85) |
| sleep_corner_sunset | (0.08, 0.53) | 0.28 | 0.94 / (0, 0.04) | (-0.54, -0.55) | (0, 0.85) |
| sleep_corner_night | (0.08, 0.54) | 0.28 | 0.94 / (0, 0.04) | (-0.55, -0.55) | (0, 0.85) |

顶部到底部的轻量透明渐变由 Flutter 叠加，中央保持可见；气泡最多两行，状态标签处于底部低权重区域。首页没有动态事项时不留空白；“最近的回忆”不再作为常驻主卡，共同回忆功能仍保留在二级页面。
