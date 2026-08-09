ALTER TABLE pet_event_record
  ADD COLUMN result_read_at DATETIME(3) NULL COMMENT '用户查看完成事件结果的时间' AFTER completed_at,
  ADD KEY idx_pet_event_result_read (pet_id, status, result_read_at);
