# Lieferanten

Unter **Vorlagen & Stammdaten → Lieferanten** stehen alle Lieferanten mit ihren Belegen: Angebote, Auftragsbestätigungen, Lieferscheine, Rechnungen und Werkstoffzeugnisse. Die meisten Belege kommen von selbst aus den E-Mails. Gescannte Belege kommen dazu, sobald sie unter „Belege“ geprüft sind und der Lieferant eingetragen ist. Jeder angemeldete Benutzer darf Lieferanten anlegen und ändern; welche Belege jemand sieht, hängt an den Rechten seiner Abteilung. Rechnungen von Lieferanten bezahlt man unter [Offene Posten](offene-posten-und-mahnungen.md).

## Lieferanten finden

In **Vorlagen & Stammdaten → Lieferanten** wird beim Tippen sofort gefiltert: „Freitext“ (Name, zweiter Name, Telefon, Ort, Straße, Ansprechpartner), „Name“, „Typ“ und „Ort“; „Filter zurücksetzen“ leert alle Felder. Nach E-Mail-Adressen sucht das Freitextfeld nicht. Die Lieferanten stehen als Karten nach Namen sortiert, 12 pro Seite. Auf der Karte steht der erste Ansprechpartner, bei mehreren mit „+2“ usw. Ein Klick öffnet den Lieferanten, der Stift beim Drüberfahren öffnet gleich das Bearbeiten.

## Neuen Lieferanten anlegen

1. **Vorlagen & Stammdaten → Lieferanten** → „Neuer Lieferant“.
2. „Name“ eintragen (Pflicht). Ein Lieferant mit gleichem Namen lässt sich nicht doppelt anlegen.
3. Bei Bedarf ausfüllen:
   - „Zweiter Name (optional)“: wie die Firma im Betrieb genannt wird, z. B. „Kfz Meier“ – darüber wird sie auch gefunden.
   - „Rollen“: was der Lieferant liefert, z. B. „Stahlhandel“ oder „Beschichtung / Verzinkerei“. Danach schlägt das Programm ihn beim Preiseintragen für passende Artikel vor.
   - „Eigene Kundennummer (beim Lieferanten)“.
   - „Standard-Kostenstelle“: neue Rechnungen dieses Lieferanten werden automatisch ganz auf diese Kostenstelle gebucht.
   - „Wird immer im Voraus bezahlt“: Neue Rechnungen dieses Lieferanten (per E-Mail oder gescannt) gelten beim Eingang sofort als bezahlt und stehen nicht in den Offenen Posten. Abschalten ändert nur neue Rechnungen; bei schon eingegangenen den Haken „Bereits bezahlt“ im Beleg entfernen.
   - Adresse, Telefon, Mobil.
   - „Haupt-E-Mail“: die allgemeine Adresse der Firma, z. B. `info@musterstahl.example`. Es gibt nur dieses eine Feld; Personen mit eigener Adresse kommen in den Reiter „Ansprechpartner“. Hat ein Lieferant aus früherer Zeit noch weitere Adressen, stehen sie darunter unter „Weitere Adressen“ und lassen sich per X entfernen, neue kommen dort nicht mehr dazu.
4. „Speichern“.

Personen beim Lieferanten (Außendienst, Innendienst, Buchhaltung …) trägt man danach im Reiter „Ansprechpartner“ ein, siehe unten.

## Warum die E-Mail-Adressen eines Lieferanten wichtig sind

Über die Haupt-E-Mail und die Adressen der Ansprechpartner erkennt das Programm, welche E-Mails von einem Lieferanten kommen: Mails von diesen Adressen und von anderen Adressen mit derselben Endung (alles nach dem @) gehören zu ihm. Bei Endungen wie gmail.com oder gmx.de zählt nur die genaue Adresse. Solche E-Mails landen im E-Mail-Center unter „Lieferanten“, und ihre PDF- und XML-Anhänge werden zu Belegen im Reiter „Dokumente“ des Lieferanten. Nach dem Speichern eines Lieferanten und nach dem Anlegen eines Ansprechpartners mit E-Mail (oder dem Ändern seiner E-Mail) sucht das Programm außerdem ältere, noch nicht zugeordnete E-Mails dieser Firma heraus, ordnet sie zu und liest ihre Belege ein. Teilen sich zwei Lieferanten dieselbe Endung, zählt dabei nur die genaue Adresse. Bei Handelsvertretern (Aufgabe „Vertreter“, „Handelsvertreter“ oder „Vertretung“) zählt immer nur ihre genaue Adresse, weil sie meist für mehrere Lieferanten schreiben; die Endung der eigenen Firma zählt nie. Für Ansprechpartner, die schon vor diesem Update eine E-Mail hatten, holt das Programm das einmal von selbst nach; zugeordnet wird sofort, das Einlesen der Belege verteilt es bei sehr vielen alten E-Mails auf mehrere Tage (höchstens 200 E-Mails mit Beleg am Tag), damit die KI-Kosten im Rahmen bleiben. Lässt sich ein Beleg nicht einlesen, bleibt er offen; die übrigen kommen trotzdem dran.

