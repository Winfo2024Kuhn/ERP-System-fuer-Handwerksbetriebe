-- Finanzen-Recht, Lohn-Recht je Abteilung, feste Kosten und das BWA-Ergebnis für die Erfolgsanalyse.
--
-- WARUM
--   Die Erfolgsanalyse zeigte für 2026 deutlich mehr Gewinn als die BWA des Steuerberaters: Kosten ohne
--   Eingangsrechnung im ERP (Miete, Versicherungen, Kfz-Steuer, Grundsteuer, Bankgebühren …) fehlten.
--   - feste_kosten: Der Inhaber trägt diese Kosten einmal ein (Betrag, monatlich/vierteljährlich/jährlich,
--     Kostengruppe, ab/bis Monat). Die Erfolgsanalyse verteilt sie gleichmäßig je Monat, der
--     Stundensatz-Rechner nutzt sie für Kostengruppen ohne BWA-Wert. bwa_kontonummer = Konto der BWA,
--     aus dessen Vorschlag der Eintrag stammt (verhindert doppelte Vorschläge). Kein CHECK auf die
--     Enum-Spalten (rhythmus, kostengruppe), damit neue Werte keine Migration brauchen.
--   - bwa_upload.ergebnis_vor_steuern_kumuliert: „Ergebnis vor Steuern“ seit Jahresbeginn aus einer
--     BWA-Auswertung (Vorjahresvergleich), zum Vergleich in der Erfolgsanalyse. NULL = nicht sicher lesbar.
--     Bereits hochgeladene Auswertungen werden einmal nur lokal nachgelesen (BwaAltbestandNachlesen,
--     nie per KI): analyse_datum wird für sie auf NULL gesetzt.
--   - abteilung.darf_finanzen_sehen: Wer den Reiter „Finanzen & Controlling“ sieht (Admin und
--     Geschäftsführung immer). Startwert einmalig: alle Abteilungen, die schon Eingangsrechnungen sehen
--     durften (darf_rechnungen_sehen), damit Buchhaltung und Büro ihren Zugang behalten.
--   - abteilung.darf_lohn_sehen: Wer Löhne und Lohnabrechnungen sehen und ändern darf (Admin und
--     Geschäftsführung immer). Startwert für alle Abteilungen FALSE – der Inhaber schaltet es selbst ein.
--
-- IDEMPOTENT
--   ADD COLUMN / CREATE TABLE / INDEX IF NOT EXISTS. Der Startwert des Finanzen-Rechts wird nur gesetzt,
--   wenn die Spalte in diesem Lauf neu entsteht (DO-Block), ein zweiter Lauf ändert spätere Einstellungen
--   nicht. Das Nachlesen der Auswertungen trifft nur Auswertungen ohne gelesenes Ergebnis.

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_name = 'abteilung' AND column_name = 'darf_finanzen_sehen') THEN
        ALTER TABLE abteilung ADD COLUMN darf_finanzen_sehen BOOLEAN NOT NULL DEFAULT FALSE;
        UPDATE abteilung SET darf_finanzen_sehen = TRUE WHERE darf_rechnungen_sehen = TRUE;
    END IF;
END $$;

ALTER TABLE abteilung ADD COLUMN IF NOT EXISTS darf_lohn_sehen BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS feste_kosten (
    id               BIGSERIAL PRIMARY KEY,
    bezeichnung      VARCHAR(120)   NOT NULL,
    betrag           NUMERIC(12, 2) NOT NULL,
    rhythmus         VARCHAR(20)    NOT NULL,
    kostengruppe     VARCHAR(30)    NOT NULL,
    ab_monat         DATE           NOT NULL,
    bis_monat        DATE,
    bwa_kontonummer  VARCHAR(20),
    version          BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT chk_feste_kosten_betrag_positiv CHECK (betrag > 0)
);

CREATE INDEX IF NOT EXISTS idx_feste_kosten_zeitraum ON feste_kosten (ab_monat, bis_monat);

ALTER TABLE bwa_upload ADD COLUMN IF NOT EXISTS ergebnis_vor_steuern_kumuliert NUMERIC(14, 2);

UPDATE bwa_upload
SET analyse_datum = NULL
WHERE dokument_art = 'AUSWERTUNG'
  AND herkunft <> 'HAND'
  AND ergebnis_vor_steuern_kumuliert IS NULL;
