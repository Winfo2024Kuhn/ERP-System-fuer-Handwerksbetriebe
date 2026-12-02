-- Lieferanten-Rechnungen: „bezahlt“ ist die einzige Wahrheit für den Zahlstatus.
--
-- WARUM
--   lieferant_geschaeftsdokument hatte zwei Schalter für „bezahlt“:
--     bezahlt          von Hand (Haken „Bereits bezahlt“ im Metadaten-Dialog, Offene Posten)
--     bereits_gezahlt  automatisch (Lieferant mit „Zahlung im Voraus“, KI/ZUGFeRD erkennt
--                      Lastschrift, Kreditkarte, Amazon …)
--   Die Offenen Posten blendeten beide aus, der Dialog zeigte aber nur „bezahlt“. Hatte die
--   Automatik nur bereits_gezahlt gesetzt, fehlte die Rechnung in den Offenen Posten, ohne dass
--   irgendwo ein Haken zu sehen war – und es gab keinen Weg, sie zurückzuholen.
--
--   Seit dieser Version setzt jede Automatik beide Schalter (LieferantGeschaeftsdokument
--   .markiereAutomatischBezahlt), der Haken von Hand raus setzt beide zurück, und die Offenen
--   Posten fragen nur noch „bezahlt = false“. bereits_gezahlt bleibt als Hinweis
--   „automatisch als bezahlt erkannt“.
--
-- WAS
--   Altbestand angleichen: Rechnungen und Gutschriften (lieferant_dokument.typ) mit
--   bereits_gezahlt = true, aber ohne Haken „bezahlt“, bekommen den Haken. Andere Belegarten
--   (Lieferschein, Angebot …) stehen nie in den Offenen Posten und bleiben unberührt.
--   Bezahlt am = vorhandenes Datum, sonst Rechnungsdatum, sonst heute. Bei automatisch bezahlten
--   Rechnungen ist das in aller Regel das Rechnungsdatum – so erscheint es auch im Export für den
--   Steuerberater.
--   Damit bleiben sie aus den Offenen Posten draußen wie bisher, zeigen den Haken aber an und
--   lassen sich mit „Haken raus“ wieder in die Offenen Posten holen.
--
-- IDEMPOTENT
--   Ein zweiter Lauf findet keine Zeile mehr (bezahlt ist danach true).

UPDATE lieferant_geschaeftsdokument gd
   SET bezahlt    = TRUE,
       bezahlt_am = COALESCE(gd.bezahlt_am, gd.dokument_datum, CURRENT_DATE)
 WHERE gd.bereits_gezahlt = TRUE
   AND (gd.bezahlt = FALSE OR gd.bezahlt IS NULL)
   AND EXISTS (SELECT 1
                 FROM lieferant_dokument d
                WHERE d.id = gd.id
                  AND d.typ IN ('RECHNUNG', 'GUTSCHRIFT'));
