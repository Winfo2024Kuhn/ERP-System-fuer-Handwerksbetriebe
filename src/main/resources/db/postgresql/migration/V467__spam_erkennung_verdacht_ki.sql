-- Spam-Erkennung verbessern (Issue #387): klare Fälle entscheiden feste Regeln, unklare eine günstige KI,
-- und was dann noch unsicher ist, bleibt mit „Vielleicht Spam“ im Posteingang.
--
-- WARUM
-- Die Bewertung bestand zu 60 % aus einem Lernfilter (Bayes) mit kaum Beispielen. Er fällt weg, die
-- Regelpunkte zählen zu 100 % (Nutzerentscheidung 13.12.2026). Neu: die Spam-Kennzeichnung des
-- Mail-Anbieters, die Prüfung auf gefälschte Absendernamen („Sparkasse“ <info@xyz-shop.example>) und
-- eine KI-Prüfung unklarer Mails mit Tagesgrenze.
--
-- WAS
--   email.from_anzeigename      Anzeigename des Absenders aus dem From-Kopf (bereinigt, höchstens 200
--                               Zeichen). Bestehende Mails bleiben leer: Nichts bewertet sie neu.
--   ki_tagesverbrauch           Zähler je KI-Funktion und Tag (funktion, tag, anzahl), atomar hochgezählt
--                               per INSERT … ON CONFLICT. Grundlage der Tagesgrenze
--                               ai.funktion.spam_pruefung.tageslimit und der Spam-Auswertung.
--   idx_email_spam_verdacht     Teil-Index für Mails mit Verdacht (einordnung_verdacht gesetzt, nicht
--                               gelöscht), nach Sendedatum: Posteingangs-Filter „verdacht=true“, Glocke
--                               „Vielleicht Spam“ und Auswertung zählen nur diese wenigen Zeilen.
--   spam_token_count,           Tabellen des entfernten Lernfilters – gelöscht. Sie enthielten nur
--   spam_model_stats            Wortzählungen, keine Mails; die Mails selbst bleiben unberührt.
--
-- ROBUSTHEIT
-- ADD COLUMN / CREATE ... IF NOT EXISTS und DROP ... IF EXISTS: ein zweiter Lauf ändert nichts.

ALTER TABLE email ADD COLUMN IF NOT EXISTS from_anzeigename VARCHAR(200);

CREATE TABLE IF NOT EXISTS ki_tagesverbrauch (
    funktion VARCHAR(40) NOT NULL,
    tag      DATE        NOT NULL,
    anzahl   INTEGER     NOT NULL DEFAULT 0,
    CONSTRAINT pk_ki_tagesverbrauch PRIMARY KEY (funktion, tag)
);

CREATE INDEX IF NOT EXISTS idx_email_spam_verdacht ON email (sent_at DESC)
    WHERE einordnung_verdacht IS NOT NULL AND deleted_at IS NULL;

DROP TABLE IF EXISTS spam_token_count;
DROP TABLE IF EXISTS spam_model_stats;
