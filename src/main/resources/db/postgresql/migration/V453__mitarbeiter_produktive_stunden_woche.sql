-- Produktive Stunden pro Woche des Geschäftsführers (docs/stundensatz-rechner-api.md, Fachregel 11).
--
-- Der Geschäftsführer hat meist kein Zeitkonto. Im Mitarbeiter-Editor gibt er an, wie viele
-- Stunden pro Woche er selbst produktiv arbeitet (Baustelle, Werkstatt). Der Stundensatz-Rechner
-- rechnet dann Mo–Fr mit Wochenstunden / 5 statt mit 8 h je Werktag. 0–80, leer = nicht angegeben;
-- bei Personen ohne Geschäftsführer-Kennzeichen bleibt die Spalte leer.
--
-- Idempotent: ADD COLUMN IF NOT EXISTS, nullable, kein Vorbelegen.
ALTER TABLE mitarbeiter ADD COLUMN IF NOT EXISTS produktive_stunden_woche NUMERIC(5,2);
