-- Reihenfolge der E-Mail-Adressen eines Lieferanten festhalten: die erste Adresse ist die Haupt-E-Mail.
--
-- WARUM
-- Beim Lieferanten zeigt die Oberfläche künftig nur noch ein Feld „Haupt-E-Mail“; das ist der erste
-- Eintrag der Liste Lieferanten.kundenEmails (Tabelle lieferanten_emails). Die Tabelle hatte bisher
-- keine Reihenfolge-Spalte – PostgreSQL liefert Zeilen ohne ORDER BY in beliebiger Folge, nach einem
-- VACUUM oder Update kann also plötzlich eine andere Adresse „die erste“ sein. Die Entity bekommt
-- @OrderColumn(name = "position"), Hibernate schreibt die Position (0, 1, 2 …) bei jedem Speichern
-- und liest die Liste danach sortiert.
--
-- WAS
--   lieferanten_emails.position   Stelle der Adresse in der Liste je Lieferant, ab 0.
--                                 Bestehende Zeilen werden je lieferanten_id in der heutigen
--                                 Lesereihenfolge (physische Lage, ctid) durchnummeriert – so bleibt
--                                 die Adresse vorn, die das Programm bisher als erste gezeigt hat.
--                                 Doppelte Adressen je Lieferant (falls es sie gibt) bekommen einfach
--                                 verschiedene Positionen; es gibt keinen eindeutigen Schlüssel, der
--                                 daran scheitern könnte. Danach NOT NULL.
--
-- ROBUSTHEIT
-- ADD COLUMN IF NOT EXISTS; nummeriert werden nur Zeilen ohne Position, hinter der höchsten schon
-- vergebenen Position desselben Lieferanten; SET NOT NULL ist wiederholbar. Ein zweiter Lauf ändert
-- nichts.

ALTER TABLE lieferanten_emails ADD COLUMN IF NOT EXISTS position INTEGER;

UPDATE lieferanten_emails ziel
SET position = nummer.neue_position
FROM (
    SELECT offen.ctid AS zeile,
           COALESCE((SELECT MAX(vergeben.position) + 1
                     FROM lieferanten_emails vergeben
                     WHERE vergeben.lieferanten_id = offen.lieferanten_id), 0)
               + ROW_NUMBER() OVER (PARTITION BY offen.lieferanten_id ORDER BY offen.ctid) - 1 AS neue_position
    FROM lieferanten_emails offen
    WHERE offen.position IS NULL
) nummer
WHERE ziel.ctid = nummer.zeile;

ALTER TABLE lieferanten_emails ALTER COLUMN position SET NOT NULL;
