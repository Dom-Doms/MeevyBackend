-- Permettiamo ai documenti di appartenere a un gruppo.
-- I file personali continuano ad appartenere al loro utente.

ALTER TABLE file_resource
    ALTER COLUMN owner_user_id DROP NOT NULL;

-- Gruppo proprietario del documento.
ALTER TABLE file_resource
    ADD COLUMN group_id BIGINT;

ALTER TABLE file_resource
    ADD CONSTRAINT fk_file_resource_group
        FOREIGN KEY (group_id)
            REFERENCES study_group(id)
            ON DELETE CASCADE;

-- Ogni documento appartiene a un utente oppure a un gruppo,
-- mai contemporaneamente a entrambi.
ALTER TABLE file_resource
    ADD CONSTRAINT ck_file_resource_owner
        CHECK (
            (owner_user_id IS NOT NULL AND group_id IS NULL)
                OR
            (owner_user_id IS NULL AND group_id IS NOT NULL)
            );

-- Le materie appartengono allo spazio personale.
-- Un documento del gruppo non può essere associato
-- direttamente alla materia personale di un utente.
ALTER TABLE file_resource
    ADD CONSTRAINT ck_file_resource_group_subject
        CHECK (
            group_id IS NULL OR subject_id IS NULL
            );

-- Velocizza il recupero dei documenti di un gruppo,
-- ordinati dal più recente.
CREATE INDEX idx_file_resource_group
    ON file_resource(group_id, created_at DESC)
    WHERE group_id IS NOT NULL;