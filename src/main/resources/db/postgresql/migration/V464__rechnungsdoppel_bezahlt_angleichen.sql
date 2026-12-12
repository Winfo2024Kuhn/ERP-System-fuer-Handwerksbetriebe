-- Einmalige Angleichung (Issue #503): Rechnungsdoppel ohne Typ-Kuerzel bekommen den
-- Bezahlt-Haken ihres Zwillings mit Kuerzel.
--
-- Warum: Im Offene-Posten-Center (projekt_geschaeftsdokument) stehen manche Rechnungen
-- doppelt - einmal mit Kuerzel ("RE-2025/03/00012") und einmal ohne ("2025/03/00012",
-- z. B. aus einem hochgeladenen ZUGFeRD-PDF oder einer Datenuebernahme). Wurde nur der
-- Eintrag mit Kuerzel abgehakt, blieb das Doppel offen: die bezahlte Rechnung stand
-- weiter unter "Kommt noch rein" und lief in den Mahnlauf.
--
-- Was passiert: Ein Eintrag b gilt als Doppel von a, wenn
--   * a mit einem Kuerzel des Nummernkreises beginnt (AG, AB, NA, RE, TR, AR, SR, GU, ST + "-"),
--   * b genau die Nummer von a ohne Kuerzel traegt (Gross-/Kleinschreibung egal),
--   * beide im selben Projekt haengen (projekt_dokument.projekt).
-- Ist a bezahlt und b nicht, wird b auf bezahlt gesetzt. Zahlungsdatum oder -betrag gibt es
-- an projekt_geschaeftsdokument nicht, also gibt es sonst nichts zu uebernehmen.
--
-- Was sich NICHT aendert: Kein Eintrag wird geloescht (Dokumente nie automatisch loeschen),
-- kein Eintrag wird auf "offen" zurueckgesetzt, Nummer, Betrag, Datum, Mahnstufe,
-- gutgeschrieben und der Haken am Projekt bleiben, wie sie sind. Neue Doppel verhindert
-- util.Rechnungsnummern beim Anlegen.
--
-- Idempotent: Es werden nur Doppel mit bezahlt = FALSE gewaehlt, ein zweiter Lauf trifft
-- nichts mehr.
UPDATE projekt_geschaeftsdokument b
SET bezahlt = TRUE
FROM projekt_dokument b_dok,
     projekt_geschaeftsdokument a
JOIN projekt_dokument a_dok ON a_dok.id = a.id
WHERE b_dok.id = b.id
  AND b.bezahlt = FALSE
  AND a.bezahlt = TRUE
  AND a.id <> b.id
  AND a.dokumentid ~* '^(AG|AB|NA|RE|TR|AR|SR|GU|ST)-'
  AND LOWER(b.dokumentid) = LOWER(SUBSTRING(a.dokumentid FROM 4))
  AND a_dok.projekt = b_dok.projekt;
