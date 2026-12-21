-- Bankverbindungen der Lieferanten und „Betrag bestätigen“ bei Eingangsrechnungen (Issues #545, #546).
--
-- WARUM
-- 1. Lieferanten haben eine oder mehrere Bankverbindungen. Beim Einlesen jeder Eingangsrechnung
--    (ZUGFeRD, XRechnung, KI) wird die IBAN der Rechnung mit diesen Verbindungen abgeglichen. Eine neue
--    IBAN wird nie still übernommen, sondern als „nicht bestätigt“ angelegt (Betrugsschutz: gefälschte
--    Rechnung mit „neuer Bankverbindung“). In die Sammelüberweisung (SEPA-Datei) kommen nur bestätigte.
-- 2. Setzt das Programm eine Rechnung mit Skonto selbst auf bezahlt (Vorauskasse, Lastschrift), ist
--    der gezahlte Betrag nur ein Vorschlag: Die Offenen Posten zeigen „Betrag bestätigen“.
--
-- WAS
--   lieferant_bankverbindung (1:n am Lieferanten, Löschen des Lieferanten nimmt sie mit)
--     iban                IBAN ohne Leerzeichen, groß; je Lieferant eindeutig
--     bic, kontoinhaber, bank_name   optional
--     bestaetigt, bestaetigt_am, bestaetigt_von   wer die Verbindung geprüft hat (Recht „Rechnungen genehmigen“)
--     zuletzt_gesehen_am  letzte Rechnung mit dieser IBAN
--     quelle              HAND, KI, ZUGFERD, XRECHNUNG (VARCHAR ohne CHECK, neue Werte ohne Migration)
--     aktiv, standard     kein Löschen (Nachvollziehbarkeit), höchstens eine Standard-Verbindung je Lieferant
--   lieferant_geschaeftsdokument.bankverbindung_id   Verbindung, die auf der Rechnung stand
--                                                   (Löschen der Verbindung lässt die Rechnung stehen)
--   lieferant_geschaeftsdokument.gezahlt_bestaetigen  Betrag nur vorgeschlagen, bitte bestätigen
--
-- Alte Rechnungen werden nicht nachgelesen; ihre Spalten bleiben leer bzw. false.
--
-- ROBUSTHEIT
-- Nur IF NOT EXISTS und ein DO-Block für den Fremdschlüssel; ein zweiter Lauf ändert nichts.

CREATE TABLE IF NOT EXISTS lieferant_bankverbindung (
    id                  BIGSERIAL PRIMARY KEY,
    lieferant_id        BIGINT       NOT NULL REFERENCES lieferanten (id) ON DELETE CASCADE,
    iban                VARCHAR(34)  NOT NULL,
    bic                 VARCHAR(11),
    kontoinhaber        VARCHAR(140),
    bank_name           VARCHAR(140),
    bestaetigt          BOOLEAN      NOT NULL DEFAULT FALSE,
    bestaetigt_am       TIMESTAMP,
    bestaetigt_von      VARCHAR(200),
    zuletzt_gesehen_am  DATE,
    quelle              VARCHAR(20)  NOT NULL,
    aktiv               BOOLEAN      NOT NULL DEFAULT TRUE,
    standard            BOOLEAN      NOT NULL DEFAULT FALSE,
    erstellt_am         TIMESTAMP    NOT NULL,
    CONSTRAINT uk_lieferant_bankverbindung_iban UNIQUE (lieferant_id, iban)
);

CREATE INDEX IF NOT EXISTS idx_lieferant_bankverbindung_offen
    ON lieferant_bankverbindung (bestaetigt, aktiv);

ALTER TABLE lieferant_geschaeftsdokument
    ADD COLUMN IF NOT EXISTS gezahlt_bestaetigen BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE lieferant_geschaeftsdokument
    ADD COLUMN IF NOT EXISTS bankverbindung_id BIGINT;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_lieferant_gd_bankverbindung') THEN
        ALTER TABLE lieferant_geschaeftsdokument
            ADD CONSTRAINT fk_lieferant_gd_bankverbindung FOREIGN KEY (bankverbindung_id)
                REFERENCES lieferant_bankverbindung (id) ON DELETE SET NULL;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_lieferant_gd_bankverbindung
    ON lieferant_geschaeftsdokument (bankverbindung_id);
