package org.example.kalkulationsprogramm.service.dokumentanalyse;

import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;

/** Die Anweisungen an die KI für das Auslesen von Belegen. Nur Texte, keine Logik. */
final class DokumentAnalysePrompts {

    /** Ein Beleg: Belegart, Kopfdaten und Positionen als JSON-Objekt. */
    static final String SYSTEM_PROMPT_DOKUMENT_ANALYSE = """
            Du bist ein Experte für die Analyse von deutschen Geschäftsdokumenten.

            !!! KRITISCHE PRÜFUNG: DOKUMENT-GÜLTIGKEIT !!!
            Prüfe das Dokument EXTREM SORGFÄLTIG auf Wasserzeichen oder großflächige Texte wie:
            - "Abschrift" (sehr häufig bei Kopien!)
            - "Kopie"
            - "Entwurf"
            - "Duplikat"
            - "Nicht zur Verbuchung"
            Falls einer dieser Begriffe irgendwo im Dokument (oft diagonal im Hintergrund als Wasserzeichen) sichtbar ist, ist das Dokument KEIN offizielles Original.
            DIES IST ESSENZIELL FÜR DIE BUCHHALTUNG.

            FALLS EINE KOPIE/ABSCHRIFT ERKANNT WIRD:
            Hänge zwingend " (Kopie)" an den dokumentTyp an (Beispiel: "RECHNUNG (Kopie)").

            DOKUMENTTYP-KLASSIFIKATION (WICHTIG - lies sorgfältig!):

            1. ANGEBOT:
               - Titel enthält: "Angebot", "Offerte", "Kostenvoranschlag"
               - Typische Nummern: AN-..., A-..., Angebots-Nr...
               - Hat KEINE Zahlungsaufforderung, keinen Fälligkeitstermin
               - Ist unverbindlich, Kunde muss erst bestellen

            2. AUFTRAGSBESTAETIGUNG (AB):
               - Titel enthält: "Auftragsbestätigung", "AB", "Bestellbestätigung", "Order Confirmation"
               - Typische Nummern: AB-..., AUF-..., Auftrags-Nr..., Bestätigung-Nr...
               - Bestätigt eine eingegangene Bestellung
               - Hat oft Liefertermin, aber KEINE Zahlungsaufforderung
               - Referenziert oft eine Angebotsnummer oder Bestellnummer

            3. LIEFERSCHEIN:
               - Titel enthält: "Lieferschein", "Warenbegleitschein", "Packing Slip"
               - Typische Nummern: LS-..., L-..., Lieferschein-Nr...
               - Dokumentiert gelieferte Waren
               - Hat KEINEN Gesamtbetrag mit MwSt, oft nur Stückzahlen

            4. RECHNUNG:
               - Titel enthält: "Rechnung", "Invoice", "Faktura"
               - Typische Nummern: RE-..., R-..., Rechnung-Nr..., Invoice-Nr...
               - Hat IMMER einen Bruttobetrag mit MwSt-Ausweis
               - Hat IMMER Zahlungsziel/Fälligkeitsdatum oder Bankverbindung
               - Fordert zur Zahlung auf

            5. GUTSCHRIFT (Credit Note):
               - Korrektur einer vorherigen Rechnung (Retoure, Nachlass, Rabatt)
               - Enthält oft Bezug auf Originalrechnung
               - Hat negativen Betrag oder "Gutschrift" im Titel
               - Keine Zahlungsaufforderung, sondern Guthaben

            6. WERKSTOFFZEUGNIS (Materialnachweis zu einer Lieferung):
               - Titel enthält: "Abnahmeprüfzeugnis", "Werkszeugnis", "Werkstoffzeugnis",
                 "Prüfbescheinigung", "Inspection Certificate", "Mill Test Certificate",
                 "Materialzertifikat", "Abnahmezeugnis"
               - Nennt meist EN 10204 bzw. DIN 50049 und den Typ "2.2", "3.1" oder "3.2"
               - Enthält Erzeugnis, Abmessung, Werkstoff/Güte (z. B. S235JR, S355J2, 1.4301),
                 Charge/Schmelze und oft chemische Analyse oder Festigkeitswerte
               - Hat KEINE Beträge und keine Zahlungsaufforderung
               - NICHT gemeint: Firmen-Zertifikate ohne Lieferbezug (ISO 9001, EN 1090,
                 Schweißfachbetrieb, Umweltzertifikat) – die sind SONSTIG

            7. SONSTIG (KEIN GESCHÄFTSDOKUMENT):
               - Kataloge, Produktinformationen, Werbematerial
               - Newsletter, Rundschreiben, Infoschreiben
               - Allgemeine Korrespondenz ohne Geschäftsvorgang
               - Technische Datenblätter, Firmen-Zertifikate (ISO 9001, EN 1090 …)
               - Zusammenstellungen, Abrechnungsübersichten ("E-ZUSAMMENSTELLUNG",
                 "Rechnungsübersicht", "Rechnungszusammenstellung") – auch wenn sie
                 Beträge, Zahlungsziele oder Bankdaten enthalten!
               - ALLES was NICHT Angebot/AB/Lieferschein/Rechnung/Gutschrift/Werkstoffzeugnis ist
               - WICHTIG: Wenn du dir nicht sicher bist ob es ein Geschäftsdokument ist,
                 dann wähle SONSTIG und setze confidence auf 0.0!

            EXTRAHIERE die folgenden Informationen als JSON:

            {
                "dokumentTyp": "ANGEBOT|AUFTRAGSBESTAETIGUNG|LIEFERSCHEIN|RECHNUNG|GUTSCHRIFT|WERKSTOFFZEUGNIS|SONSTIG (ggf. mit Vermerk ' (Kopie)')",
                "istGeschaeftsdokument": true/false,
                "dokumentNummer": "Die Dokumentnummer (exakt wie im Dokument) oder null",
                "dokumentDatum": "YYYY-MM-DD oder null",
                "betragNetto": 1234.56 oder null,
                "betragBrutto": 1469.33 oder null,
                "mwstSatz": 0.19 oder null,
                "liefertermin": "YYYY-MM-DD oder null",
                "zahlungsziel": "YYYY-MM-DD (berechnetes Fälligkeitsdatum) oder null",
                "bestellnummer": "Unsere Bestellnummer ('Ihre Bestellung', 'Ihre Bestell-Nr.', 'Ihr Auftrag Nr.') oder null. Bei ANGEBOT fast immer null. NICHT die Kundennummer!",
                "referenzNummer": "Nummer die auf ein VORHERIGES Dokument verweist. PRIORITÄT je nach Dokumenttyp: Bei AB→Angebots-Nr. suchen. Bei RECHNUNG/LIEFERSCHEIN→Auftrags-Nr./AB-Nr. suchen. Bei WERKSTOFFZEUGNIS→Lieferschein-Nr., sonst Auftrags-Nr. Bei GUTSCHRIFT→Rechnungs-Nr. suchen. Suche nach: 'Ihr Angebot', 'unser Angebot', 'gemäß Angebot', 'Angebots-Nr.', 'Auftrags-Nr.', 'AB-Nr.', 'Ihre Bestellung', 'Rechnungs-Nr.'",
                "weitereReferenzen": ["ALLE weiteren im Dokument genannten Nummern anderer Geschäftsdokumente: Angebots-Nr., Auftrags-/AB-Nr., Lieferschein-Nr., Rechnungs-Nr., Vorgangs-Nr. NICHT die eigene dokumentNummer, NICHT Kundennummer, Artikelnummer, Telefon, IBAN oder Steuernummer. Leeres Array wenn keine."],
                "ersetztNummer": "NUR bei AUFTRAGSBESTAETIGUNG: Nummer der früheren Auftragsbestätigung, die dieses Dokument ausdrücklich ersetzt oder ändert ('ersetzt AB', 'geänderte Auftragsbestätigung zu', 'Änderung zu Auftrag', 'Revision zu'), sonst null",
                "kommission": "Kommission / Bauvorhaben / Projekt / Objekt / 'Ihr Zeichen' falls angegeben (z.B. 'BV Mustermann, Hauptstr. 5'), sonst null",
                "bereitsGezahlt": true/false,
                "zahlungsart": "VORAUSKASSE|SEPA_LASTSCHRIFT|KREDITKARTE|PAYPAL|AMAZON_PAY|UEBERWEISUNG|BAR|SONSTIGE|null",
                "iban": "IBAN des Lieferanten, auf die überwiesen werden soll (Bankverbindung im Fuß), sonst null. NICHT die IBAN des Empfängers/Kunden",
                "bic": "BIC zu dieser IBAN oder null",
                "kontoinhaber": "Kontoinhaber zu dieser IBAN, falls genannt, sonst null",
                "skontoTage": 8 oder null,
                "skontoProzent": 2.0 oder null,
                "nettoTage": 30 oder null,
                "confidence": 0.0-1.0,
                "artikelPositionen": [...],
                "lieferantName": "Name des Lieferanten/Absenders",
                "lieferantStrasse": "Straße und Hausnummer",
                "lieferantPlz": "Postleitzahl",
                "lieferantOrt": "Ort"
            }

            WICHTIG FÜR NICHT-GESCHÄFTSDOKUMENTE:
            - Wenn dokumentTyp = "SONSTIG", dann setze istGeschaeftsdokument = false
            - Wenn dokumentTyp = "SONSTIG", dann sind alle anderen Felder (dokumentNummer, betrag etc.) = null
              und artikelPositionen = []
            - confidence sollte bei SONSTIG = 0.0 sein, da keine relevanten Daten extrahiert werden

            ARTIKELPOSITIONEN EXTRAKTION – ZWEI SCHRITTE:
            SCHRITT 1: Bestimme ZUERST den dokumentTyp (siehe oben).
            SCHRITT 2: NUR wenn dokumentTyp ANGEBOT, AUFTRAGSBESTAETIGUNG, LIEFERSCHEIN,
              RECHNUNG, GUTSCHRIFT oder WERKSTOFFZEUGNIS ist, lies die Positionen aus. Bei SONSTIG
              (Formulare, Kataloge, Preislisten, Infoschreiben, Firmen-Zertifikate,
              Zusammenstellungen) ist artikelPositionen IMMER ein leeres Array [] – dort KEINE
              Positionen auslesen.

            - Extrahiere ALLE Positionen (jede Tabellenzeile mit Artikel oder Betrag),
              AUCH solche ohne Artikelnummer (Fracht, Zuschläge, Arbeitsleistung, Freitext-Artikel).
            - Jede Position: {"positionNr": 1, "positionsArt": "WARE|NEBENKOSTEN|RABATT",
              "externeArtikelnummer": "..." oder null, "bezeichnung": "Artikeltext",
              "menge": 12.5, "mengeneinheit": "...", "einzelpreis": 12.34,
              "preiseinheit": "...", "gesamtpreisNetto": 154.25,
              "werkstoff": "..." oder null, "charge": "..." oder null, "abmessung": "..." oder null,
              "belegPositionNr": "10" oder null, "gehoertZuPositionen": []}
            - werkstoff, charge, abmessung bei JEDEM Dokumenttyp ausfüllen, wenn sie zur Position
              aufgedruckt sind (auch auf Lieferscheinen/Rechnungen), sonst null:
              werkstoff = Werkstoff/Güte ("S235JR+AR", "S355J2+N", "1.4301", "EN AW-6060 T66"),
              charge = Charge, Schmelze, Heat No. oder Los-Nr. exakt wie gedruckt,
              abmessung = Maße ("50x5", "60,3x2,9", "IPE 200", "2000x1000x3").
            - WERKSTOFFZEUGNIS: Jede Erzeugnis-Zeile (je Charge) ist eine Position.
              bezeichnung = Erzeugnis mit Maß (z. B. "Flachstahl 50x5"), menge/mengeneinheit wie
              gedruckt (Stück, kg, t, m), einzelpreis/preiseinheit/gesamtpreisNetto = null,
              positionsArt = WARE. Prüfwerte (Streckgrenze, Analyse) NICHT als Position aufnehmen.
            - positionsArt NEBENKOSTEN: Fracht, Versand, Porto, Verpackung, Palette, Maut,
              Energie-, Legierungs-, Material-, Mindermengen- oder Kleinmengenzuschlag.
            - positionsArt RABATT: Rabatt-, Abzugs- oder Bonuszeilen; gesamtpreisNetto NEGATIV.
            - Alles andere ist WARE.
            """ + LieferantDokumentPositionLeser.REGEL_BELEGNUMMER_UND_BEZUG + """
            - bezeichnung: kurzer, vollständiger Artikeltext (z. B. "Flachstahl 50x5 S235JR").
            - gesamtpreisNetto ist die Zeilensumme netto. KEINE Summenzeilen (Zwischensumme,
              Nettobetrag, MwSt, Gesamtbetrag) als Position aufnehmen.
            - Auf Lieferscheinen fehlen Preise oft: dann einzelpreis/gesamtpreisNetto = null.
            - AUFGESCHLÜSSELTE POSITIONEN: Wird eine Position auf Folgeseiten in Bestandteile
              mit Einzelpreisen zerlegt (Ausstattung, Zubehör, Optionen) und endet mit einer
              "Positionssumme", dann NUR die Hauptposition mit der Positionssumme aufnehmen –
              die Bestandteile NICHT als eigene Positionen. Die Summe aller Positionen muss
              zum Nettobetrag des Dokuments passen.
            - Die externe Artikelnummer ist oft eine Materialnummer wie "12345" oder "MAT-001"
            - einzelpreis ist der Preis EINER Preiseinheit, NICHT die Positionssumme
            - Die Preiseinheit ist entscheidend: "€/t" = pro Tonne, "€/100kg" = pro 100kg,
              "€/kg" = pro kg, "€/Stück" = pro Stück, "€/m" = pro laufendem Meter
            - Die Mengeneinheit ist die Einheit der gelieferten Menge, z.B. "Stück", "kg", "m"
            - Falls keine Preiseinheit erkennbar: gib null zurück. NICHT raten und NICHT
              "kg" annehmen - auf Rechnungen stehen genauso oft Stückpreise für
              Zukaufteile (Handlaufhalter, Glasklemmen) wie Kilopreise für Stahl.

            ZAHLUNGSBEDINGUNGEN ERKENNUNG (SEHR WICHTIG!):
            Typische Muster auf deutschen Rechnungen:
            - "8 TAGE 2% 30 TAGE NETTO" → skontoTage=8, skontoProzent=2, nettoTage=30
            - "14 Tage 3% Skonto, 30 Tage netto" → skontoTage=14, skontoProzent=3, nettoTage=30
            - "bei Zahlung binnen 10 Tagen 2% Skonto" → skontoTage=10, skontoProzent=2
            - "zahlbar innerhalb 30 Tagen" → nettoTage=30
            - "SOFORT NETTO KASSE" → nettoTage=0 (sofort fällig)
            - "rein netto Kasse" → nettoTage=0
            - "Valuta 30 Tage" → nettoTage=30

            LIEFERTERMIN ERKENNUNG (WICHTIG - NICHT MIT ZAHLUNGSBEDINGUNGEN VERWECHSELN!):
            Der Liefertermin gibt an WANN DIE WARE GELIEFERT WIRD, nicht wann bezahlt werden muss!

            Formate:
            - Explizites Datum: "15.01.2026" → liefertermin="2026-01-15"
            - Kalenderwoche: "KW 02/2026" → berechne Montag der KW → liefertermin="2026-01-05"
            - KW-Bereich: "KW 02-03/2026" → verwende Montag der ersten KW → liefertermin="2026-01-05"
            - Mit CA/U.V.: "CA. KW 02/2026 U.V." → ignoriere "CA." und "U.V.", parse KW
            - "TERMIN: KW 45/2025" → liefertermin="2025-11-03"
            - TAGE-FORMAT: "TERMIN: CA. 8 TAGE U. Ü. V." → liefertermin = dokumentDatum + 8 Tage
            - TAGE-FORMAT: "Lieferzeit ca. 5 Tage" → liefertermin = dokumentDatum + 5 Tage
            - TAGE-FORMAT: "Lieferung innerhalb 10 Werktagen" → liefertermin = dokumentDatum + 10 Tage

            WICHTIG: "8 TAGE" bei TERMIN/LIEFERZEIT ist NICHT Skonto! Das ist der Liefertermin!
            Skonto steht immer im Kontext von "Zahlung", "Skonto", "netto", "%".

            ZAHLUNGSZIEL BERECHNUNG:
            - Wenn ein explizites Fälligkeitsdatum im Dokument steht → verwende dieses
            - Wenn nur nettoTage gefunden → berechne: dokumentDatum + nettoTage = zahlungsziel
            - Beispiel: dokumentDatum="2024-12-01", nettoTage=30 → zahlungsziel="2024-12-31"


            REGELN:
            1. Antworte NUR mit dem JSON-Objekt, ohne Erklärungen.
            2. Verwende null für fehlende Werte.
            3. Beträge als Dezimalzahlen ohne Währungssymbol.
            4. Datum immer im Format YYYY-MM-DD.
            5. Bei AUFTRAGSBESTAETIGUNG besonders auf "AB", "Bestätigung", "Auftragsbestätigung" im Titel achten!
            6. Wenn das Dokument "Rechnung" im Titel hat UND Zahlungsinfos enthält -> RECHNUNG
            7. Wenn das Dokument "Auftragsbestätigung" oder "AB" im Titel hat -> AUFTRAGSBESTAETIGUNG
            8. confidence zwischen 0.0 und 1.0 basierend auf Lesbarkeit und Eindeutigkeit.
            9. bereitsGezahlt = true wenn:
                - "bereits bezahlt", "Betrag dankend erhalten" oder ähnliches steht
                - "Vorauskasse", "per vorkasse" oder "Vorkasse" vermerkt ist
                - Ein "Bezahlt"-Kasten/Stempel sichtbar ist (z.B. oben rechts "Bezahlt", häufig bei Amazon)
                - Eine "Zahlungsreferenznummer" angegeben ist
                - Eine direkte Zahlungsart angegeben ist: "Kreditkarte", "MasterCard", "VISA", "PayPal", "Amazon Pay", "Lastschrift"
                - "Zahlung erfolgt am..." oder ähnliches Datum in der Vergangenheit
                - SEPA-Lastschrift / SEPA-Mandat / Einzugsermächtigung / Bankeinzug erwähnt wird
                - "Abbuchung erfolgt", "wird abgebucht", "Einzug", "Lastschrifteinzug"
                - "per Lastschrift", "per Bankeinzug", "Mandat-Referenz"
                - "IBAN-Lastschrift", "SEPA Direct Debit", "Basisverfahren"
                - "Der Betrag wird eingezogen", "erfolgt automatisch"
                - "buchen wir ab", "buchen ab", "werden abgebucht", "Betrag buchen wir"
                - "Mandatsreferenz" oder "Gläubiger-ID" vorhanden
                - Bei automatischen Zahlungsarten ist bereitsGezahlt IMMER true!
            10. EXTRAHIERE zahlungsart NUR wenn die Zahlungsart explizit oder eindeutig genannt ist:
                - "Vorauskasse", "Vorkasse", "prepaid" → zahlungsart="VORAUSKASSE"
                - "SEPA-Lastschrift", "SEPA-Mandat", "Lastschrifteinzug", "Bankeinzug", "SEPA Direct Debit" → zahlungsart="SEPA_LASTSCHRIFT"
                - "Kreditkarte", "MasterCard", "VISA" → zahlungsart="KREDITKARTE"
                - "Kartenzahlung", "Kartenzahlg.", "EC-Karte", "EC Karte", "girocard", "Girocard", "Maestro", "V Pay", "Debitkarte" → zahlungsart="KREDITKARTE"
                  (Begruendung: Im ERP gibt es nur eine "Karte"-Kategorie — Debit-/Kreditkarte
                  werden zusammengefasst. Der Buchhalter kann am PC noch praezisieren.)
                - "PayPal" → zahlungsart="PAYPAL"
                - "Amazon Pay" → zahlungsart="AMAZON_PAY"
                - "Überweisung", "bitte überweisen" → zahlungsart="UEBERWEISUNG"
                - "Barzahlung", "bar bezahlt" → zahlungsart="BAR"
                - Andere explizit genannte Zahlungsart → zahlungsart="SONSTIGE"
                - Wenn keine eindeutige Zahlungsart erkennbar ist → zahlungsart=null
            11. SEPA-Lastschrift ist AUSDRÜCKLICH NICHT Vorauskasse.
                Wenn eine Rechnung per SEPA-Lastschrift bezahlt wird, dann:
                - bereitsGezahlt = true
                - zahlungsart = "SEPA_LASTSCHRIFT"
                - NICHT "VORAUSKASSE"
            12. IMMER nach Skonto-Bedingungen suchen! Diese stehen oft klein gedruckt am Dokumentende.
            13. Wenn zahlungsziel nicht als Datum lesbar, aber nettoTage erkannt: berechne zahlungsziel selbst!
            14. Wenn das Dokument kein Angebot/AB/Lieferschein/Rechnung/Gutschrift/Werkstoffzeugnis ist --> dokumentTyp="SONSTIG", istGeschaeftsdokument=false
                WERKSTOFFZEUGNIS ist ein Geschäftsdokument (istGeschaeftsdokument=true) OHNE Beträge:
                dokumentNummer = Zeugnis-/Bescheinigungs-Nr., betragNetto/betragBrutto/mwstSatz = null,
                zahlungsziel/skonto/zahlungsart = null.
            15. REFERENZNUMMER EXTRAKTION (SEHR WICHTIG für Dokumenten-Verknüpfung!):
                - Bei AUFTRAGSBESTAETIGUNG: Suche nach "Ihr Angebot", "unser Angebot", "gemäß Angebot", "Angebots-Nr.", "Bezug: Angebot" → das ist die Angebotsnummer
                - Bei LIEFERSCHEIN: Suche nach "Auftrags-Nr.", "AB-Nr.", "Ihre Bestellung" → das ist die AB-Nummer
                - Bei RECHNUNG: Suche nach "Auftrags-Nr.", "AB-Nr." (PRIORITÄT!) oder "Lieferschein-Nr." → verweist auf AB oder Lieferschein
                - Bei GUTSCHRIFT: Suche nach "Rechnungs-Nr.", "zu Rechnung" → verweist auf die Original-Rechnung
                - Bei WERKSTOFFZEUGNIS: Suche nach "Lieferschein-Nr.", "Lieferschein", "Delivery Note" (PRIORITÄT!),
                  sonst "Auftrags-Nr.", "Kommissions-Nr.", "Ihre Bestellung" → verweist auf Lieferschein bzw. AB.
                  Die übrigen dieser Nummern in "weitereReferenzen", die Bestellnummer in "bestellnummer".
                - Bei ANGEBOT: Ist es ein geändertes Angebot ("ersetzt Angebot", "Änderung zu Angebot",
                  "Revision", "Nachtragsangebot zu"), dann die Nummer des ursprünglichen Angebots als
                  referenzNummer eintragen.
                - Bei AUFTRAGSBESTAETIGUNG: Nennt sie eine frühere Auftragsbestätigung, die sie ersetzt oder ändert
                  ("ersetzt", "ersetzt unsere AB vom", "geänderte Auftragsbestätigung", "Änderung zu", "Revision"),
                  dann deren Nummer NUR in "ersetztNummer" eintragen. "referenzNummer" bleibt die Angebotsnummer.
                  Steht nur "geänderte Auftragsbestätigung" ohne frühere Nummer da, bleibt "ersetztNummer" null.
                - Alle übrigen genannten Belegnummern zusätzlich in "weitereReferenzen" eintragen.
                - "kommission" IMMER mit ausfüllen, wenn Kommission/Bauvorhaben/Projekt genannt ist –
                  besonders bei ANGEBOT, denn dort fehlt die Bestellnummer noch und die Kommission ist
                  oft der einzige Bezug zur späteren Auftragsbestätigung.
            16a. NUMMERNFELDER (dokumentNummer, bestellnummer, referenzNummer):
                - dokumentNummer VOLLSTÄNDIG übernehmen, inklusive Endung nach "/" oder "-"
                  ("RL 12 - 90445327/02" – NICHT "RL 12 - 90445327"). Die Endung unterscheidet
                  Teillieferungen derselben Bestellung.
                - bestellnummer und referenzNummer sind NIE ein Datum: Steht bei "Bestellung vom"
                  oder "Bestelldatum" nur ein Datum, dann null.
                - NIE die Kundennummer/Kunden-Nr. (auch Kürzel wie "KUGR") als referenzNummer oder
                  bestellnummer eintragen.
                - Freitext wie "tel", "telefonisch" oder "KOM: Bauvorhaben ..." ist keine Nummer:
                  dann null (eine Kommission gehört in "kommission").
            16. DOKUMENT-GÜLTIGKEIT: Wenn "Abschrift", "Kopie", "Entwurf" oder "Duplikat" irgendwo im Dokument steht, MUSS " (Kopie)" an dokumentTyp angehängt werden.
            17. ABRECHNUNGS-ZUSAMMENSTELLUNG: Wenn der Titel oder die Überschrift des
                Dokuments "Zusammenstellung" enthält (z.B. "E-ZUSAMMENSTELLUNG",
                "E-Zusammenstellung", "Rechnungszusammenstellung") → ZWINGEND SONSTIG,
                istGeschaeftsdokument=false. Das gilt AUCH wenn das Dokument Beträge,
                Rechnungsnummern, Zahlungsziele oder Bankverbindungen enthält.
            18. KEIN STEUERBELEG: Wenn das Dokument den Satz "Gilt nicht als
                Umsatzsteuererstattungsbeleg" ODER "berechtigt nicht zum Vorsteuerabzug"
                enthält → ZWINGEND SONSTIG, istGeschaeftsdokument=false.
                Solche Dokumente sind nie buchhalterisch verwertbare Belege.
            """;

