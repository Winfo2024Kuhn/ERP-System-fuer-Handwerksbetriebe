-- Kundenart, USt-IdNr. und Leitweg-ID am Kunden (E-Rechnung an Firmen und Behörden).
--
-- WARUM
-- Öffentliche Auftraggeber (Stadt, Gemeinde, Landkreis, Schule …) nehmen E-Rechnungen nur mit ihrer
-- Leitweg-ID als Käuferreferenz (BT-10) an, sonst lehnt das Rechnungsportal sie ab. Firmen bekommen ihre
-- USt-IdNr. als BT-48 in die E-Rechnung. Dafür braucht jeder Kunde eine Art.
--
-- WAS
--   kunde.kundenart    PRIVAT | FIRMA | OEFFENTLICH (Enum KundenArt), VARCHAR ohne CHECK, Standard PRIVAT
--   kunde.ust_id_nr    optional, nur bei FIRMA und OEFFENTLICH
--   kunde.leitweg_id   optional, nur bei OEFFENTLICH
--   Prüfregeln (Format, Prüfziffer): util/kunde/KundenSteuerAngaben.
--
-- ZUORDNUNG DES BESTANDS (nur Zeilen ohne Art, allgemein nach dem Namen, Reihenfolge wichtig)
--   1. FIRMA, wenn der Name eine Rechtsform (GmbH, AG, KG, OHG, GbR, UG, mbH, SE, e. K., e. V., & Co.)
--      oder ein typisches Firmenwort (Firma, Hausverwaltung, Immobilien, Werke, Handel, Schlosserei …)
--      enthält. Zuerst geprüft, damit z. B. „Stadtbau … GmbH“ eine Firma wird und keine Behörde.
--   2. OEFFENTLICH, wenn ein ganzes Wort aus einer festen Liste vorkommt: Stadt, Stadtverwaltung,
--      Gemeinde(verwaltung), Verwaltungsgemeinschaft, Landkreis, Landratsamt, Bauamt, Zweckverband,
--      Freistaat, Kindergarten, Pfarramt, Kirchenstiftung, Gymnasium, Schule und die Schularten
--      Grund-, Mittel-, Real-, Haupt-, Volks-, Gesamt-, Berufs- und Förderschule. „Maria-Stern-Schule“
--      zählt über das Wort „Schule“; „Fahrschule“, „Schulze“ oder „Stadtler“ bleiben PRIVAT.
--   3. sonst PRIVAT. Wohnungseigentümergemeinschaften (WEG) bleiben bewusst PRIVAT, sie laufen über die
--      Hausverwaltung. Nicht erkannt werden u. a. „Markt …“, „Staatliches …“ oder „Bundesamt …“ (zu
--      viele Fehltreffer bei Firmen- und Personennamen). Die Anrede wird nicht verändert. Falsch
--      zugeordnete Kunden stellt das Büro im Kundeneditor um.
--   Geprüft auf PostgreSQL: DatenbankKompatibilitaetKundenartMigrationTest.
--
-- ROBUSTHEIT
-- Spalten erst ohne NOT NULL anlegen, Bestand nur WHERE kundenart IS NULL zuordnen, danach Standard und
-- NOT NULL setzen. Ein zweiter Lauf ändert nichts.

ALTER TABLE kunde ADD COLUMN IF NOT EXISTS kundenart VARCHAR(20);
ALTER TABLE kunde ADD COLUMN IF NOT EXISTS ust_id_nr VARCHAR(20);
ALTER TABLE kunde ADD COLUMN IF NOT EXISTS leitweg_id VARCHAR(46);

UPDATE kunde
SET kundenart = CASE
        WHEN COALESCE(name, '') ~* '(\m(gmbh|ag|kg|ohg|gbr|ug|mbh|se|e\.\s?k|e\.\s?v)\M|&\s?co\M|mbh|firma|firmengruppe|hausverwaltung|immobilien|ingenieurgesellschaft|partnerschaftsgesellschaft|werke\M|handel\M|karosseriebau|fahrzeugbau|schlosserei)'
            THEN 'FIRMA'
        WHEN COALESCE(name, '') ~* '\m(stadtverwaltung|gemeindeverwaltung|verwaltungsgemeinschaft|verwaltungsgemeinde|landratsamt|landkreis|gemeinde|stadt|bauamt|zweckverband|freistaat|kindergarten|pfarramt|kirchenstiftung|grundschule|mittelschule|realschule|hauptschule|volksschule|gesamtschule|berufsschule|foerderschule|förderschule|gymnasium|schule)\M'
            THEN 'OEFFENTLICH'
        ELSE 'PRIVAT'
    END
WHERE kundenart IS NULL;

ALTER TABLE kunde ALTER COLUMN kundenart SET DEFAULT 'PRIVAT';
ALTER TABLE kunde ALTER COLUMN kundenart SET NOT NULL;