## Lieferant ändern oder löschen

In der Lieferantenansicht oben „Bearbeiten“ klicken, ändern, „Speichern“. Einen Lieferanten löschen geht nicht.

## Was zeigt die Lieferantenansicht?

Ein Klick auf einen Lieferanten unter **Vorlagen & Stammdaten → Lieferanten** öffnet ihn. Oben stehen Name, Rollen, „Zahlung im Voraus“ (falls gesetzt) und vier Zahlen:
- „Gesamtkosten“: alle Rechnungen netto,
- „Bestellungen“: Anzahl der Auftragsbestätigungen,
- „Artikel“: Artikel, für die dieser Lieferant einen Preis hat,
- „Lieferzeit Ø“: aus den Auftragsbestätigungen berechnet.

Reiter: „E-Mail-Verlauf“ (alle E-Mails des Lieferanten nach Verläufen, zuerst 25, „Mehr laden“ holt die nächsten; Suche und Filter durchsuchen alle; nur lesen), „Ansprechpartner“ (siehe unten), „Bankdaten“ (Bankverbindungen, siehe unten), „Anrufe“ (nur mit dem Recht „Anrufe & Anrufbeantworter“; Anrufe und Nachrichten wie bei Kunden, zuerst 50, „Mehr laden“ holt die nächsten; ein Link wie `/lieferanten?lieferantId=3&anruf=90` öffnet den Reiter mit diesem Anruf hervorgehoben, wie bei Kunden beschrieben), „Dokumente“, „Artikelnummern“ (nur wenn es neue Artikelnummern zuzuordnen gibt, siehe unten), „Notizen“ und „Reklamationen“. Rechts stehen die „Kontaktdaten“ mit „Standard-Kostenstelle“, „Bezahlung“ und einer Karte des Standorts.

## Ansprechpartner eines Lieferanten

Ein Lieferant kann beliebig viele Ansprechpartner haben, z. B. „Max Mustermann, Außendienst“ und „Erika Musterfrau, Innendienst“. In der Lieferantenansicht, Reiter „Ansprechpartner“:
- „Ansprechpartner hinzufügen“ öffnet das Formular: Anrede, Vorname, „Nachname“ (Pflicht), „Aufgabe“ (freier Text, z. B. Außendienst, Buchhaltung), Telefon, Handy, E-Mail, „Geburtstag“ (freiwillig, nicht in der Zukunft; erscheint im Kalender, ohne Alter) und Notiz. „Speichern“ bleibt gesperrt, bis ein Nachname da ist; eine falsch geschriebene E-Mail-Adresse wird vorher angemerkt.
- E-Mail: Hat der Lieferant eine Haupt-E-Mail, reicht der Teil vor dem @. Bei `info@musterstahl.example` steht im Feld fest `@musterstahl.example`; wer `max.mustermann` tippt, speichert `max.mustermann@musterstahl.example`. Hat der Lieferant mehrere Endungen (z. B. `musterstahl.example` und `musterstahl-handel.example`), steht rechts im Feld eine Auswahl; vorausgewählt ist die Endung der Haupt-E-Mail. Die Endungen lernt das Programm aus den Adressen des Lieferanten und seiner Ansprechpartner: Eine neue Endung trägt man einmal über „Andere Adresse eingeben“ als ganze Adresse ein, beim nächsten Ansprechpartner steht sie zur Auswahl. Aus dem freien Feld geht es mit „Adresse von musterstahl.example verwenden“ (bei mehreren Endungen „Bekannte Endung verwenden“) zurück. Wird eine ganze Adresse eingefügt, wählt das Feld eine bekannte Endung von selbst aus; bei einer unbekannten wechselt es ins freie Feld. Beim Bearbeiten ist die Endung der gespeicherten Adresse vorausgewählt. Ohne Haupt-E-Mail (oder bei gmail.com, gmx.de usw.) gibt es nur das freie Feld. Wird die Haupt-E-Mail später geändert, bleiben schon gespeicherte Adressen der Ansprechpartner, wie sie sind.
- Beim Schreiben einer E-Mail findet die Empfänger-Suche auch die Ansprechpartner der Lieferanten: Der Treffer zeigt den Lieferanten, die Adresse der Person und darunter ihren Namen mit Aufgabe.
- Der Stift neben einer Person öffnet dasselbe Formular zum Ändern, der Papierkorb löscht sie nach einer Rückfrage.
- Wer das Recht „Anrufe & Anrufbeantworter“ hat, ruft mit dem Hörer-Knopf neben der Nummer über die FRITZ!Box an: erst klingelt das eigene Telefon, nach dem Abheben wird verbunden. Die Nummer selbst öffnet das Telefonprogramm des Rechners, die E-Mail-Adresse das E-Mail-Programm.

