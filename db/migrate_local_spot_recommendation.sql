-- Run once as vita_app_user after the existing schema has been created.
-- Adds the local recommendation fields and its event/selection-history tables.

ALTER TABLE spots ADD (
    environment_type VARCHAR2(10) DEFAULT 'outdoor' NOT NULL,
    description      VARCHAR2(1000),
    review_excerpt   VARCHAR2(1000)
);

ALTER TABLE spots ADD CONSTRAINT ck_spots_environment_type
    CHECK (environment_type IN ('indoor', 'outdoor'));

CREATE TABLE events (
    id         NUMBER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_date DATE          NOT NULL,
    event_name VARCHAR2(200) NOT NULL,
    spot_id    NUMBER        REFERENCES spots(id),
    area       VARCHAR2(50),
    CONSTRAINT ck_events_target CHECK (spot_id IS NOT NULL OR area IS NOT NULL)
);
CREATE INDEX ix_events_date ON events(event_date);

CREATE TABLE spot_selection_history (
    id          NUMBER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     NUMBER NOT NULL REFERENCES users(id),
    spot_id     NUMBER NOT NULL REFERENCES spots(id),
    selected_at TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT uq_spot_selection_user_spot UNIQUE (user_id, spot_id)
);
