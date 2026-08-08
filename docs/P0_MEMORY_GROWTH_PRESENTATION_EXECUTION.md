# P0：记忆展示与成长体验收口

**日期：** 2026-07-19  
**状态：** PASS

## 问题与根因

关系记忆页此前直接将 `pet_memory.structured_content.summary/text` 作为展示文案。旧剧情记录中这两个字段可能含有 `ENCOURAGE`、`RETURN_TO_FOREST` 等规则枚举；稳定用户事实也曾以 `用户程序员` 这类数据库式摘要保存。成长页又直接读取这些摘要作为里程碑标题，因此会把内部实现细节暴露给用户。

数据库中的枚举仍是规则、幂等和剧情判定的权威；本轮没有改变它们，也没有迁移或篡改历史事实。

## 展示层收口

- 新增 `UiFactText.memoryText`、`adviceMemory`、`userFact`、`userPreference` 与历史兼容的 `visibleText`。
- `PET_ADVICE` 按 `adviceType` 输出自然语句，例如 `ENCOURAGE` 显示为“你曾鼓励我继续试试看。”, `RETURN_TO_FOREST` 显示为“你曾建议我陪小翎回到树林。”。
- `USER_FACT/OCCUPATION` 显示为“你是一名程序员。”；偏好、互动习惯和宠物偏好均只显示自然语言。
- 关系记忆 API、关系上下文、成长里程碑、共同回忆摘要与详情均经过展示映射。历史正文中的已知 `ENCOURAGE`、`RETURN_TO_FOREST`、`FOUND_FIBER_CLUSTER`、`PET_ADVICE`、`USER_PROFILE` 也会在输出边界清理。
- 新生成的 D01、D03、D04 和 Generic 剧情建议记忆在写入时已写入自然文案，避免继续积累编码式展示文本。

## 成长记录

成长页改为三层真实事实展示：

1. **当前关系**：关系阶段、服务端关系描述与真实陪伴天数；
2. **最近变化**：最多三条服务端里程碑；没有里程碑时明确说明尚在形成习惯，并提供“去陪陪{宠物名}”；
3. **成长轨迹**：按发生日期呈现同一份服务端里程碑，可打开已有真实目标。

共同回忆为空时提供“和{宠物名}聊聊天”；“它记得的事”为空时提供“聊聊彼此喜欢的事”；收藏为空时提供“看看共同回忆”。这些按钮只导航回现有核心流程，不创建虚假回忆或剧情。

## 验证

- `mvn test`：PASS，188 tests。
- `flutter pub get`：PASS。
- `dart format .`：PASS，87 files，0 changed。
- `flutter analyze`：PASS，0 issues。
- `flutter test`：PASS，160 tests。

新增回归覆盖内部建议码与“用户程序员”的自然语言映射、成长页的三层结构、共同回忆与收藏空状态行动入口。

## 后续生命周期修复

关系记忆的“修改”弹窗原先由页面在 `showDialog` 返回后立即释放 `TextEditingController`。弹窗的逆场动画尚可能重建 `TextField`，造成“TextEditingController was used after being disposed”。控制器现改由弹窗自身的 `State` 持有并在该路由真正销毁时释放；新增 Widget 测试覆盖保存、逆场动画与异常检查。

- `flutter analyze`：PASS，0 issues。
- `flutter test`：PASS，161 tests。
