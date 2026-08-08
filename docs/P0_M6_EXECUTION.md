# P0-M6 Execution Status

- [x] M1：事实问答、Provider 边界、主动消息、日记和结算幂等测试完成
- [x] M2：完整 mvn test 通过
- [x] M3：S15 三种结果真实 MySQL 验证通过
- [x] M4：D03 真实 MySQL 并发专项通过
- [x] M5：D03 跨用户权限专项通过
- [x] M6：S7-S15 全量回归完成
- [x] M7：Unity batch、macOS build、猫狗 TEXT_FIRST QA 完成
- [x] M8：测试数据清理、DevClock 重置、health 检查完成
- [x] M9：CURRENT_STAGE.md 更新并完成 P0-M6 PASS 收口

## Evidence Log

| Milestone | Command | Result | Notes / Log |
| --- | --- | --- | --- |
| M1 | `mvn test`; `CLEANUP=1 ./tools/s15-xiaoling-departure-story-smoke.sh` | PASS | 55 unit tests. S15 asks 20 D03 fact questions, verifies deterministic fallback and `ai-usage.requestCount=0`; verifies four proactive request IDs, diary, result and memory counts. |
| M2 | `cd server-java && mvn test` | PASS | Tests run: 55, Failures: 0, Errors: 0, Skipped: 0. |
| M3 | `CLEANUP=1 ./tools/s15-xiaoling-departure-story-smoke.sh` | PASS | Real MySQL: `RETURN_TO_FOREST`, `STAY_NEAR_LAKE_HOUSE`, and `CONTINUE_RECOVERY`. |
| M4 | `CLEANUP=1 ONLY_CONCURRENCY=1 ./tools/s15-xiaoling-departure-story-smoke.sh` and full S15 | PASS | Trigger, observation advance, advice submit and settlement each leave one D03 event/message/memory result. |
| M5 | `CLEANUP=1 ./tools/s15-xiaoling-departure-story-smoke.sh` | PASS | A cannot read or mutate B's D03 state, event, chat, diary, progress or advance endpoint; B database snapshot is unchanged. |
| M6 | S7, S8, S9, S10, S12, S13, S14, S15; S11 | PASS / SKIP | S7-S10 and S12-S15 PASS. S11 explicitly SKIP because no real Provider is configured. |
| M7 | Unity `-batchmode -quit`; `PrototypeSceneBuilder.BuildMacPrototype`; cat/dog `-qaXiaolingDeparture` | PASS | Compile log `/tmp/virtual-ai-pet-unity-compile.log`; build log `/tmp/virtual-ai-pet-unity-build.log`; QA logs `/tmp/virtual-ai-pet-qa-cat-gfx.log`, `/tmp/virtual-ai-pet-qa-dog-gfx.log`. |
| M8 | MySQL cleanup; `DELETE /api/dev/clock`; `GET /api/health` | PASS | `s15-xiaoling-*` and `visual-qa-*` user counts are 0. Health response is `UP`. |
| M9 | `docs/CURRENT_STAGE.md` | PASS | P0-M6 is recorded as PASS; D04 remains unstarted. |

## Fixes Found During Execution

- Qualified the D03 `pet_event_record`/`pet_state` join columns to remove a MySQL ambiguous-column 500.
- Propagated the real D03 event record ID when saving the pet reply, avoiding a foreign-key 500 after advice had already been accepted.
- Treated a duplicate request ID whose first request is still saving its deterministic reply as an in-progress idempotent response instead of returning 500.
- Corrected S14's preserved B-user context and explicit Authorization headers so its cross-user test tests the intended accounts.
- Returned 404 for an unmapped resource instead of converting it to a generic 500.
