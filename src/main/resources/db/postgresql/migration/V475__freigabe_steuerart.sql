-- Online-Annahme friert die Umsatzsteuer-Art mit ein (Bauleistung nach § 13b UStG, Issue #566).
--
-- WARUM
--   dokument_freigabe hielt beim Versand nur den Steuersatz fest. 0 % kann aber zwei Gründe haben:
--   Kleinunternehmer (§ 19 UStG) oder Bauleistung an einen Baubetrieb (§ 13b UStG). Wird das Angebot
--   nach dem Versand umgestellt, ließe sich nicht mehr sagen, was der Kunde angenommen hat.
--
-- WAS
--   dokument_freigabe.steuerart   Java-Enum Steuerart (REGEL, KLEINUNTERNEHMER, BAULEISTUNG_13B) zum
--                                 Versand-Zeitpunkt. Bewusst ohne CHECK, wie in V474.
--
-- ALTBESTAND
--   Bleibt NULL: Die Art wird dann wie bisher aus Satz und Dokument abgeleitet. Kein Nachtragen, weil
--   die Steuerart in den Hash der Freigabe eingeht; bestehende Hashes bleiben unverändert gültig.
--
-- ROBUSTHEIT
--   ADD COLUMN IF NOT EXISTS – ein zweiter Lauf ändert nichts.

ALTER TABLE dokument_freigabe
    ADD COLUMN IF NOT EXISTS steuerart VARCHAR(30);
