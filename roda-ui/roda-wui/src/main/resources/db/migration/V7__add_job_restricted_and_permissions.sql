--
-- Name: jobs restricted, permissions; Type: COLUMN
--
-- Restricted preservation actions: set only on jobs created from now on.
-- Existing rows keep NULL, which means the job is handled as before.
--

ALTER TABLE jobs ADD COLUMN restricted boolean;
ALTER TABLE jobs ADD COLUMN permissions jsonb;