Was im Hintergrund passiert: Telefon- und Handynummern der Ansprechpartner kennt auch die Anruferkennung. Ruft jemand von einer dieser Nummern an, zeigt das Anruf-Fenster den Lieferanten und den Namen der Person. Teilen sich mehrere Personen eine Nummer, etwa die Zentrale, erscheint nur der Lieferant. Ist das FRITZ!Box-Telefonbuch eingeschaltet, stehen die Ansprechpartner aktiver Lieferanten dort ebenfalls. Wird ein Ansprechpartner gelöscht, verschwindet er auch dort; frühere Anrufe bleiben beim Lieferanten.

Früher gab es beim Lieferanten nur ein Feld „Vertreter“. Was dort stand, steht jetzt als Ansprechpartner mit der Aufgabe „Vertreter“ im Reiter.

In der Handy-App stehen die Ansprechpartner beim Lieferanten unter „Ansprechpartner“ mit Knöpfen zum Anrufen und Mailen. Angezeigt werden Name, Aufgabe, Telefon und E-Mail; sie werden für die Nutzung ohne Netz auf dem Gerät gespeichert, Notizen nicht. Ändern lassen sich die Ansprechpartner nur am PC.

## Bankverbindungen eines Lieferanten

Im Reiter „Bankdaten“ stehen die Konten, auf die du an den Lieferanten überweist. Die Zahl am Reiter zählt die aktiven.

- **Von selbst:** Beim Einlesen jeder Rechnung (E-Rechnung oder KI), egal ob per E-Mail gekommen oder hochgeladen, vergleicht das Programm die IBAN auf der Rechnung mit den gespeicherten. Eine neue IBAN wird als „Nicht bestätigt“ eingetragen (gelber Rahmen), und die Rechnung bekommt in den offenen Posten den Hinweis „Bitte prüfen“ mit dem Link „Bankverbindung prüfen“ hierher. Die Karte zeigt, woher die IBAN kommt und wann sie zuletzt auf einer Rechnung stand.
- **Bestätigen:** Ruf beim Lieferanten unter der bekannten Nummer an (nicht unter der auf der Rechnung) und lass dir die IBAN bestätigen. Dann „Bestätigen“ klicken und die Rückfrage mit „Ja, telefonisch geprüft“ beantworten. Die Karte zeigt danach, wann und von wem bestätigt wurde. Nur bestätigte Bankverbindungen kommen in eine Sammelüberweisung. So landet eine gefälschte Rechnung mit fremder IBAN nicht unbemerkt in der Überweisung. Bestätigen dürfen alle, die „Rechnungen genehmigen“ dürfen.
- **Von Hand anlegen:** „Bankverbindung hinzufügen“: IBAN (Pflicht), BIC, Bank, Kontoinhaber (leer = Name des Lieferanten) und „Standard für Überweisungen“ (gilt, wenn auf einer Rechnung keine IBAN steht; festlegen dürfen das nur alle, die „Rechnungen genehmigen“ dürfen). Die IBAN wird beim Tippen in Vierergruppen geschrieben und geprüft: Länge je Land und Prüfziffer. Ein Tippfehler wird am Feld erklärt, „Speichern“ bleibt bis dahin gesperrt. Was du von Hand einträgst, gilt als bestätigt, wenn du bestätigen darfst; sonst muss es jemand mit diesem Recht bestätigen.
- **Bearbeiten und Deaktivieren:** Der Stift ändert die Angaben. Änderst du die IBAN, gilt dasselbe wie beim Anlegen. Ohne dieses Recht hebt auch eine Änderung von BIC oder Kontoinhaber die Bestätigung auf; der Dialog sagt das vorher. „Deaktivieren“ nimmt ein altes Konto aus den Überweisungen; die Karte wird blass und rutscht nach unten, „Aktivieren“ holt sie zurück. Ohne das Recht „Rechnungen genehmigen“ ist sie danach wieder nicht bestätigt; das Programm fragt vorher nach. Gelöscht wird nichts.

