-- Lieferanten-Dokumente: Original-XML der E-Rechnung neben der Anzeige-Datei merken.
--
-- WARUM
--   Manche Lieferanten schicken nur eine XRechnung (reine XML-Datei, kein PDF). Bisher war die
--   XML dann selbst die Anzeige-Datei des Belegs – ansehen oder drucken ging nicht. Jetzt erzeugt
--   das Programm aus der XML ein lesbares PDF ("Lesefassung") und zeigt dieses an. Die XML bleibt
--   unverändert liegen und ist weiter herunterladbar, denn maßgeblich ist immer die XML.
--
--   gespeicherter_dateiname  ist ab jetzt nach Möglichkeit immer ein PDF: das PDF des Lieferanten
--                            oder die erzeugte Lesefassung.
--   original_xml_dateiname   gespeicherter Name der XML-Datei daneben (NULL = Beleg ohne XML).
--   lesefassung              TRUE nur, wenn das Anzeige-PDF vom Programm aus der XML erzeugt wurde.
--                            Kommt später das echte PDF, ersetzt es die Lesefassung (wieder FALSE).
--
--   Den Altbestand (Belege, deren Anzeige-Datei noch die XML ist) stellt der Nachlauf
--   POST /api/emails/admin/backfill-xml-to-pdf um – nicht diese Migration, weil dafür Dateien erzeugt werden.
--
-- IDEMPOTENT
--   ADD COLUMN IF NOT EXISTS.

ALTER TABLE lieferant_dokument ADD COLUMN IF NOT EXISTS original_xml_dateiname VARCHAR(255);
ALTER TABLE lieferant_dokument ADD COLUMN IF NOT EXISTS lesefassung BOOLEAN NOT NULL DEFAULT FALSE;
