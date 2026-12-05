-- Lohnabrechnungen: fehlende Monate benennen, von Hand nachtragen, „Kein Lohn“ vermerken.
--
-- WARUM
--   Die Erfolgsanalyse rechnet mit den tatsächlichen Lohnkosten aus den Lohnabrechnungen. Fehlt
--   eine Abrechnung, sind die Kosten des Monats zu niedrig. Die Analyse nennt deshalb jetzt je
--   Mitarbeiter und Monat, welche Abrechnung fehlt. Zwei Wege, eine Lücke zu schließen:
--     1. Lohn von Hand nachtragen (Bruttolohn, PDF freiwillig) – POST /api/lohnabrechnungen.
--        Ohne PDF gibt es keine gespeicherte Datei, deshalb darf gespeicherter_dateiname leer sein.
--        Herkunft steht in status = 'VON_HAND'.
--     2. Vermerk „Kein Lohn in diesem Monat“ (unbezahlter Urlaub, Elternzeit …) – neue Tabelle
--        lohnabrechnung_kein_lohn, je Mitarbeiter und Monat höchstens ein Vermerk.
--   Wird ein Mitarbeiter gelöscht, gehen seine Vermerke mit (ON DELETE CASCADE).
--
-- IDEMPOTENT
--   CREATE TABLE/INDEX IF NOT EXISTS; DROP NOT NULL ist bei einer zweiten Ausführung wirkungslos.

CREATE TABLE IF NOT EXISTS lohnabrechnung_kein_lohn (
    id             BIGSERIAL PRIMARY KEY,
    mitarbeiter_id BIGINT    NOT NULL REFERENCES mitarbeiter (id) ON DELETE CASCADE,
    jahr           INTEGER   NOT NULL,
    monat          INTEGER   NOT NULL CHECK (monat BETWEEN 1 AND 12),
    erstellt_am    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_lohnabrechnung_kein_lohn_monat UNIQUE (mitarbeiter_id, jahr, monat)
);

CREATE INDEX IF NOT EXISTS idx_lohnabrechnung_kein_lohn_jahr ON lohnabrechnung_kein_lohn (jahr);

ALTER TABLE lohnabrechnung ALTER COLUMN gespeicherter_dateiname DROP NOT NULL;
