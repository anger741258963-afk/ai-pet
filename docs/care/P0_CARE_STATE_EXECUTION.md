# P0 执行记录：IN PROGRESS

新增 `GET /api/pets/{petNo}/care-state` 和 `POST /api/pets/{petNo}/care-actions`。动作只接受 FEED、TOUCH_HEAD、TOUCH_CHEEK、PLAY、KEEP_COMPANY；所有权由既有 `OwnedPetResolver` 校验。匹配动作清空需求并小幅复用 `pet_relationship_state.comfort`；TIRED 下 PLAY 明确无效。
