-- Spam-Einordnung 2/4 (Issue #386): Spam, Newsletter und Papierkorb blenden nach 30 Tagen aus.
--
-- WARUM
-- Seit V465 wird keine Mail mehr gelöscht. Damit die Ordner Spam, Newsletter und Papierkorb nicht
-- endlos wachsen, zeigen sie nur noch Mails der letzten 30 Tage: Spam und Newsletter nach
-- eingeordnet_am (wann die Mail dort hinkam), der Papierkorb nach deleted_at (wann sie gelöscht
-- wurde). Ältere Mails bleiben gespeichert und die Suche findet sie weiter. Die Frist steckt in der
-- Abfrage selbst (FristOrdnerAbfragen) und gilt gleich für Liste, Zähler und „alle gelesen“.
--
-- WAS
--   idx_email_kategorie_eingeordnet  (einordnung_kategorie, eingeordnet_am) für nicht gelöschte Mails –
--                                    Ordner Spam und Newsletter, auch der Server-Spam-Abgleich
--   idx_email_papierkorb_seit        (deleted_at) nur für gelöschte Mails – Ordner Papierkorb
-- Die beiden Teil-Indizes aus V465 (idx_email_einordnung_spam_offen, idx_email_einordnung_newsletter_offen)
-- deckt der neue Index ab; der Newsletter-Index diente nur der Glocke, die bei Spam und Newsletter
-- nicht mehr klingelt. Beide fallen weg.
--
-- ROBUSTHEIT
-- CREATE ... IF NOT EXISTS und DROP ... IF EXISTS: ein zweiter Lauf ändert nichts. Daten werden nicht
-- angefasst.

CREATE INDEX IF NOT EXISTS idx_email_kategorie_eingeordnet ON email (einordnung_kategorie, eingeordnet_am)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_email_papierkorb_seit ON email (deleted_at)
    WHERE deleted_at IS NOT NULL;

DROP INDEX IF EXISTS idx_email_einordnung_spam_offen;
DROP INDEX IF EXISTS idx_email_einordnung_newsletter_offen;