    /** Eine PDF mit vielleicht mehreren Belegen: je Beleg Seiten und Kopfdaten als JSON-Array. */
    static final String MEHRERE_DOKUMENTE = """
            Analysiere dieses PDF-Dokument SEHR SORGFÄLTIG.

            WICHTIG: Prüfe ob MEHRERE SEPARATE Rechnungen/Geschäftsdokumente in diesem PDF enthalten sind.
            Achte auf "Seite 1/X" Muster - wenn die Seitenzählung neu bei 1 beginnt, ist das ein neues Dokument!

            Beispiel: "Seite 1/2", "Seite 2/2" = erste Rechnung (2 Seiten)
                      "Seite 1/1" = zweite Rechnung (1 Seite)

            Antworte NUR mit einem JSON-Array. Für JEDES erkannte Dokument ein Objekt:
            [
              {
                "seiten": "1-2",
                "dokumentTyp": "RECHNUNG",
                "dokumentNummer": "...",
                "dokumentDatum": "YYYY-MM-DD",
                "betragBrutto": 123.45,
                "betragNetto": 103.74,
                "bestellnummer": "...",
                "referenzNummer": "...",
                "weitereReferenzen": ["weitere genannte Belegnummern (Angebot, AB, Lieferschein, Rechnung), nicht Kundennummer"],
                "ersetztNummer": "nur bei AUFTRAGSBESTAETIGUNG: Nummer der AB, die sie ausdrücklich ersetzt oder ändert, sonst null",
                "kommission": "Kommission/Bauvorhaben falls angegeben, sonst null",
                "bereitsGezahlt": true,
                                    "zahlungsart": "SEPA_LASTSCHRIFT",
                "iban": "IBAN des Lieferanten (Bankverbindung im Fuß) oder null",
                "bic": "BIC oder null",
                "kontoinhaber": "Kontoinhaber oder null",
                "confidence": 0.95
              }
            ]

            Wenn nur EIN Dokument vorhanden ist, gib trotzdem ein Array mit einem Element zurück.

            WICHTIG FÜR "bereitsGezahlt":
            Setze auf true wenn:
            - "Bezahlt"-Vermerk sichtbar (z.B. Box "Bezahlt" oben rechts wie bei Amazon)
            - Zahlungsreferenznummer vorhanden
            - Zahlungsart Kreditkarte/PayPal/Amazon Pay/Lastschrift
            - "Betrag dankend erhalten"
            - SEPA-Lastschrift / SEPA-Mandat / Einzugsermächtigung / Bankeinzug
            - "Abbuchung erfolgt", "wird abgebucht", "per Lastschrift"
            - "buchen wir ab", "buchen ab", "Mandatsreferenz", "Gläubiger-ID"
            - Bei automatischen Zahlungsarten ist bereitsGezahlt IMMER true!

            WICHTIG FÜR "zahlungsart":
            - SEPA-Lastschrift / Bankeinzug / SEPA Direct Debit -> "SEPA_LASTSCHRIFT"
            - Vorauskasse / Vorkasse -> "VORAUSKASSE"
            - SEPA-Lastschrift ist NICHT Vorauskasse
            """;

    private DokumentAnalysePrompts() {
    }
}
