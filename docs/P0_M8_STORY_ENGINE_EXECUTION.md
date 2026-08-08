# P0-M8 Story Engine Execution Status

- [x] M1：现有剧情、数据库、锁顺序和调用链审计
- [x] M2：定义模型、加载器、缓存、校验器和发布工具
- [x] M3：通用触发、阶段、建议、决策和受控副作用执行器
- [x] M4：主动消息、共同日记和确定性事实问答配置化
- [x] M5：D01 配置迁移
- [x] M6：D02 配置迁移
- [x] M7：D03 配置迁移
- [x] M8：D04 配置迁移
- [x] M9：旧实例兼容、功能开关与回滚路径
- [x] M10：单元测试和 TEST_GENERIC_STORY_V1
- [x] M11：真实 MySQL D01-D04 迁移验证
- [x] M12：并发与跨用户授权专项
- [x] M13：S7-S17 全量回归
- [x] M14：Unity batch、macOS build 与猫狗 QA
- [x] M15：测试数据清理、DevClock、health 与文档收口

## Final Closure Checklist

- [x] C1：新实例执行入口完全迁移到 GenericStoryEngine
- [x] C2：D01 通用引擎完整执行通过
- [x] C3：D02 通用引擎完整执行通过
- [x] C4：D03 通用引擎完整执行通过
- [x] C5：D04 通用引擎完整执行通过
- [x] C6：旧进行中实例 Legacy fallback 通过
- [x] C7：S16 间歇性 404 根因定位并修复
- [x] C8：S17 实现并稳定通过
- [x] C9：D01→D04 CLEANUP=0 全链路证据完成
- [x] C10：真实 MySQL 并发专项完成
- [x] C11：真实跨用户越权专项完成
- [x] C12：S7～S17 全量回归完成
- [x] C13：Unity batch compile 和 macOS build 完成
- [x] C14：猫狗完整兼容 QA 完成
- [x] C15：测试数据清理、DevClock 和 health 完成
- [x] C16：文档与 CURRENT_STAGE 收口完成

## M1 Baseline

- `story_definition` 已存在：`story_code + version` 唯一，包含独立 JSON 配置列与发布状态索引。
- 事件实例仍使用 `pet_event_record.structured_result_json` 保存 `storyCode`、`phase`、`engineType` 和 `definitionVersion`，不修改业务表结构。
- 统一锁序目标：先锁 `pet_state`，再锁当前 `pet_event_record`，最后处理 `npc_relation`、记忆和消息。
- 迁移前 D01 入口在 `PetService`，D02、D03、D04 分别在三个专用 StoryService；迁移后新实例全部经 Router 进入 Generic，旧服务只在未绑定的历史进行中实例后使用。

## Acceptance Gates

- [x] G1：GenericStoryEngine 通用生命周期完成
- [x] G2：StoryExecutionRouter 完成
- [x] G3：D04 完整迁移
- [x] G4：D01 完整迁移
- [x] G5：D02 完整迁移
- [x] G6：D03 完整迁移
- [x] G7：Legacy 实例兼容完成
- [x] G8：PetService 专用剧情分支清理完成
- [x] G9：真实 MySQL Generic 实例证据完成
- [x] G10：S16、S17、并发与越权完成
- [x] G11：全量回归完成
- [x] G12：Unity 与最终清理完成

## Final Evidence Log

| Check | Command | Result | Exit | Log |
|---|---|---|---:|---|
| Unit | `cd server-java && mvn test` | 85 tests, 0 failures/errors/skips | 0 | `/tmp/p0-m8-final-mvn-test.log` |
| S7 AI | `CLEANUP=1 ./tools/s7-ai-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s7-ai.log` |
| S7 memory | `CLEANUP=1 ./tools/s7-memory-recall-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s7-memory.log` |
| S8 | `CLEANUP=1 ./tools/s8-outing-advice-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s8.log` |
| S9 | `CLEANUP=1 ./tools/s9-outing-return-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s9.log` |
| S10 | `CLEANUP=1 ./tools/s10-user-event-followup-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s10.log` |
| S11 | `CLEANUP=1 ./tools/s11-ai-provider-smoke.sh` | SKIP, Provider not configured | 0 | `/tmp/p0-m8-regression-pass/s11.log` |
| S12 | `CLEANUP=1 ./tools/s12-daily-diary-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s12.log` |
| S13 | `CLEANUP=1 ./tools/s13-chat-truth-memory-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s13.log` |
| S14 | `CLEANUP=1 ./tools/s14-xiaoling-story-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s14.log` |
| S15 | `CLEANUP=1 ./tools/s15-xiaoling-departure-story-smoke.sh` | PASS | 0 | `/tmp/p0-m8-regression-pass/s15.log` |
| S16 | `CLEANUP=1 ./tools/s16-blue-thread-investigation-smoke.sh` | PASS plus 3 consecutive final runs and strengthened ownership snapshot | 0 | `/tmp/p0-m8-regression-pass/s16.log`, `/tmp/p0-m8-s16-final/`, `/tmp/p0-m8-s16-auth-final.log` |
| S17 | `CLEANUP=1 ./tools/s17-story-engine-migration-smoke.sh` | PASS; concurrency-only and strengthened ownership PASS | 0 | `/tmp/p0-m8-regression-pass/s17.log`, `/tmp/p0-m8-s17-concurrency-final.log`, `/tmp/p0-m8-s17-auth-final.log` |
| Unity compile | Unity `-batchmode -quit` | PASS | 0 | `/tmp/p0-m8-unity-compile.log` |
| macOS build | `PrototypeSceneBuilder.BuildMacPrototype` | `Build Finished, Result: Success` | 0 | `/tmp/p0-m8-unity-build.log` |
| CAT/DOG QA | standalone D01-D04 plus loading/error | 11/11 complete, 69 screenshots | 0 | `/tmp/p0-m8-unity-qa/`, `client-unity/VisualQA-P0-M8/` |
| Cleanup | prefix-scoped MySQL delete; DevClock DELETE; health GET | users/pets/events 0, definitions 4, health UP | 0 | final terminal evidence |