## Neue Artikelnummern zuordnen (Preise aus Belegen)

Preise aus Rechnungen, Angeboten und Auftragsbestätigungen eines Lieferanten trägt das Programm von selbst beim Artikel ein, aber nur, wenn die Artikelnummer des Lieferanten bei einem deiner Artikel hinterlegt ist. Ändert der Lieferant seine Nummern, wird die Position sonst übersprungen und der Preis bleibt alt.

Solche Positionen sammelt der Reiter **„Artikelnummern“** in der Lieferantenansicht. Er erscheint nur, wenn es etwas zuzuordnen gibt; die Zahl am Reiter sagt, wie viele Nummern offen sind. Je Zeile stehen die Nummer und Bezeichnung des Lieferanten, der Preis (z. B. „12,34 € je 100 Stk“) und der neueste Beleg („RE-2026-100 vom 03.11.2026 · in 2 Belegen“). Es werden 25 Zeilen gezeigt, „Mehr laden“ holt die nächsten.

- **Zuordnen:** Findet das Programm einen passenden Artikel, steht rechts „Passt zu: … (bisher Nr. …)“. „Zuordnen“ übernimmt ihn.
- **Anderen Artikel wählen …** (ohne Vorschlag „Artikel wählen …“): öffnet die Artikelsuche wie unter **Vorlagen & Stammdaten → Artikel**; ein Klick auf eine Zeile ordnet diesen Artikel zu.
- **Ignorieren:** blendet die Nummer nach einer Rückfrage bei diesem Lieferanten dauerhaft aus, auch bei künftigen Belegen. Zurückholen lässt sie sich nicht.

Beim Zuordnen merkt sich das Programm die neue Nummer am Artikel und übernimmt den Preis aus dem neuesten Beleg. Die neue Nummer ersetzt die bisherige Nummer dieses Lieferanten beim Artikel; die alte bleibt im Preisverlauf sichtbar („Artikelnummer geändert, vorher …“). Ein Beleg aus einer E-Rechnung (ZUGFeRD/XRechnung) zählt nur, wenn die Datei selbst sagt, dass sie eine Rechnung, ein Angebot oder eine Auftragsbestätigung ist; eine Meldung nennt den neuen Preis. Künftige Belege mit dieser Nummer aktualisieren den Preis dann von selbst. Ältere Belege überschreiben keinen neueren Preis. Passt die Einheit nicht (Stückpreis bei einem Artikel in Kilogramm), bleibt der Preis unverändert, und die Meldung sagt das. Lässt sich die Nummer gar nicht zuordnen, bleibt die Zeile stehen und die Meldung sagt, warum, zum Beispiel dass ein anderer Artikel gewählt werden sollte. Die Liste zeigt nur Positionen aus Belegarten, die man sehen darf; wer gar keine Belege sehen darf, hat den Reiter nicht. Das (i) neben der Überschrift erklärt das an Ort und Stelle.

## Belege eines Lieferanten finden

In der Lieferantenansicht, Reiter „Dokumente“:
- „Intelligente Suche“ findet Belege nach Nummer, Referenznummer, Material oder Charge (z. B. S235JR), Betrag (z. B. 952,00) oder Datum (z. B. 25.9.2025).
- Die Auswahl daneben grenzt auf Angebote, Auftragsbestätigungen, Lieferscheine, Werkstoffzeugnisse, Rechnungen oder Gutschriften ein.
- „Dokumentenketten“ zeigt zusammengehörige Belege untereinander (Auftragsbestätigung → Lieferschein → Rechnung). Der Pfeil klappt die Artikelpositionen auf.
- „Einzeldokumente“ sind Belege ohne Kette, sortierbar nach Nummer, Datum, Betrag und Typ.

