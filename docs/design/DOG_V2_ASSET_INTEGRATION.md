# DOG V2 资源集成

## 当前正式资源

- 项目路径：`flutter-client/assets/pets/dog_v2/`
- 视觉基准：`reference_full_character.png`
- 小头像：`expression_neutral.png`
- 配置入口：`DogAssetRegistry` → `DogVisualConfig` → `PetVisualConfigResolver` → `PetAnimatedView`
- 设计锁定：一立耳一折耳、暖灰/奶油白、棕色眼睛、温柔中性略好奇、蓝色领巾独立。

旧 `flutter-client/assets/pets/dog/` 与 `assets/models/pet.riv` 暂时保留，不删除；当前 `flutter-client/lib` 已不引用旧狗路径，加载失败也不会回退旧狗。

## 当前渲染方式

DOG V2 大图统一使用 `reference_full_character.png` 和 `BoxFit.contain`，小于等于 96dp 的聊天/关系头像使用官方 `expression_neutral.png`，头像加载失败优先回退正式全角色参考图。现有 Flutter idle、tap、happy、sad、sleeping、talking 状态继续提供整体彩动、scale/translate 和页面 overlay 反馈，不伪造新的 `.riv`。

猫继续使用原 1600×1600 公共画布分层 renderer，资源和配置未替换。

## 已注册分层

`body`、`head`、`ear_left/right`、`eyebrow_left/right`、`eye_left/right`、`pupil_left/right`、`eyelid_left/right`、`mouth_neutral/happy/open/sad`、`paw_front_left/right`、`paw_back_left/right`、`tail`、`bandana` 已由 `DogAssetRegistry` 统一注册。

原包图层是不同尺寸的局部裁切图，manifest 只有局部 pivot，没有公共画布 position。当前 Flutter 不能在不猜位置的情况下像旧 1600×1600 图层一样直接叠放，因此本轮不做伪装配。

## 后续 Rive Rig

后续单独生产 `dog_v2.riv` 时必须：

1. 以 `reference_full_character.png` 做像素装配基准；
2. 依据 `manifest.json`、`animation_spec.json` 校准图层位置、pivot、遮挡顺序和蓝色领巾独立性；
3. 覆盖当前 idle/blink/tap/happy/sad/sleeping/talking 业务语义；
4. 在正式调用全部切换且测试通过前保留当前 Flutter reference renderer 和旧资产；
5. 不通过生成假 `.riv` 或重新设计角色绕过 Rig。

## iPhone 16 Pro 验收

- [领养页](../qa/evidence/DOG_V2/dog_v2_adoption.png)
- [湖边小屋](../qa/evidence/DOG_V2/dog_v2_home_lake_house.png)
- [薄雾树林](../qa/evidence/DOG_V2/dog_v2_home_mist_forest.png)
- [睡觉角落](../qa/evidence/DOG_V2/dog_v2_home_sleep_corner.png)
- [聊天](../qa/evidence/DOG_V2/dog_v2_chat.png)
- [我的](../qa/evidence/DOG_V2/dog_v2_profile.png)

验收确认六处为同一 DOG V2，无旧橙色狗、白/黑背景块、异常裁剪或比例拉伸。Flutter Analyze 0 问题，Flutter Test 273 项通过；iPhone 16 Pro `flutter drive` 2 项通过。
