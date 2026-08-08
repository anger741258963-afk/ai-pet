ALTER TABLE pet_care_interaction
  ADD COLUMN reaction_code VARCHAR(32) NOT NULL DEFAULT 'NEUTRAL' AFTER result_code,
  ADD COLUMN repeat_stage VARCHAR(32) NOT NULL DEFAULT 'FRESH' AFTER reaction_code;
