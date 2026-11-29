-- Stundensatz-Rechner mit der BWA als Quelle der laufenden Kosten (docs/stundensatz-rechner-api.md).
--
-- 1. bwa_upload bekommt Dokumentart (SUMMEN_SALDEN zählt, AUSWERTUNG/UNBEKANNT nicht), Lesestand
--    (lese_status, lese_quelle: LOKAL | KI | HAND), Kontenrahmen (SKR03 | SKR04 | UNBEKANNT) und
--    Herkunft (EMAIL | HOCHGELADEN | HAND). Enums als VARCHAR ohne CHECK.
--    Entfernt werden die toten Spalten der früheren Freigabe und KI-Summe: ai_confidence, analysiert,
--    freigegeben, freigegeben_am, freigegeben_von_id, gesamt_gemeinkosten, kosten_aus_bwa,
--    kosten_aus_rechnungen und ai_raw_json. ai_raw_json enthielt die rohe KI-Antwort samt
--    Personalkosten-Summe; die BWA speichert Lohnzahlen künftig nie (Datensparsamkeit, DSGVO).
--    analyse_datum heißt jetzt „letzter Leseversuch“ und wird beim ersten Lauf geleert, damit der
--    Nachlauf beim Start (BwaAltbestandNachlesen) jede alte BWA einmal lokal (nie per KI) liest.
-- 2. bwa_position: Kostengruppe, Quelle der Zeile und „von Hand geändert“. betrag_monat darf leer
--    sein. Entfernt werden in_rechnungen_gefunden, rechnungssumme, differenz, kategorie,
--    kostenstelle_id, notiz und manuell_korrigiert. Kein Programmteil hat je Zeilen angelegt; falls
--    doch Zeilen ohne Kostengruppe da sind (Handarbeit in der DB), werden sie beim ersten Lauf
--    gelöscht, weil sie Lohnkonten enthalten könnten. Neue Fremdschlüssel-Regel: Zeilen gehen mit
--    ihrer BWA (ON DELETE CASCADE).
-- 3. Neue Tabellen je Jahr für den Rechner: stundensatz_kalkulation (interne Stunden, Gewinn,
--    Wagnis), stundensatz_abteilung_aufschlag, stundensatz_gemeinkosten_eigen (überschriebene
--    Kostenzeilen, Schlüssel "BWA:<GRUPPE>" oder "KS:<id>") und stundensatz_zusatzkosten.
--
-- Idempotent: Spalten und Tabellen mit IF [NOT] EXISTS, Datenänderungen nur beim ersten Lauf
-- (solange die alten Spalten noch da sind), Fremdschlüssel nur, wenn er fehlt.

-- ==================== bwa_upload ====================

ALTER TABLE bwa_upload ADD COLUMN IF NOT EXISTS dokument_art VARCHAR(20) NOT NULL DEFAULT 'UNBEKANNT';
ALTER TABLE bwa_upload ADD COLUMN IF NOT EXISTS lese_status VARCHAR(20) NOT NULL DEFAULT 'NICHT_GELESEN';
ALTER TABLE bwa_upload ADD COLUMN IF NOT EXISTS lese_quelle VARCHAR(10);
ALTER TABLE bwa_upload ADD COLUMN IF NOT EXISTS kontenrahmen VARCHAR(10) NOT NULL DEFAULT 'UNBEKANNT';
ALTER TABLE bwa_upload ADD COLUMN IF NOT EXISTS herkunft VARCHAR(15) NOT NULL DEFAULT 'EMAIL';

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema()
                 AND table_name = 'bwa_upload'
                 AND column_name = 'analysiert') THEN
        -- Erster Lauf: Die alte KI-Analyse zählt nicht mehr, der Nachlauf liest jede BWA neu.
        UPDATE bwa_upload SET analyse_datum = NULL;
    END IF;
END $$;

