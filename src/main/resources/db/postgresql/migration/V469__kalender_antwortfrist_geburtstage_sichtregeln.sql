-- Kalender: Antwortfrist für Website-Anfragen, Geburtstage, allgemeine Sichtregeln („Wer sieht was“).
--
-- WARUM
-- Zu jeder Website-Anfrage legt das Programm einen ganztägigen Termin „Rückmeldung: …“ am letzten Tag
-- der Antwortfrist an. Er wird automatisch erledigt, sobald jemand dem Kunden schreibt, die Anfrage
-- beendet oder zum Projekt wird. Geburtstage von Kunden und Lieferanten-Ansprechpartnern erscheinen im
-- Kalender (Mitarbeiter haben das Feld schon). Welche Abteilung welche Art von Einträgen sieht, legt der
-- Admin unter Einstellungen → Kalender fest.
--
-- WAS
--   kunde.geburtstag                       optional, ohne Jahr nie angezeigt (kein Alter im Kalender)
--   lieferant_ansprechpartner.geburtstag   optional
--   kalender_eintrag.art                   TERMIN (von Hand) | ANFRAGE_FRIST (automatisch); VARCHAR ohne
--                                          CHECK, neue Arten brauchen keine Migration
--   kalender_eintrag.erledigt_am           Zeitpunkt „erledigt“ (automatisch oder von Hand), sonst NULL
--   sichtregel / sichtregel_abteilung      allgemeine Sichtregeln je Bereich (Enum SichtBereich):
--                                          nur_abteilungen = FALSE → alle sehen es, sonst nur die
--                                          eingetragenen Abteilungen (plus Admin, Geschäftsführung und der
--                                          Betroffene selbst). Bewusst allgemein geschnitten, damit weitere
--                                          Bereiche (Issue #497) nur Enum-Werte brauchen.
--   system_setting kalender.anfrage-frist.*   Schalter und Frist in Werktagen (3 bis 4)
--
-- STARTWERTE
-- Alle fünf Kalender-Bereiche mit „Alle“, außer KALENDER_KRANKHEIT: nur Abteilungen mit
-- darf_zeiterfassung_sehen – so wie der PC-Kalender den Grund „Krankheit“ bisher gezeigt hat.
-- Der Bestätigungsmail-Text wird nur ersetzt, wenn er noch den unveränderten Grundtext „1–2 Werktage“
-- enthält; selbst geänderte Texte bleiben, wie sie sind.
--
-- ROBUSTHEIT
-- IF NOT EXISTS, ON CONFLICT DO NOTHING; die Krankheits-Abteilungen werden nur beim ersten Anlegen der
-- Regel eingetragen, damit ein zweiter Lauf keine Auswahl des Admins überschreibt.

ALTER TABLE kunde ADD COLUMN IF NOT EXISTS geburtstag DATE;
ALTER TABLE lieferant_ansprechpartner ADD COLUMN IF NOT EXISTS geburtstag DATE;

ALTER TABLE kalender_eintrag ADD COLUMN IF NOT EXISTS art VARCHAR(30) NOT NULL DEFAULT 'TERMIN';
ALTER TABLE kalender_eintrag ADD COLUMN IF NOT EXISTS erledigt_am TIMESTAMP(6);

-- Offene Fristen einer Anfrage schnell finden (automatisch erledigen).
CREATE INDEX IF NOT EXISTS idx_kalender_eintrag_offene_frist
    ON kalender_eintrag (anfrage_id)
    WHERE art = 'ANFRAGE_FRIST' AND erledigt_am IS NULL;

CREATE TABLE IF NOT EXISTS sichtregel (
    bereich         VARCHAR(60) PRIMARY KEY,
    nur_abteilungen BOOLEAN     NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS sichtregel_abteilung (
    bereich      VARCHAR(60) NOT NULL REFERENCES sichtregel (bereich) ON DELETE CASCADE,
    abteilung_id BIGINT      NOT NULL REFERENCES abteilung (id) ON DELETE CASCADE,
    PRIMARY KEY (bereich, abteilung_id)
);

INSERT INTO sichtregel (bereich, nur_abteilungen)
VALUES ('KALENDER_URLAUB', FALSE),
       ('KALENDER_FORTBILDUNG_ZEITAUSGLEICH', FALSE),
       ('KALENDER_GEBURTSTAG_MITARBEITER', FALSE),
       ('KALENDER_GEBURTSTAG_KONTAKTE', FALSE)
ON CONFLICT (bereich) DO NOTHING;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM sichtregel WHERE bereich = 'KALENDER_KRANKHEIT') THEN
        INSERT INTO sichtregel (bereich, nur_abteilungen) VALUES ('KALENDER_KRANKHEIT', TRUE);
        INSERT INTO sichtregel_abteilung (bereich, abteilung_id)
        SELECT 'KALENDER_KRANKHEIT', id FROM abteilung WHERE darf_zeiterfassung_sehen = TRUE;
    END IF;
END $$;

INSERT INTO system_setting (setting_key, setting_value, beschreibung)
VALUES ('kalender.anfrage-frist.aktiv', 'true',
        'Zu jeder Website-Anfrage einen Termin „Rückmeldung“ im Kalender anlegen'),
       ('kalender.anfrage-frist.von-werktage', '3',
        'Antwortfrist für Website-Anfragen: frühestens nach so vielen Werktagen'),
       ('kalender.anfrage-frist.bis-werktage', '4',
        'Antwortfrist für Website-Anfragen: spätestens nach so vielen Werktagen (Datum des Termins)')
ON CONFLICT (setting_key) DO NOTHING;

UPDATE email_text_template
SET html_body = REPLACE(html_body, '1–2 Werktage', '{{ANTWORTFRIST}}')
WHERE dokument_typ = 'WEBSITE_ANFRAGE_BESTAETIGUNG'
  AND html_body LIKE '%1–2 Werktage%';
