-- Leistungen: Einheit als freier Text statt fester Auswahl.
--
-- WARUM
--   Bisher konnte eine Leistung nur m / m² / kg / Stk haben (Java-Enum Verrechnungseinheit, in
--   leistung.einheit als LAUFENDE_METER, QUADRATMETER, KILOGRAMM, STUECK gespeichert). Im Betrieb
--   braucht es aber auch "km" (Anfahrt), "Std" (Montage), "psch" (Kleinmaterial), "Sack" (Zement).
--   Ab jetzt steht in leistung.einheit die Einheit so, wie sie in die Dokumentposition übernommen
--   wird. Artikel und Leistungs-Ordner (produktkategorie.verrechnungseinheit) behalten das Enum;
--   Auswertungen wie "Stunden je Meter" rechnen weiter mit der Einheit des Ordners.
--
-- ABLAUF
--   1. Alte Enum-Namen auf die Kurzform umschreiben (Verrechnungseinheit.kurzform() in Java).
--   2. Spalte auf VARCHAR(20) begrenzen (LeistungEinheit.MAX_LAENGE). Vorher gab es nur die vier
--      Enum-Namen (höchstens 14 Zeichen); längere Werte kann es nicht geben, werden zur Sicherheit
--      aber gekürzt, damit die Migration nie scheitert. NOT NULL bleibt.
--
-- IDEMPOTENT
--   Die Updates treffen beim zweiten Lauf nichts mehr, die Typänderung auf denselben Typ ist ohne
--   Wirkung. Später per SQL eingespielte Enum-Namen wandelt LeistungMapper beim Lesen um.

UPDATE leistung SET einheit = 'm'   WHERE einheit = 'LAUFENDE_METER';
UPDATE leistung SET einheit = 'm²'  WHERE einheit = 'QUADRATMETER';
UPDATE leistung SET einheit = 'kg'  WHERE einheit = 'KILOGRAMM';
UPDATE leistung SET einheit = 'Stk' WHERE einheit = 'STUECK';
UPDATE leistung SET einheit = LEFT(einheit, 20) WHERE char_length(einheit) > 20;

ALTER TABLE leistung ALTER COLUMN einheit TYPE VARCHAR(20);
ALTER TABLE leistung ALTER COLUMN einheit SET NOT NULL;