„Manuelle Prüfung erforderlich“ (rot) heißt: Das Auslesen war unsicher – bitte die Angaben prüfen. „Kein Projekt zugeordnet“ (gelb) heißt: Der Beleg ist noch keinem Projekt und keiner Kostenstelle zugeordnet.

## Beleg von Hand hochladen

In der Lieferantenansicht, Reiter „Dokumente“ → „Dokument hochladen“. Dasselbe Fenster kommt unter [Bestellungen](bestellungen.md#rechnung-zu-einer-bestellung-hochladen) bei „Rechnung hochladen“.

1. **Datei wählen** oder ins Fenster ziehen: PDF, XML, JPG oder PNG.
2. **Kurz warten.** Die KI liest die Angaben, E-Rechnungen liest das Programm selbst. Willst du nicht warten: „Angaben selbst eintragen“. Nach 90 Sekunden geht es von allein weiter. Ist die KI aus oder findet sie nichts, trägst du die Angaben von Hand ein, die Datei bleibt da.
3. **Vergleichen.** Links siehst du die Datei, rechts die Angaben. Bei einer XML steht links die Lesefassung (siehe „E-Rechnung vom Lieferanten“ unten). Was gelb umrandet ist, hat das Programm nicht erkannt. Stimmt ein Betrag nicht, trag den richtigen ein. Bei Rechnungen und Gutschriften steht der MwSt-Satz dabei, bei Auftragsbestätigungen und Lieferscheinen der Liefertermin.
4. **„Speichern“.** Vorher ist nichts gespeichert. Gespeichert wird genau das, was im Fenster steht, und auch ein späteres Auslesen ändert es nicht mehr.

Die Nummer ist Pflicht. Gibt es sie bei diesem Lieferanten schon, lehnt das Programm ab und deine Eingaben bleiben stehen. Die Genehmigung der Rechnung läuft wie bisher getrennt.

**„Bereits bezahlt“** ist nur angehakt, wenn das auf der Rechnung steht oder sie abgebucht wird. Mit Haken steht sie nicht in den offenen Posten, als Zahltag gilt das Rechnungsdatum (ohne Datum: heute). Hast du im Voraus bezahlt und es steht nicht darauf, setz den Haken selbst.

**Mehrere Rechnungen in einer PDF:** Du prüfst sie nacheinander, oben steht zum Beispiel „Rechnung 2 von 5“, links sind nur die Seiten dieser Rechnung. „Speichern & nächste“ führt weiter. „Überspringen“ speichert eine nicht, etwa weil es sie schon gibt. Machst du das Fenster vorher zu, bleiben die gespeicherten und das Programm sagt, wie viele fehlen.

## Lieferschein mit dem Handy scannen

In der Handy-App auf der Startseite „Dokumente scannen“ antippen und das Blatt fotografieren. Das Programm erkennt den Lieferanten und legt den Lieferschein dort ab. Steht der Lieferant schon fest, geht es auch über **Lieferanten → Lieferant antippen → Lieferscheine → „Scannen“**. Alles Weitere steht unter [Dokumente scannen](dokumente-scannen.md).

## E-Rechnung vom Lieferanten: Lesefassung und Original-XML

Manche Lieferanten schicken ihre Rechnung als E-Rechnung. Das ist eine XML-Datei, die für Programme gedacht ist und sich nicht wie ein PDF lesen lässt.

- **Nur XML, kein PDF:** Das Programm erzeugt aus der Datei ein PDF zum Ansehen und Drucken, die „Lesefassung“. Der Beleg trägt das Kennzeichen „E-Rechnung · Lesefassung“. Beträge und Positionen stammen direkt aus der Datei des Lieferanten. Maßgeblich bleibt die XML-Datei, sie wird unverändert aufbewahrt.
- **XML und PDF zusammen:** Beides wird ein Beleg mit dem Kennzeichen „E-Rechnung“. Angezeigt wird das PDF des Lieferanten, Rechnungsnummer, Beträge und Positionen kommen aus der XML-Datei.
- **Original-XML herunterladen:** Der Knopf mit dem Pfeil nach unten neben dem Kennzeichen lädt die XML-Datei herunter, zum Beispiel für den Steuerberater. Es gibt ihn an der Belegkarte im Reiter „Dokumente“, in einer Dokumentenkette unter der Zeile des Belegs, im Fenster „Dokument bearbeiten“ über dem PDF, unter **Finanzen & Controlling → Rechnungen → Eingangsrechnungen** und unter **Finanzen & Controlling → Offene Posten → Eingangsrechnungen**, jeweils bei der Rechnungsnummer.
- Das (i) neben dem Kennzeichen erklärt an Ort und Stelle, was eine Lesefassung ist.

Schickt der Lieferant zu einer Rechnung mit Lesefassung später noch ein PDF, zeigt das Programm dieses PDF an. Umgekehrt gilt dasselbe: Ist die Rechnung schon als PDF da und die XML-Datei kommt später, wird sie am vorhandenen Beleg abgelegt. Die schon erfassten Rechnungsdaten bleiben dabei unverändert, es entsteht kein zweiter Beleg.

Steht in der XML-Datei ein Skonto (zum Beispiel 2 % bei 7 Tagen), übernimmt das Programm es in die Rechnungsdaten.

## Beleg prüfen und korrigieren

In der Lieferantenansicht, Reiter „Dokumente“, auf den Stift oben rechts an einem Beleg klicken (oder auf die Nummer, in einer Kette auf die Zeile oder ihren Stift). Im Fenster „Dokument bearbeiten“ steht links das PDF, rechts jede Angabe genau einmal:
- **Oben:** Dokumenttyp, Nummer, Rechnungs- bzw. Dokumentdatum, bei Auftragsbestätigung und Lieferschein der Liefertermin, Bestell- und Referenznummer.
- **Betrag:** den Steuersatz wählen (19 %, 7 %, 0 %) und einen Betrag eintragen, wahlweise brutto oder netto. Den anderen Betrag und die MwSt rechnet das Programm und zeigt sie darunter. Stehen mehrere Steuersätze auf der Rechnung (z. B. eine Vignette mit 22 % und 19 %), „Gemischt“ wählen und Netto und Brutto von der Rechnung abschreiben.
- **Zahlung** (nur Rechnungen und Gutschriften): „Zahlbar in … Tagen“, das Datum dahinter rechnet das Programm ab dem Rechnungsdatum. Skonto in einer Zeile: Prozent und Tage, Betrag und letzter Tag stehen dahinter.
- **Bereits bezahlt:** Haken setzen, dann „Bezahlt am“ (vorbelegt mit heute) und die Zahlungsart wählen. Der gezahlte Betrag ist das Brutto, mit „Mit Skonto bezahlt“ abzüglich Skonto. Nur wenn wirklich etwas anderes überwiesen wurde, über „Betrag weicht ab“ den Betrag eintragen.
- **Zuordnung:** über „Projekt“ oder „Kostenstelle“ die Ziele wählen. Projekte stehen mit Nummer, Bauvorhaben und Kunde da, z. B. „2026/11/09600 – Handlauf Außenbereich (Mustermann)“. Ein Ziel bekommt 100 %, bei mehreren werden Prozent oder Euro eingetragen, das letzte bekommt den Rest. Bei Kostenstellen lassen sich die Kosten über mehrere Jahre verteilen. War die Rechnung nach Positionen aufgeteilt, steht das dort mit „Aufteilung bearbeiten“; mit „Nach Positionen …“ lässt sich jede Position einem Projekt zuordnen, auf Wunsch auch nach Menge auf mehrere. Wurde die Rechnung neu ausgelesen und ist nicht jede Position sicher wiedererkannt, steht hier ein gelber Hinweis. „Neu aufteilen“ öffnet das Fenster zum Zuordnen, nach dem Speichern ist der Hinweis weg. Änderst du vorher nur das Netto, bleiben die Aufteilung und der Hinweis, wie sie sind. Auch die Glocke führt dorthin.
- Bei Werkstoffzeugnissen steht statt Betrag und Zuordnung, welche Zeugnisse in der PDF stecken, siehe unten.

„Speichern“ sichert alle Angaben und die Zuordnung zusammen; eine Meldung bestätigt das. Was nicht angefasst wurde, bleibt genau so gespeichert, z. B. ein Zahlungsziel ohne Rechnungsdatum oder krumme Beträge. Wird eine bestehende Zuordnung ganz entfernt, steht das im Abschnitt, und beim Speichern fragt das Programm nach. Geht nur die Zuordnung schief, sagt eine Meldung das, die übrigen Angaben sind dann schon gespeichert. An der Karte steht die Zuordnung danach als „Fuhrpark 100 % · 29,51 €“.

Wurde die Rechnung beim Eingang als bezahlt markiert (Lieferant mit „Vorauskasse“, Lastschrift, Kreditkarte, PayPal o. Ä. oder Haken beim Import), steht unter „Bereits bezahlt“ der Hinweis „Beim Eingang als bezahlt markiert (Zahlungsart: …)“. Haken rausnehmen und speichern, dann steht die Rechnung wieder in den Offenen Posten. Das bleibt so, auch wenn die Rechnung später neu ausgelesen wird. Das (i) neben dem Haken erklärt das.

**Schon freigegebene Rechnung:** Nummer, Datum, Beträge und die übrigen Rechnungsdaten darf nur noch ändern, wer Rechnungen genehmigen darf. Bei allen anderen meldet das Programm beim Speichern „Diese Rechnung ist schon freigegeben. …“ und speichert nichts; die Eingaben bleiben stehen. Die Zuordnung zu Projekten und Kostenstellen und „Bereits bezahlt“ gehen weiterhin.

Es kann immer nur eine Person einen Beleg bearbeiten. Arbeitet gerade jemand daran, steht dort sein Name, und die Felder sind gesperrt.

## Werkstoffzeugnis: mehrere Zeugnisse in einer PDF

Schickt der Lieferant alle Zeugnisse in einer PDF, sucht die KI-Hilfe die Seiten zu jedem Zeugnis heraus. Die Original-PDF bleibt, wie sie ist. Im Fenster „Dokument bearbeiten“ steht je Zeugnis, auf welchen Seiten es liegt, welches Material darin steht und zu welcher Position auf Lieferschein und Rechnung es gehört. „Öffnen“ zeigt nur dieses eine Zeugnis.

- **Zuordnung:** Passt genau eine Position, ordnet das Programm selbst zu. Passen mehrere, steht dort „Vorschlag“: die richtige anhaken und „Zuordnung speichern“, oder „Keine davon“. Passt keine, steht dort „Noch keine passende Position gefunden“, dann hilft „Position auswählen“. Steht darüber schon etwas unter „Schon zugeordnet“, bleibt das in beiden Fällen dabei. „Keine davon“ lässt sich mit „Rückgängig“ zurücknehmen. Nur wenn du die Zeile vorher selbst zugeordnet hattest, geht das nicht, dann fragt das Programm nach.
- **Ändern:** „Position wechseln“ wählt eine andere Position, auch mehrere. „Entfernen“ löst die Zuordnung. „Automatisch zuordnen“ nimmt deine Auswahl zurück und lässt wieder das Programm suchen. Diese Änderungen werden sofort gespeichert.
- **„Aufteilung bearbeiten“:** wenn die Seiten nicht stimmen oder eine Seite zu keinem Zeugnis gehört. Links stehen die Teile, rechts die Seiten. Teil anklicken, dann die Seiten anklicken oder als „1-2,4“ eintragen. Ein Teil lässt sich erst löschen, wenn sein Material in einem anderen Teil steht. Ein Teil ohne Material lässt sich gleich löschen. Was du von Hand speicherst, überschreibt das Programm nicht mehr.
- **Speichern klappt gerade nicht**, z. B. weil jemand anderes inzwischen gespeichert hat oder das Zeugnis noch gelesen wird: Der Grund steht oben im Fenster, deine Eingaben bleiben stehen. Prüf sie und speichere noch einmal, oder wähl „Eingaben verwerfen“.
- **Das Zeugnis konnte nicht gelesen werden:** Die Glocke meldet es unter „Lieferanten“ als „Werkstoffzeugnisse prüfen“. „Zeugnis prüfen“ öffnet es direkt. Dort teilst du es über „Aufteilung bearbeiten“ von Hand auf und trägst das Material selbst ein.
- **„Material hinzufügen“:** trägt Material von Hand ein, auch bei alten Zeugnissen oder wenn beim Lesen etwas fehlt. Steht bei einem Zeugnis „Noch kein Material eingetragen“, kannst du trotzdem schon die Position auswählen. Das Zeugnis steht im Fenster daneben, so schreibst du die Werte einfach ab. Nur die Bezeichnung ist Pflicht. Mit Werkstoff, Abmessung und Charge findet das Programm die passende Position leichter. Was du selbst eingetragen hast, lässt sich über Stift und Papierkorb ändern und löschen, gelesenes Material nicht.
- **Fenster schließen:** Hast du an der Aufteilung oder am Material etwas geändert, fragt das Programm vor dem Schließen „Änderungen verwerfen?“.
- Fotos lassen sich nicht aufteilen, der Knopf ist dann gesperrt und nennt den Grund. Zeugnisse, die schon vor dieser Funktion da waren, bleiben ganz, dort gibt es den Knopf nicht.

Über die Position kommt das Zeugnis von selbst ins Projekt, siehe [Werkstoffzeugnisse im Projekt](projekte.md#werkstoffzeugnisse-im-projekt).

## Rechnung, Lieferschein und Auftragsbestätigung verbinden

Das Programm verbindet zusammengehörige Belege meist selbst. Fehlt eine Verbindung:
- Bei einem Einzeldokument „Zu Kette zuordnen“ wählen, oder in einer Kette „Dokument hinzufügen“.
- Im Fenster schlägt das Programm passende Belege mit Trefferquote vor. Den richtigen anklicken (mit „Vorschau“ prüfen) und „Gehört dazu“ wählen.

Lösen lässt sich eine falsche Verbindung unter **Projektmanagement → Bestellungen**.

## Lieferantenrechnung einem Projekt zuordnen

Im Fenster „Dokument bearbeiten“ (Stift am Beleg) im Abschnitt „Zuordnung“, siehe oben. Bei einer Gutschrift stehen die Beträge ohne Minus, das Programm zieht sie von den Kosten ab. Auch unter **Projektmanagement → Bestellungen** lassen sich Rechnungen und Gutschriften zuordnen; dort stehen Projekte ebenfalls mit Nummer und Kunde, auch beim Aufteilen nach Positionen. Rechnungen von Lieferanten mit „Standard-Kostenstelle“ ordnet das Programm selbst zu.

## Reklamation an einen Lieferanten

In der Lieferantenansicht, Reiter „Reklamationen“ → „Neue Reklamation“: Grund beschreiben, bei Bedarf den Lieferschein suchen und Fotos hinzufügen, dann „Reklamation speichern“. Meldet jemand am Handy beim [Wareneingang](wareneingang.md) einen Mangel, steht die Reklamation mit Lieferschein und Fotos schon hier. Mit „Per E-Mail melden“ gehen Beschreibung, Fotos und Lieferschein an den Lieferanten. Ist die Sache erledigt, „Abschließen“. Kam die Reklamation aus dem Wareneingang, klärst du sie besser dort mit „Mangel klären“ (siehe [Ware angekommen](wareneingang.md#im-büro-ansehen-und-klären)): Dann steht auch dabei, wie es ausgegangen ist. Löschen lässt sich so eine Reklamation nicht, sie bleibt als Nachweis stehen. Ist die Sache erledigt, schließt du sie ab. Eine Rechnung, die nur deshalb zurückgestellt war, wird auf beiden Wegen wieder frei.

## Beleg löschen

Löschen darf nur ein Admin: in der Lieferantenansicht, Reiter „Dokumente“, beim Drüberfahren über ein Einzeldokument der Papierkorb. Rechnungen und Gutschriften lassen sich wegen der Aufbewahrungspflicht nicht löschen. War ein Beleg falsch erkannt, zuerst den Typ auf „Sonstiges“ ändern.

## Wer sieht welche Belege?

Ein Admin legt unter **Einstellungen → Abteilungen & Rechte** je Abteilung fest, welche Belegarten ihre Mitarbeiter sehen dürfen („Sehen“) und welche sie in der Handy-App unter „Dokumente scannen“ fotografieren dürfen („Scannen“, siehe [Dokumente scannen](dokumente-scannen.md)). Admins sehen alles. Wer keinem Mitarbeiter zugeordnet ist, sieht keine Belege. Ohne das Recht für Rechnungen stehen die „Gesamtkosten“ eines Lieferanten auf 0.

Preise eines Lieferanten pflegt man beim Artikel (siehe [Artikel](artikel.md)). Neue Artikelnummern aus Belegen ordnet man im Reiter „Artikelnummern“ zu (siehe oben).
