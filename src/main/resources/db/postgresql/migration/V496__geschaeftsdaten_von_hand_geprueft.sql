-- Von Hand gepruefte Angaben an Lieferantenrechnungen schuetzen (Issue #652, docs/LIEFERANTEN_DOKUMENTEN.md).
--
-- WARUM
-- Wer beim Hochladen oder Bearbeiten 119 Euro auf 191 Euro korrigiert hat, darf beim naechsten Auslesen nicht wieder
-- 119 Euro bekommen. Bisher liess sich am Datensatz nicht erkennen, ob ein Mensch die Angaben gespeichert hat.
--
-- WAS
--   lieferant_geschaeftsdokument.von_hand_geprueft_am
--                                          wann ein Mensch die Angaben zuletzt geprueft und gespeichert hat; NULL = nur
--                                          automatisch gelesen. Solange gesetzt, liest das Programm (KI, ZUGFeRD, XML)
--                                          nur noch Positionen nach, Nummer, Datum, Betraege, Zahlungsangaben und Art
--                                          bleiben stehen
--
-- BESTAND
-- Bleibt NULL. Wer eine alte Rechnung von Hand geprueft hat, steht nirgends; sie ist geschuetzt, sobald sie jemand
-- wieder speichert.

ALTER TABLE lieferant_geschaeftsdokument ADD COLUMN IF NOT EXISTS von_hand_geprueft_am TIMESTAMP(6);
