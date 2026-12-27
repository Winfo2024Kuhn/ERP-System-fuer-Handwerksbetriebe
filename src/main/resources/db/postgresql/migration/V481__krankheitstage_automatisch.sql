-- Lange Krankheit: Krankheitstage traegt das Programm selbst ein, Urlaub in der Krankheit kommt mit Attest zurueck.
--
-- abwesenheit.automatisch               vom Programm eingetragen; nur solche Tage loescht es auch wieder selbst
-- abwesenheit.ersetzte_urlaubsstunden   der Krankheitstag war vorher ein Urlaubstag mit so vielen Stunden (leer = nein)
-- abwesenheit.ersetzter_urlaubsantrag_id  zu welchem Antrag dieser Urlaubstag gehoerte (leer = vom Buero direkt gebucht)
-- abwesenheit.ersetzte_urlaubsnotiz     Notiz dieses Urlaubstags
-- abwesenheit.ersetzt_wegen_langer_krankheit  ersetzt wegen einer langen Krankheit, nur sie gibt den Urlaub zurueck
-- abwesenheit.ersetzt_durch_antrag_id   ersetzt durch diesen Krankheitsantrag, sein Storno gibt den Urlaub zurueck
-- abwesenheit.krankheitsstunden_vorher, krankheitsnotiz_vorher  am selben Tag stand schon Krankheit: deren alter Stand
-- langzeitkrankmeldung.krankheitstage_ab   frueheste Buchung durch das Programm (leer = ab beginn)
-- langzeitkrankmeldung.krankheitstage_bis  bis zu diesem Tag ist geprueft und eingetragen
-- langzeitkrankmeldung.bem_angeboten_am    Gespraech zur Rueckkehr angeboten (§ 167 Abs. 2 SGB IX)
-- langzeitkrankmeldung.attest_bestaetigt_am  ein Admin hat das Attest bestaetigt, Urlaub wird zurueckgegeben (§ 9 BUrlG)
ALTER TABLE abwesenheit ADD COLUMN IF NOT EXISTS automatisch BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE abwesenheit ADD COLUMN IF NOT EXISTS ersetzte_urlaubsstunden NUMERIC(10, 2);
ALTER TABLE abwesenheit ADD COLUMN IF NOT EXISTS ersetzter_urlaubsantrag_id BIGINT;
ALTER TABLE abwesenheit DROP CONSTRAINT IF EXISTS fk_abwesenheit_ersetzter_urlaubsantrag;
ALTER TABLE abwesenheit ADD CONSTRAINT fk_abwesenheit_ersetzter_urlaubsantrag
    FOREIGN KEY (ersetzter_urlaubsantrag_id) REFERENCES urlaubsantrag (id) ON DELETE SET NULL;
ALTER TABLE abwesenheit ADD COLUMN IF NOT EXISTS ersetzte_urlaubsnotiz VARCHAR(500);
ALTER TABLE abwesenheit ADD COLUMN IF NOT EXISTS ersetzt_wegen_langer_krankheit BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE abwesenheit ADD COLUMN IF NOT EXISTS ersetzt_durch_antrag_id BIGINT;
ALTER TABLE abwesenheit ADD COLUMN IF NOT EXISTS krankheitsstunden_vorher NUMERIC(10, 2);
ALTER TABLE abwesenheit ADD COLUMN IF NOT EXISTS krankheitsnotiz_vorher VARCHAR(500);
ALTER TABLE abwesenheit DROP CONSTRAINT IF EXISTS fk_abwesenheit_ersetzt_durch_antrag;
ALTER TABLE abwesenheit ADD CONSTRAINT fk_abwesenheit_ersetzt_durch_antrag
    FOREIGN KEY (ersetzt_durch_antrag_id) REFERENCES urlaubsantrag (id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS idx_abwesenheit_ersetzt_durch_antrag ON abwesenheit (ersetzt_durch_antrag_id);
CREATE INDEX IF NOT EXISTS idx_abwesenheit_ersetzter_urlaubsantrag ON abwesenheit (ersetzter_urlaubsantrag_id);

ALTER TABLE langzeitkrankmeldung ADD COLUMN IF NOT EXISTS krankheitstage_ab DATE;
ALTER TABLE langzeitkrankmeldung ADD COLUMN IF NOT EXISTS krankheitstage_bis DATE;
ALTER TABLE langzeitkrankmeldung ADD COLUMN IF NOT EXISTS bem_angeboten_am DATE;
ALTER TABLE langzeitkrankmeldung ADD COLUMN IF NOT EXISTS attest_bestaetigt_am DATE;

-- Altbestand: erst ab heute eintragen, damit sich vergangene Stundenkonten nicht still aendern. Auch bei beendeten
-- Meldungen, denn sie lassen sich bearbeiten und wieder oeffnen. Ein zweiter Lauf trifft Meldungen, die das Programm
-- schon bearbeitet hat (krankheitstage_bis gesetzt), nicht mehr.
UPDATE langzeitkrankmeldung SET krankheitstage_ab = CURRENT_DATE
WHERE krankheitstage_ab IS NULL AND krankheitstage_bis IS NULL AND status <> 'ABGEBROCHEN';
