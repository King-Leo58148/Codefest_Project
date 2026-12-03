-- Run once against an existing database before deploying.
-- Hibernate created a check constraint listing the old notification types, and
-- ddl-auto=update never rewrites it, so inserting a new type would fail.
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
