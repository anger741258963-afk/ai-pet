# P0 单人照顾闭环：IN PROGRESS

服务端以 `pet_state`、`pet_relationship_state` 与用户时区时钟决定当前需求；触摸仍由既有 `pet_touch_interaction`/`pet_touch_preference` 管理。新增的最小状态表保存稳定需求，交互表以 `(pet_id, request_id)` 保证幂等。

需求每三小时确定性刷新：睡眠/RESTING 优先 TIRED，外出与准备外出不可照顾；其余以 petId、日期、三小时桶稳定产生 HUNGRY、WANTS_PLAY、WANTS_COMPANY 或 NONE。没有惩罚、恶化或关系倒扣。
