# P0 宠物场景背景执行记录

## 资源

- PNG 源图：`docs/design/background-source/`，12 张，均为 1536×1024。
- Flutter 运行时资源：`flutter-client/assets/backgrounds/scenes/`，12 张 `.webp`；`pubspec.yaml` 只声明该目录和既有 `pet.riv`，PNG 不进入 Flutter 资源声明。
- 使用 `cwebp -q 85`。对全部源图的比较为：q82 = 2,657,676 B，q85 = 3,091,146 B，q88 = 3,672,182 B；q85 在体积和细节之间取中间值，并通过 `dwebp` 解码检查。原 PNG 共 31,405,085 B，运行时 WebP 共 3,091,146 B，原始资源体积减少 90.16%。安装包的可归因新增资源载荷为 3.09 MB；本工作区没有改造前 IPA 基线，不能伪造完整 IPA 前后差值。

## 服务端

`PetSceneResolver` 位于 `server-java/.../service/`，不在 Controller 散落规则。`ApiModels.SceneView` 和 `StateView.scene` 保留了既有地点、行为、情绪字段；`PetService.state` 将规则结果附加到真实状态 DTO。服务端从不返回 asset path 或 URL。

## Flutter

首页读取服务端的 `PetSceneView`，用 `SceneAssetRegistry.resolveProtocol` 映射资源；缺失或未知版本显示稳定湖边小屋白天 fallback。`PetHeroCard` 以 `AspectRatio(3/2)`、`ConstrainedBox(maxWidth: 720)`、`LayoutBuilder`、`Alignment` 叠放背景、Rive、表达气泡和状态，不使用固定屏幕坐标。图片加载错误由 `errorBuilder` 留在稳定舞台色，不会白屏。

当前背景由 `ResizeImage` 按实际物理宽度解码，宽度限制 1536；只显示当前场景，同时预加载同 family 的下一时间段。恢复前台会调用首页 `refresh()`，再按服务端事实重新判断场景。没有启动时解码全部 12 张图片。

## 调试与发布边界

仅 `kDebugMode` 注册 `/dev/scene-preview`。页面使用真实本地 WebP 与真实 Rive，不读写数据库；可切换 3×4 场景、Rive 表现、320/390/430dp 模拟宽度、3×3 网格和三个锚点，并显示完整 `SceneSpec`。调试路由支持 query，例如 `/dev/scene-preview?family=SLEEP_CORNER&timePeriod=NIGHT&behavior=SLEEPING&viewport=COMPACT`，便于固定场景截图。正式构建不注册该路由。

## 已知约束

`Catbot` artboard 自带深色背景，P0 按“不修改 pet.riv”约束保留；这是资源本身的视觉限制，不把它误记为 Flutter 背景。尚无改造前 IPA 或同一设备基线性能档案，因此首显耗时和峰值内存不写成虚构数值；图片载荷、解码策略和场景切换的资源预加载已可验证。
