-- V17__remove_generic_event.sql
-- Rimuove il tipo EVENT dal calendario dei gruppi.
-- Restano le sessioni in presenza e Pomodoro.


-- Prima di modificare i vincoli, controlliamo che non esistano eventi generici da conservare.
-- Non eliminiamo automaticamente dati già salvati.

DO $$
BEGIN

    IF EXISTS (
        SELECT 1
        FROM group_calendar_event
        WHERE type = 'EVENT'
    ) THEN

        RAISE EXCEPTION
            'Esistono eventi generici EVENT. Gestirli prima di applicare la V17.';

END IF;

END $$;


-- Rimuove i vincoli precedenti, che includevano EVENT.

ALTER TABLE group_calendar_event
DROP CONSTRAINT ck_calendar_fields;

ALTER TABLE group_calendar_event
DROP CONSTRAINT ck_calendar_type;


-- Sono ammesse soltanto le due tipologie di sessione.

ALTER TABLE group_calendar_event
    ADD CONSTRAINT ck_calendar_type
        CHECK (
            type IN (
                     'IN_PRESENCE_SESSION',
                     'POMODORO_SESSION'
                )
            );


-- Mantiene le validazioni specifiche dei due tipi.

ALTER TABLE group_calendar_event
    ADD CONSTRAINT ck_calendar_fields
        CHECK (

            (
                type = 'IN_PRESENCE_SESSION'
                    AND location IS NOT NULL
                    AND participant_limit IS NOT NULL
                    AND participant_limit > 0
                )

                OR

            (
                type = 'POMODORO_SESSION'
                    AND location IS NULL
                    AND participant_limit IS NOT NULL
                    AND participant_limit > 0
                )

            );