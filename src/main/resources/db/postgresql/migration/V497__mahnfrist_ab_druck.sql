-- Mahnung per Post: Die Zahlungsfrist läuft erst ab dem Druck.
--
-- WARUM
-- Der Mahnlauf hat Briefen an Kunden ohne E-Mail-Adresse schon beim Anlegen ein Fälligkeitsdatum gegeben. Lag der
-- Brief ungedruckt im Programm, stand er nach ein paar Tagen als überfällig in den Offenen Posten, obwohl der Kunde
-- ihn noch gar nicht hatte.
--
-- WAS (projekt_geschaeftsdokument)
--   frist_laut_brief    neu: das Fristende, das auf der gespeicherten PDF eines Briefs steht. Ungedruckte Briefe
--                       übernehmen es aus dem bisherigen Fälligkeitsdatum. So gilt beim Druck das Datum auf dem
--                       Papier, auch wenn die Einstellung inzwischen geändert wurde.
--   faelligkeitsdatum   wird danach bei ungedruckten Briefen geleert. „Gedruckt“ setzt es auf frist_laut_brief.
--                       Ging der Brief schon von Hand per E-Mail hinaus, bleibt es stehen.
--
-- Unverändert bleiben Rechnungen, gedruckte Briefe und Mahnungen, die per E-Mail hinausgingen. Ein zweiter Lauf
-- findet nichts mehr.

ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS frist_laut_brief DATE;

UPDATE projekt_geschaeftsdokument
SET frist_laut_brief = faelligkeitsdatum
WHERE mahnstufe IS NOT NULL
  AND per_post = TRUE
  AND gedruckt_am IS NULL
  AND faelligkeitsdatum IS NOT NULL
  AND frist_laut_brief IS NULL;

UPDATE projekt_geschaeftsdokument
SET faelligkeitsdatum = NULL
WHERE mahnstufe IS NOT NULL
  AND per_post = TRUE
  AND gedruckt_am IS NULL
  AND faelligkeitsdatum IS NOT NULL
  AND id IN (SELECT d.id FROM projekt_dokument d WHERE d.email_versand_datum IS NULL);
