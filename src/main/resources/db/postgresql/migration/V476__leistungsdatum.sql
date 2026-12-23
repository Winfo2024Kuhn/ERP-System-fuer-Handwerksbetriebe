-- Leistungsdatum als Tag oder Zeitraum am Ausgangsdokument (Issue #567).
--
-- WARUM
--   Das Leistungsdatum (§ 14 UStG) stand bisher nur als freier Text in einem Textbaustein. Die
--   E-Rechnung kannte es deshalb nicht und nannte immer das Rechnungsdatum.
--
-- WAS
--   ausgangs_geschaeftsdokument und ausgangs_dokument_stand bekommen je zwei Spalten:
--   leistungsdatum       Tag oder Beginn der Arbeiten; NULL = nichts eingetragen
--   leistungsdatum_bis   Ende der Arbeiten; NULL = einzelner Tag
--   Die Regeln (Ende nicht ohne Beginn, nicht davor) prüft der Server (Leistungszeitraum).
--
-- ALTBESTAND
--   Bleibt NULL. Kein Nachtragen: Der Text der alten Bausteine ist nicht sicher auslesbar, und die
--   Fingerabdrücke bestehender Stände bleiben so gültig (das Datum zählt nur mit, wenn es gesetzt ist).
--
-- ROBUSTHEIT
--   ADD COLUMN IF NOT EXISTS – ein zweiter Lauf ändert nichts.

ALTER TABLE ausgangs_geschaeftsdokument
    ADD COLUMN IF NOT EXISTS leistungsdatum DATE,
    ADD COLUMN IF NOT EXISTS leistungsdatum_bis DATE;

ALTER TABLE ausgangs_dokument_stand
    ADD COLUMN IF NOT EXISTS leistungsdatum DATE,
    ADD COLUMN IF NOT EXISTS leistungsdatum_bis DATE;
