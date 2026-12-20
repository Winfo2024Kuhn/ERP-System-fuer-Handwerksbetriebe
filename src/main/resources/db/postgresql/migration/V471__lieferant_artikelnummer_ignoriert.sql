-- Artikelnummern eines Lieferanten, die der Betrieb bewusst nicht zuordnen will.
--
-- WARUM
-- Lieferanten ändern ihre Artikelnummern. Positionen aus Rechnungen, Angeboten und
-- Auftragsbestätigungen, deren Nummer bei diesem Lieferanten keinem Artikel zugeordnet ist, landen
-- in der Liste „Neue Artikelnummern“ beim Lieferanten (GET /api/lieferanten/{id}/offene-artikelnummern).
-- Dort ordnet der Betrieb sie einmal einem Artikel zu – danach laufen die Preise automatisch – oder
-- blendet sie aus („ignorieren“), z. B. Fracht oder einmalige Sonderteile. Ausgeblendete Nummern
-- merkt sich diese Tabelle, damit sie nicht bei jeder neuen Rechnung wieder auftauchen.
--
-- WAS
--   lieferant_artikelnummer_ignoriert
--     lieferant_id            Lieferant (Löschen des Lieferanten nimmt die Einträge mit)
--     externe_artikelnummer   die Nummer getrimmt und in Großbuchstaben – derselbe Schlüssel wie beim
--                             Preisabgleich (PreisUebernahmeService), damit „ab-12“ und „AB-12 “ gleich sind
--     ignoriert_am            Zeitpunkt des Ausblendens
--   Je Lieferant und Nummer höchstens ein Eintrag (Ignorieren ist idempotent).
--
-- ROBUSTHEIT
-- Nur IF NOT EXISTS; ein zweiter Lauf ändert nichts.

CREATE TABLE IF NOT EXISTS lieferant_artikelnummer_ignoriert (
    id                    BIGSERIAL PRIMARY KEY,
    lieferant_id          BIGINT      NOT NULL REFERENCES lieferanten (id) ON DELETE CASCADE,
    externe_artikelnummer VARCHAR(64) NOT NULL,
    ignoriert_am          TIMESTAMP   NOT NULL,
    CONSTRAINT uk_lieferant_artikelnummer_ignoriert UNIQUE (lieferant_id, externe_artikelnummer)
);
