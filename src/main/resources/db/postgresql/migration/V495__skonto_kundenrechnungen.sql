-- Skonto auf Kundenrechnungen und die Zahlung dazu (Issue #472, docs/skonto-kundenrechnungen-api.md).
--
-- WARUM
-- Ein Kunde, der frueh zahlt, zieht z. B. 2 % ab. Bisher liess sich das weder drucken noch festhalten: Der Haken
-- "bezahlt" kannte weder Datum noch Betrag, und der Abzug fehlte in den Auswertungen.
--
-- WAS
--   firmeninformation
--     skonto_modus                AUS, FUER_ALLE (am Kunden nichts aenderbar) oder JE_KUNDE
--     skonto_prozent, skonto_tage Vorgabe; beide NULL = keine
--   kunde
--     skonto_regel                STANDARD (Vorgabe), EIGENES oder KEIN; zaehlt nur bei JE_KUNDE
--     skonto_prozent, skonto_tage nur bei EIGENES
--   ausgangs_geschaeftsdokument, ausgangs_dokument_stand, projekt_geschaeftsdokument
--     skonto_prozent, skonto_tage Skonto dieses Dokuments; beide NULL = keines
--   dokument_freigabe             dieselben Spalten: das Skonto, das der Kunde online gesehen und angenommen hat
--     skonto_festgelegt           beim Versand eingefroren, auch wenn keines drinsteht; FALSE = Freigabe von vorher
--   ausgangs_geschaeftsdokument
--     skonto_festgelegt           es ist entschieden, auch wenn keines drinsteht; Folgedokumente uebernehmen es dann
--     skonto_abweichung_bestaetigt, skonto_bestaetigt_prozent, skonto_bestaetigt_tage
--                                 jemand hat bestaetigt, dass das Dokument schlechter ist als dem Kunden zugesagt,
--                                 und zwar bis zu diesen Werten (beide NULL = ganz ohne Skonto)
--   projekt_geschaeftsdokument (offene Posten)
--     bezahlt_am, gezahlt_brutto  Tag und Betrag des Geldeingangs
--     kassenbeleg_id              Kassenbeleg, aus dem die Zahlung stammt, damit Korrektur und Storno des Belegs nur
--                                 die eigene Zahlung treffen. Ohne Fremdschluessel, haelt also keinen Beleg fest
--     abzug_brutto, _netto, _steuer, _art   was der Kunde weniger gezahlt hat; Art SKONTO oder NACHLASS
--   kundenzahlung_protokoll       Zahlung, Aenderung und Ruecknahme auf Rechnungen ohne eigenes Ausgangsdokument
--                                 (hochgeladen oder von Hand erfasst). Eigene Rechnungen stehen in der Hash-Kette
--                                 ausgangs_geschaeftsdokument_audit. Ohne Fremdschluessel: Das Protokoll ueberlebt
--                                 das Loeschen der Rechnung
--
-- BESTAND
-- Skonto ist aus, bis ein Admin es einschaltet. Alte Dokumente bekommen keines und gelten als nicht
-- festgelegt: Was aus ihnen entsteht, richtet sich nach Einstellung und Kunde. Bei schon bezahlten bleiben Datum und
-- Betrag NULL ("Datum unbekannt"): Wann das Geld kam, steht nirgends und wird nicht geraten.

ALTER TABLE firmeninformation ADD COLUMN IF NOT EXISTS skonto_modus VARCHAR(20) NOT NULL DEFAULT 'AUS';
ALTER TABLE firmeninformation ADD COLUMN IF NOT EXISTS skonto_prozent NUMERIC(5, 2);
ALTER TABLE firmeninformation ADD COLUMN IF NOT EXISTS skonto_tage INTEGER;

ALTER TABLE kunde ADD COLUMN IF NOT EXISTS skonto_regel VARCHAR(20) NOT NULL DEFAULT 'STANDARD';
ALTER TABLE kunde ADD COLUMN IF NOT EXISTS skonto_prozent NUMERIC(5, 2);
ALTER TABLE kunde ADD COLUMN IF NOT EXISTS skonto_tage INTEGER;

ALTER TABLE ausgangs_geschaeftsdokument ADD COLUMN IF NOT EXISTS skonto_prozent NUMERIC(5, 2);
ALTER TABLE ausgangs_geschaeftsdokument ADD COLUMN IF NOT EXISTS skonto_tage INTEGER;

ALTER TABLE ausgangs_geschaeftsdokument ADD COLUMN IF NOT EXISTS skonto_festgelegt BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE ausgangs_geschaeftsdokument
    ADD COLUMN IF NOT EXISTS skonto_abweichung_bestaetigt BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE ausgangs_geschaeftsdokument ADD COLUMN IF NOT EXISTS skonto_bestaetigt_prozent NUMERIC(5, 2);
ALTER TABLE ausgangs_geschaeftsdokument ADD COLUMN IF NOT EXISTS skonto_bestaetigt_tage INTEGER;

ALTER TABLE dokument_freigabe ADD COLUMN IF NOT EXISTS skonto_festgelegt BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE dokument_freigabe ADD COLUMN IF NOT EXISTS skonto_prozent NUMERIC(5, 2);
ALTER TABLE dokument_freigabe ADD COLUMN IF NOT EXISTS skonto_tage INTEGER;

ALTER TABLE ausgangs_dokument_stand ADD COLUMN IF NOT EXISTS skonto_prozent NUMERIC(5, 2);
ALTER TABLE ausgangs_dokument_stand ADD COLUMN IF NOT EXISTS skonto_tage INTEGER;

ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS skonto_prozent NUMERIC(5, 2);
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS skonto_tage INTEGER;
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS bezahlt_am DATE;
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS gezahlt_brutto NUMERIC(15, 2);
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS kassenbeleg_id BIGINT;
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS abzug_brutto NUMERIC(15, 2);
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS abzug_netto NUMERIC(15, 2);
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS abzug_steuer NUMERIC(15, 2);
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS abzug_art VARCHAR(20);

-- Nur Rechnungen mit Abzug: die Erfolgsanalyse fragt sie nach Monat ab
CREATE INDEX IF NOT EXISTS idx_projekt_geschaeftsdokument_abzug
    ON projekt_geschaeftsdokument (bezahlt_am) WHERE abzug_netto IS NOT NULL;

CREATE TABLE IF NOT EXISTS kundenzahlung_protokoll (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    rechnung_id BIGINT NOT NULL,
    rechnungsnummer VARCHAR(255) NOT NULL,
    aktion VARCHAR(20) NOT NULL,
    grund TEXT NOT NULL,
    bearbeiter_id BIGINT,
    ip_adresse VARCHAR(45),
    zeitpunkt TIMESTAMP(6) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_kundenzahlung_protokoll_rechnung ON kundenzahlung_protokoll (rechnung_id);
