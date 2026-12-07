-- Lohnabrechnungen: frühere Fassungen aufbewahren statt überschreiben.
--
-- WARUM
--   Eine Lohnabrechnung lässt sich korrigieren (PUT /api/lohnabrechnungen/{id}: Bruttolohn und PDF).
--   Bisher wurde die alte PDF dabei gelöscht und der alte Bruttolohn überschrieben. Lohnunterlagen
--   müssen aber nachvollziehbar bleiben. Deshalb wird vor jeder Änderung der bisherige Stand
--   (Datei, Dateiname, Brutto, Netto) als Fassung gespeichert – mit Zeitpunkt und Benutzer.
--   Keine PDF wird mehr gelöscht. Wird die Lohnabrechnung selbst gelöscht, gehen ihre Fassungen
--   mit (ON DELETE CASCADE); die Dateien bleiben wie bisher im Ordner liegen.
--
-- IDEMPOTENT
--   CREATE TABLE/INDEX IF NOT EXISTS.

CREATE TABLE IF NOT EXISTS lohnabrechnung_fassung (
    id                      BIGSERIAL PRIMARY KEY,
    lohnabrechnung_id       BIGINT        NOT NULL REFERENCES lohnabrechnung (id) ON DELETE CASCADE,
    gespeicherter_dateiname VARCHAR(255),
    original_dateiname      VARCHAR(255),
    bruttolohn              NUMERIC(10, 2),
    nettolohn               NUMERIC(10, 2),
    ersetzt_am              TIMESTAMP     NOT NULL,
    ersetzt_von             VARCHAR(200)
);

CREATE INDEX IF NOT EXISTS idx_lohnabrechnung_fassung_abrechnung ON lohnabrechnung_fassung (lohnabrechnung_id);
