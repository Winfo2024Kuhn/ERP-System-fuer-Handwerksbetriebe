-- BG-Beitrag laut Bescheid je Jahr (Firma → Firmeninformationen → Unfallversicherung).
--
-- WARUM
--   Bisher rechnete das ERP den BG-Anteil der Lohnkosten mit einem pauschalen Satz (Gewerk-Standard oder
--   eigener Satz der Firma). Einmal im Jahr kommt aber der echte Beitragsbescheid der Berufsgenossenschaft
--   (Beitrag und Lohnsumme). Ab jetzt trägt der Admin ihn je Jahr ein:
--   - Erfolgsanalyse: Mit Bescheid zählt für das Jahr genau der Beitrag laut Bescheid, verteilt nach dem
--     Bruttolohn der Monate.
--   - Stundensatz-Rechner: Satz = Beitrag ÷ Lohnsumme des Bescheids des Jahres, sonst des nächstliegenden
--     Jahres (erst früher, dann später), sonst eigener Satz, sonst Gewerk (BgSatzRegel).
--   Höchstens ein Bescheid je Jahr (UNIQUE). Bescheide werden nie gelöscht; jede Korrektur und jeder
--   Korrekturbescheid sichert vorher den alten Stand samt PDF-Verweis in bg_beitragsbescheid_fassung.
--   Wer zuletzt geändert hat (geaendert_von) bzw. wer einen Stand ersetzt hat (ersetzt_von), steht als
--   Anzeigename des PC-Benutzers dabei – wie bei lohnabrechnung_fassung (V458).
--   Die PDFs liegen im Ordner file.bg-bescheid-dir (Standard uploads/bg-bescheide) unter UUID-Namen.
--
-- IDEMPOTENT
--   CREATE TABLE/INDEX IF NOT EXISTS.

CREATE TABLE IF NOT EXISTS bg_beitragsbescheid (
    id                BIGSERIAL PRIMARY KEY,
    jahr              INTEGER        NOT NULL,
    beitrag           NUMERIC(12, 2) NOT NULL,
    lohnsumme         NUMERIC(14, 2) NOT NULL,
    pdf_dateiname     VARCHAR(255),
    pdf_originalname  VARCHAR(255),
    eingetragen_am    TIMESTAMP      NOT NULL,
    geaendert_am      TIMESTAMP      NOT NULL,
    geaendert_von     VARCHAR(200),
    version           BIGINT,
    CONSTRAINT uk_bg_beitragsbescheid_jahr UNIQUE (jahr)
);

CREATE TABLE IF NOT EXISTS bg_beitragsbescheid_fassung (
    id                BIGSERIAL PRIMARY KEY,
    bescheid_id       BIGINT         NOT NULL REFERENCES bg_beitragsbescheid (id),
    jahr              INTEGER        NOT NULL,
    beitrag           NUMERIC(12, 2) NOT NULL,
    lohnsumme         NUMERIC(14, 2) NOT NULL,
    pdf_dateiname     VARCHAR(255),
    pdf_originalname  VARCHAR(255),
    ersetzt_am        TIMESTAMP      NOT NULL,
    ersetzt_von       VARCHAR(200)
);

CREATE INDEX IF NOT EXISTS idx_bg_beitragsbescheid_fassung_bescheid ON bg_beitragsbescheid_fassung (bescheid_id);
