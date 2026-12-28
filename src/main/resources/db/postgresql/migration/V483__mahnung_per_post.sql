-- Mahnung ohne E-Mail-Adresse: zum Drucken und per Post.
--
-- WARUM
-- Der tägliche Mahnlauf hat Rechnungen von Kunden ohne E-Mail-Adresse bisher übersprungen. Jetzt legt er die
-- fällige Mahnstufe trotzdem unter der Rechnung ab; das Büro druckt sie in den Offenen Posten und verschickt
-- sie per Post.
--
-- WAS (projekt_geschaeftsdokument)
--   per_post       TRUE = Mahnung ohne E-Mail, wird gedruckt und per Post verschickt. Bestand: FALSE.
--   gedruckt_am    Tag des ersten Drucks; NULL = noch nicht gedruckt. Solange er fehlt, folgt keine höhere
--                  Mahnstufe; ab diesem Tag zählt der Abstand zur nächsten Stufe.
--
-- Kein Nachtrag für alte Rechnungen: Der nächste Mahnlauf legt fällige Mahnungen selbst an.

ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS per_post BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE projekt_geschaeftsdokument ADD COLUMN IF NOT EXISTS gedruckt_am DATE;
