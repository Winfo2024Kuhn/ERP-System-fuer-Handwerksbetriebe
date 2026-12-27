-- Mehrere Ansprechpartner je Kunde (1:n), Vorbild lieferant_ansprechpartner (V450).
--
-- WARUM
-- Bisher hatte ein Kunde genau ein Textfeld „Ansprechpartner“. Jetzt pflegt das Büro im Reiter
-- „Ansprechpartner“ der Kundenakte beliebig viele Personen (/api/kunden/{id}/ansprechpartner),
-- jede mit eigener Anrede, Nummer, E-Mail und eigenem Geburtstag.
--
-- WAS
--   kunde_ansprechpartner           die Personen; weg, sobald der Kunde gelöscht wird (ON DELETE CASCADE, DSGVO)
--   hauptansprechpartner            höchstens einer je Kunde (Teilindex uk_kunde_hauptansprechpartner);
--                                   sein Name und seine Anrede stehen auf Dokumenten und in Mails
--   kunde.ansprechspartner          bleibt als abgeleiteter Wert („Vorname Nachname“ des Hauptansprechpartners)
--                                   für Suche, Listen und Dokumente; jetzt 400 Zeichen, weil Vor- und Nachname
--                                   zusammen länger als 255 sein können
--   kunde.ansprechpartner_anrede    abgeleitet: Anrede des Hauptansprechpartners (NULL = keine eingetragen)
--   Beide Werte schreibt nur KundeAnsprechpartnerService.
--   abteilung.darf_monat_abschliessen   entfällt: Monate abschließen dürfen nur noch Admins.
--
-- DATENÜBERNAHME
-- Je Kunde mit ausgefülltem ansprechspartner entsteht ein Hauptansprechpartner: der ganze Text als
-- Nachname, dazu Anrede und Geburtstag des Kunden. Der Geburtstag wird am Kunden geleert (er gehörte dem
-- Ansprechpartner), die Anrede bleibt am Kunden stehen. Kunden ohne Ansprechpartner bleiben unverändert.
-- Gesperrte und anonymisierte Kunden haben seit ihrer Sperre keinen Ansprechpartner mehr; ein
-- Rest wird geleert statt übernommen.
--
-- ROBUSTHEIT
-- Übernommen wird nur, solange es die Tabelle noch nicht gibt. Läuft die Migration ein zweites Mal, legt sie
-- deshalb niemanden doppelt an – auch keinen, den das Büro inzwischen gelöscht oder umbenannt hat.

ALTER TABLE kunde ALTER COLUMN ansprechspartner TYPE VARCHAR(400);
ALTER TABLE kunde ADD COLUMN IF NOT EXISTS ansprechpartner_anrede VARCHAR(32);

DO $$
BEGIN
    IF to_regclass('kunde_ansprechpartner') IS NULL THEN
        CREATE TABLE kunde_ansprechpartner (
            id BIGSERIAL PRIMARY KEY,
            kunde_id BIGINT NOT NULL REFERENCES kunde (id) ON DELETE CASCADE,
            anrede VARCHAR(32),
            vorname VARCHAR(100),
            nachname VARCHAR(255) NOT NULL,
            aufgabe VARCHAR(100),
            telefon VARCHAR(50),
            mobiltelefon VARCHAR(50),
            email VARCHAR(255),
            notiz VARCHAR(1000),
            geburtstag DATE,
            hauptansprechpartner BOOLEAN NOT NULL DEFAULT FALSE
        );

        UPDATE kunde
        SET ansprechspartner = CASE WHEN gesperrt_am IS NULL AND anonymisiert_am IS NULL
                                    THEN NULLIF(btrim(ansprechspartner, E' \t\r\n'), '') END
        WHERE ansprechspartner IS NOT NULL;

        INSERT INTO kunde_ansprechpartner (kunde_id, anrede, nachname, geburtstag, hauptansprechpartner)
        SELECT id, anrede, ansprechspartner, geburtstag, TRUE
        FROM kunde
        WHERE ansprechspartner IS NOT NULL
        ORDER BY id;

        UPDATE kunde
        SET ansprechpartner_anrede = anrede,
            geburtstag = NULL
        WHERE ansprechspartner IS NOT NULL;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_kunde_ansprechpartner_kunde ON kunde_ansprechpartner (kunde_id);
CREATE INDEX IF NOT EXISTS idx_kunde_ansprechpartner_email ON kunde_ansprechpartner (lower(email));
CREATE UNIQUE INDEX IF NOT EXISTS uk_kunde_hauptansprechpartner
    ON kunde_ansprechpartner (kunde_id) WHERE hauptansprechpartner;

ALTER TABLE abteilung DROP COLUMN IF EXISTS darf_monat_abschliessen;
