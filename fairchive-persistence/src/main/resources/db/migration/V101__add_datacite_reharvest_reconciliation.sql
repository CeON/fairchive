ALTER TABLE dataset ADD COLUMN IF NOT EXISTS harvestsourceupdatetime TIMESTAMP;
ALTER TABLE clientharvestrun ADD COLUMN IF NOT EXISTS updateddatasetcount BIGINT DEFAULT 0;
ALTER TABLE clientharvestrun ADD COLUMN IF NOT EXISTS unchangeddatasetcount BIGINT DEFAULT 0;
ALTER TABLE clientharvestrun ADD COLUMN IF NOT EXISTS errormessage TEXT;
