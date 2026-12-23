-- Kleinunternehmer-Modus nach § 19 UStG (Issue #486, Teil 1).
--
-- WARUM
--   Betriebe mit Kleinunternehmerregelung dürfen auf keinem Dokument Umsatzsteuer ausweisen; zu
--   Unrecht ausgewiesene Steuer schulden sie dem Finanzamt (§ 14c UStG). Bisher rechneten alle
--   Ausgangsdokumente fest mit 19 %.
--
-- WAS
--   firmeninformation.kleinunternehmer              Schalter unter Firma → Steuerliche Angaben.
--   ausgangs_geschaeftsdokument.steuerart           Umsatzsteuer des Dokuments, mwst_satz folgt ihr.
--   ausgangs_dokument_stand.steuerart               dieselbe Angabe je festgehaltenem Stand.
--   ausgangs_geschaeftsdokument_audit.steuerart     dieselbe Angabe je Änderungsprotokoll-Eintrag.
--   Werte: Java-Enum Steuerart (REGEL, KLEINUNTERNEHMER). Bewusst ohne CHECK, damit eine weitere
--   Steuerart (§ 13b UStG) keine Schemaänderung braucht.
--
-- ALTBESTAND
--   Alles Bestehende bekommt REGEL, der Schalter steht auf aus: Verhalten wie bisher. mwst_satz wird
--   nicht angefasst, auch wenn ein altes Dokument einen anderen Satz als 0.19 trägt. Der Hash der
--   Änderungsprotokoll-Kette bezieht REGEL nicht ein; bestehende Ketten bleiben gültig.
--
-- ROBUSTHEIT
--   ADD COLUMN IF NOT EXISTS mit Vorgabewert – ein zweiter Lauf ändert nichts.

ALTER TABLE firmeninformation
    ADD COLUMN IF NOT EXISTS kleinunternehmer BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE ausgangs_geschaeftsdokument
    ADD COLUMN IF NOT EXISTS steuerart VARCHAR(30) NOT NULL DEFAULT 'REGEL';

ALTER TABLE ausgangs_dokument_stand
    ADD COLUMN IF NOT EXISTS steuerart VARCHAR(30) NOT NULL DEFAULT 'REGEL';

ALTER TABLE ausgangs_geschaeftsdokument_audit
    ADD COLUMN IF NOT EXISTS steuerart VARCHAR(30) NOT NULL DEFAULT 'REGEL';
