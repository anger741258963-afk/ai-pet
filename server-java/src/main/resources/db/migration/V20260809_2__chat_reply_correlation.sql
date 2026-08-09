ALTER TABLE pet_chat_message
  ADD COLUMN reply_to_message_id BIGINT UNSIGNED NULL COMMENT 'PET回复精确关联的USER消息ID；主动消息为空' AFTER request_id,
  ADD UNIQUE KEY uk_pet_chat_message_reply_to (reply_to_message_id),
  ADD CONSTRAINT fk_pet_chat_message_reply_to
    FOREIGN KEY (reply_to_message_id) REFERENCES pet_chat_message(id)
    ON DELETE SET NULL ON UPDATE CASCADE;

-- Deliberately no historical backfill. Only new replies receive a correlation.
