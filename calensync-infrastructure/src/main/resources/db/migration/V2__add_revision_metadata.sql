-- CalenSync V2: Store full CutOffRule and weekend metadata on dataset_revisions for lossless JDBC round-trips

ALTER TABLE dataset_revisions
    ADD COLUMN zone_id                 VARCHAR(64) NOT NULL DEFAULT 'UTC',
    ADD COLUMN standard_cut_off        TIME        NOT NULL DEFAULT '17:00:00',
    ADD COLUMN default_half_day_cut_off TIME,
    ADD COLUMN weekend_days            VARCHAR(64) NOT NULL DEFAULT 'SATURDAY,SUNDAY';
