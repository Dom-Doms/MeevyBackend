
-- Consente di registrare il ban di un utente nello storico delle segnalazioni.

ALTER TABLE report_history
DROP CONSTRAINT ck_report_history_action;

ALTER TABLE report_history
    ADD CONSTRAINT ck_report_history_action
        CHECK (
    action IN (
    'CREATED',
    'TAKEN_IN_CHARGE',
    'ESCALATED',
    'MEMBER_REMOVED',
    'USER_BANNED',
    'RESOLVED',
    'REJECTED'
    )
    );
