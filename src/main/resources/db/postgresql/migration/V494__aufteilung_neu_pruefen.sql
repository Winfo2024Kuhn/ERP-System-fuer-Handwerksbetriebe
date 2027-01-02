-- Hinweis "neu aufteilen" nach erneutem Auslesen (Issue #660, docs/WERKSTOFFZEUGNISSE.md).
--
-- WARUM
-- Wird eine nach Positionen aufgeteilte Rechnung neu ausgelesen, werden ihre Positionen geloescht und neu angelegt.
-- Eindeutig wiedererkannte behalten ihre Projekte und Teilmengen. Was sich nicht sicher wiedererkennen laesst, ordnet
-- das Programm nicht zu, sondern meldet es: in der Glocke, am Dokument und beim Projekt.
--
-- WAS
--   lieferant_geschaeftsdokument.aufteilung_pruefen_seit
--                                          seit wann jemand die Aufteilung nachsehen muss; NULL = nichts zu tun.
--                                          Steigt nur bei einem neuen Verlust, damit ein erledigter Eintrag in der
--                                          Glocke nicht bei jedem Auslesen wiederkommt. Leer wird die Spalte nur, wenn
--                                          jemand die Aufteilung von Hand speichert oder aufhebt.
--
-- BESTAND
-- Bleibt NULL. Was vor dieser Version schon verloren ging, laesst sich nicht mehr erkennen.

ALTER TABLE lieferant_geschaeftsdokument ADD COLUMN IF NOT EXISTS aufteilung_pruefen_seit TIMESTAMP(6);
CREATE INDEX IF NOT EXISTS idx_geschaeftsdokument_aufteilung_pruefen
    ON lieferant_geschaeftsdokument (aufteilung_pruefen_seit) WHERE aufteilung_pruefen_seit IS NOT NULL;
