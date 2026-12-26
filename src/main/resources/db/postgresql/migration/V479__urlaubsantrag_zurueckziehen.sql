-- Genehmigte Anträge zieht der Mitarbeiter nicht mehr selbst zurück: Er fragt an, ein Admin entscheidet.
-- Bis dahin bleibt der Antrag GENEHMIGT, deshalb eigene Spalten statt eines neuen Status.
-- rueckzug_beantragt_am: läuft gerade eine Anfrage (leer = nein).
-- rueckzug_ergebnis: wie die letzte Anfrage ausging (GENEHMIGT/ABGELEHNT), damit Glocke und Handy-App den
-- Rückzug von einem Storno durch das Büro und von der ersten Genehmigung unterscheiden.
ALTER TABLE urlaubsantrag ADD COLUMN IF NOT EXISTS rueckzug_beantragt_am TIMESTAMP;
ALTER TABLE urlaubsantrag ADD COLUMN IF NOT EXISTS rueckzug_ergebnis VARCHAR(20);
