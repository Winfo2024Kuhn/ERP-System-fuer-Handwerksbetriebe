-- Dokumente scannen in der Handy-App (Issue #627, docs/DOKUMENTE_SCANNEN.md).
--
-- WARUM
-- Wer eine Dokumentart nicht scannen darf (Einstellungen -> Abteilungen & Rechte), dessen Scan nimmt das Programm nicht
-- an. Der Beleg wird dafuer VERWORFEN. Er darf nicht mit einem vom Buero verworfenen Beleg verwechselt werden: Der
-- Mitarbeiter sieht ihn mit einer Meldung und kann eine falsch erkannte Art berichtigen.
--
-- WAS
--   scan_ablehnung       NULL = normaler Beleg, OFFEN = nicht angenommen, GESEHEN = Meldung weggetippt
--   ki_gestartet_am      Beginn eines spaeteren Lesevorgangs (Positionen nachlesen); NULL = seit dem Hochladen
--   positionen_gewaehlt  die Auswahl Firma/Privat ist gespeichert, auch wenn nichts fuer die Firma dabei ist
--
-- Die Spalten gehoeren bewusst nicht zum Beleg-Protokoll (beleg_audit): Buchhalterisch zaehlt der Status, und den
-- haelt das Protokoll samt Grund fest.

ALTER TABLE beleg ADD COLUMN IF NOT EXISTS scan_ablehnung VARCHAR(20);
ALTER TABLE beleg ADD COLUMN IF NOT EXISTS ki_gestartet_am TIMESTAMP(6);
ALTER TABLE beleg ADD COLUMN IF NOT EXISTS positionen_gewaehlt BOOLEAN NOT NULL DEFAULT FALSE;

-- Bestand: Wo schon etwas angehakt oder der Beleg geprueft ist, steht keine Auswahl mehr aus.
UPDATE beleg b
SET positionen_gewaehlt = TRUE
WHERE b.aufteilungs_modus = 'TEILWEISE'
  AND b.positionen_gewaehlt = FALSE
  AND (b.status <> 'NEU'
       OR EXISTS (SELECT 1 FROM beleg_position p WHERE p.beleg_id = b.id AND p.ist_fuer_firma = TRUE));