ALTER TABLE bwa_upload DROP COLUMN IF EXISTS ai_confidence;
ALTER TABLE bwa_upload DROP COLUMN IF EXISTS analysiert;
ALTER TABLE bwa_upload DROP COLUMN IF EXISTS freigegeben;
ALTER TABLE bwa_upload DROP COLUMN IF EXISTS freigegeben_am;
ALTER TABLE bwa_upload DROP COLUMN IF EXISTS freigegeben_von_id;
ALTER TABLE bwa_upload DROP COLUMN IF EXISTS gesamt_gemeinkosten;
ALTER TABLE bwa_upload DROP COLUMN IF EXISTS kosten_aus_bwa;
ALTER TABLE bwa_upload DROP COLUMN IF EXISTS kosten_aus_rechnungen;
ALTER TABLE bwa_upload DROP COLUMN IF EXISTS ai_raw_json;

CREATE INDEX IF NOT EXISTS idx_bwa_upload_jahr ON bwa_upload (jahr);

-- ==================== bwa_position ====================

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema()
                 AND table_name = 'bwa_position'
                 AND column_name = 'in_rechnungen_gefunden') THEN
        -- Erster Lauf: alte Zeilen ohne Kostengruppe nicht übernehmen (könnten Lohnkonten sein).
        DELETE FROM bwa_position;
    END IF;
END $$;

ALTER TABLE bwa_position DROP COLUMN IF EXISTS in_rechnungen_gefunden;
ALTER TABLE bwa_position DROP COLUMN IF EXISTS rechnungssumme;
ALTER TABLE bwa_position DROP COLUMN IF EXISTS differenz;
ALTER TABLE bwa_position DROP COLUMN IF EXISTS kategorie;
ALTER TABLE bwa_position DROP COLUMN IF EXISTS kostenstelle_id;
ALTER TABLE bwa_position DROP COLUMN IF EXISTS notiz;
ALTER TABLE bwa_position DROP COLUMN IF EXISTS manuell_korrigiert;

ALTER TABLE bwa_position ADD COLUMN IF NOT EXISTS kostengruppe VARCHAR(30) NOT NULL DEFAULT 'SONSTIGES';
ALTER TABLE bwa_position ADD COLUMN IF NOT EXISTS quelle VARCHAR(10) NOT NULL DEFAULT 'HAND';
ALTER TABLE bwa_position ADD COLUMN IF NOT EXISTS manuell_geaendert BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE bwa_position ALTER COLUMN betrag_monat DROP NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_bwa_position_bwa_upload') THEN
        DELETE FROM bwa_position p WHERE NOT EXISTS (SELECT 1 FROM bwa_upload u WHERE u.id = p.bwa_upload_id);
        ALTER TABLE bwa_position
            ADD CONSTRAINT fk_bwa_position_bwa_upload FOREIGN KEY (bwa_upload_id)
                REFERENCES bwa_upload (id) ON DELETE CASCADE;
    END IF;
END $$;

-- ==================== Stundensatz-Rechner je Jahr ====================

CREATE TABLE IF NOT EXISTS stundensatz_kalkulation (
    jahr INTEGER PRIMARY KEY,
    interne_quote_prozent INTEGER NOT NULL,
    gewinn_prozent NUMERIC(5, 2) NOT NULL,
    wagnis_prozent NUMERIC(5, 2) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS stundensatz_abteilung_aufschlag (
    id BIGSERIAL PRIMARY KEY,
    jahr INTEGER NOT NULL,
    abteilung_id BIGINT NOT NULL REFERENCES abteilung (id) ON DELETE CASCADE,
    aufschlag_euro NUMERIC(10, 2) NOT NULL,
    CONSTRAINT uk_stundensatz_abteilung_aufschlag UNIQUE (jahr, abteilung_id)
);

CREATE TABLE IF NOT EXISTS stundensatz_gemeinkosten_eigen (
    id BIGSERIAL PRIMARY KEY,
    jahr INTEGER NOT NULL,
    schluessel VARCHAR(60) NOT NULL,
    betrag_jahr NUMERIC(14, 2) NOT NULL,
    CONSTRAINT uk_stundensatz_gemeinkosten_eigen UNIQUE (jahr, schluessel)
);

CREATE TABLE IF NOT EXISTS stundensatz_zusatzkosten (
    id BIGSERIAL PRIMARY KEY,
    jahr INTEGER NOT NULL,
    bezeichnung VARCHAR(120) NOT NULL,
    betrag_jahr NUMERIC(14, 2) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_stundensatz_zusatzkosten_jahr ON stundensatz_zusatzkosten (jahr);
