# VirtualAIPet 当前开发 SOP

## 1. 开始前

1. 阅读 [CURRENT_STAGE.md](CURRENT_STAGE.md)、[PRODUCT_SCOPE.md](PRODUCT_SCOPE.md) 与相关领域最终文档。
2. 检查 `git status --short`，保留用户已有修改；不得覆盖无关脏文件。
3. 从当前代码、DTO、数据库和测试确认真实行为，不从旧报告推断。
4. Feature Freeze 下先判断任务是否属于 BUG、一致性、生产基础设施或发布 QA；否则停止扩展。

## 2. 实现原则

- 服务端拥有世界事实，Flutter 只展示和提交意图。
- 确定性事实和业务动作先于 Provider；AI 不直接改事件、关系、偏好或记忆。
- 复用现有表、事务和 metadata；没有必要不新增表。
- 猫狗共享业务逻辑。
- 不修改 `client-unity/Assets/ThirdParty` 原文件。
- 不引入微服务、MQ、Redis、向量数据库或与任务无关的新依赖。

## 3. 验证

Java 变更：

```bash
mvn -f server-java/pom.xml test
```

Flutter 变更：

```bash
cd flutter-client
flutter analyze
flutter test
```

涉及事务、并发、JSON/MySQL 语义时，运行对应真实 MySQL gate。涉及 UI 状态时，使用真实服务端状态和模拟器验证，不通过 Flutter 假数据替代事实验收。

发布级验证统一以 [P0_RELEASE_CLOSEOUT.md](P0_RELEASE_CLOSEOUT.md) 和 `tools/p0-release-closeout.sh` 为准。凭据扫描失败时不得跳过或写成 PASS。

## 4. 文档规则

- 只更新当前基线或对应领域最终文档。
- 不新增执行日报、阶段计划、重复审计或 before/after 图片目录。
- 测试数量只记录在发布收口文档；领域文档记录规则与覆盖范围，避免每轮数字漂移。
- 未完成能力写入产品边界或发布阻塞，不保留 `IN PROGRESS` 中间稿。
- 最终文档的相对链接必须可解析，截图只保留仍作为最终验收证据的文件。

## 5. 完成标准

实现、自动化、必要的真实 MySQL/模拟器验收和最终文档必须互相一致。报告真实结果与阻塞，不因“页面看起来正常”跳过服务端事实验证，也不因测试通过宣称签名或商店发布完成。
