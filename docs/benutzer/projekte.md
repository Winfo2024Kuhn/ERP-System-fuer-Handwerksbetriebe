# Projekte

Unter **Projektmanagement → Projekte** stehen alle Aufträge des Betriebs. Die Seite öffnet sich auch direkt nach der Anmeldung. Jeder angemeldete Benutzer darf Projekte ansehen, anlegen und ändern. Rechnungen zu einem Projekt beschreibt [Rechnungen schreiben und stornieren](rechnungen.md).

## Projekte finden

In **Projektmanagement → Projekte** wird beim Tippen sofort gefiltert:

- „Freitext“ sucht in Bauvorhaben, Kundenname, Kundennummer und Auftragsnummer.
- „Kunde“ sucht nur im Kundennamen.
- „Status“: „Alle“, „In Arbeit“ oder „Beendet“.
- „Jahr“: das Jahr, in dem das Projekt angelegt wurde.
- „Filter zurücksetzen“ leert alle Felder.

Die Projekte stehen als Karten, 12 pro Seite („zurück“ / „Weiter“). Jede Karte zeigt „Bezahlt“ (grün) oder „Offen“ (gelb), bei abgeschlossenen Projekten zusätzlich „Beendet“, dazu Bauvorhaben, Kunde, Auftragsnummer, Anlagedatum und Auftragssumme brutto. Wurde ein Angebot oder eine Auftragsbestätigung digital verschickt, steht dort auch „… angenommen“, „… wartet auf Kunde“ oder „… – Link abgelaufen“. Ein Klick auf die Karte öffnet das Projekt.

„Offen“ heißt nur: noch nicht vollständig bezahlt – auch ein Projekt ganz ohne Rechnung ist „Offen“.

## Liste der laufenden Projekte drucken

In **Projektmanagement → Projekte** öffnet „Liste: Projekte in Arbeit“ ein PDF mit allen Projekten, die nicht beendet sind: Auftragsnummer, Kunde, Bauvorhaben, Anlagedatum, Betrag und Gesamtsumme. Die Filter der Seite gelten für diese Liste nicht. Das PDF lässt sich herunterladen oder in einem neuen Tab öffnen.

## Neues Projekt

1. **Projektmanagement → Projekte** → „Neues Projekt“.
2. Im Fenster „Neues Projekt“ entweder eine Anfrage übernehmen (Reiter „Von Anfrage übernehmen“, siehe unten) oder „Ohne Anfrage“ wählen.
3. Ausfüllen:
   - **Kunde:** „Kunde auswählen“, im Suchfenster den Kunden suchen oder mit „Neuer Kunde“ gleich neu erfassen.
   - **Bauvorhaben**, z. B. „Neubau Einfamilienhaus“.
   - **Auftragsnummer:** wird vorgeschlagen (siehe nächster Abschnitt).
   - **Projektart:** „Pauschalpreis“, „Regie“, „Internes Projekt“ oder „Garantie“.
   - **Produktkategorien:** mit „Kategorie hinzufügen“ die Gewerke wählen und je eine Menge eintragen.
   - **E-Mail-Adressen:** die Adressen des Kunden sind schon dabei; weitere (z. B. Statiker) lassen sich ergänzen.
   - **Projektadresse:** mit „Kundenadresse übernehmen“ oder von Hand.
4. „Projekt speichern“.

Kunde, Bauvorhaben und Auftragsnummer sind Pflicht. Die Auftragssumme wird nicht eingegeben – das Programm rechnet sie selbst:

- Solange noch keine Schlussrechnung (oder einfache Rechnung) gestellt ist, gilt der höhere Betrag aus Angebot, Auftragsbestätigung und Nachtragsangeboten oder aus den bisherigen Rechnungen. Eine Abschlagsrechnung senkt die Auftragssumme also nicht.
- Ist die Schlussrechnung bzw. eine einfache Rechnung gestellt (gebucht oder verschickt) oder hast du das Projekt selbst beendet, gilt die Summe aller Rechnungen – auch wenn am Ende mehr oder weniger gemacht wurde als angeboten.
- Das gilt je Auftrag: Hat ein Projekt ein Nachtragsangebot mit eigenem Auftrag, braucht auch dieser eine eigene Schlussrechnung – oder du beendest das Projekt selbst. Eine Rechnung, die nicht aus Angebot oder Auftragsbestätigung entstanden ist (etwa eine kleine Materialrechnung nebenher), zählt bei der Summe mit, schließt den Auftrag aber nicht ab. Dasselbe gilt für nachträglich erfasste Rechnungen aus einem anderen Programm.
- Ohne Angebot und Auftragsbestätigung, etwa bei einer Reparatur, ist die Auftragssumme die Summe der Rechnungen.

## Wie entsteht die Auftragsnummer?

Beim Anlegen eines Projekts unter **Projektmanagement → Projekte** schlägt das Programm die Auftragsnummer vor: Jahr und Monat, dann eine fünfstellige Zahl. Ist ein Kunde gewählt, enthält die Zahl eine Kundennummer für das Jahr und zählt die Aufträge dieses Kunden im Jahr mit. Ein Satz unter dem Feld erklärt die Nummer, z. B. dass es der zweite Auftrag des Kunden in diesem Jahr ist.

Die laufende Zahl lässt sich ändern. Mit „Auftragsnummer manuell vergeben“ lassen sich auch Jahr und Monat ändern. Eine Nummer, die schon vergeben ist, lehnt das Programm ab.

Der Admin kann für die Auftragsnummer ein anderes Muster einstellen, siehe [Nummern für Belege festlegen](einstellungen.md#nummern-für-belege-festlegen). Dann zeigt das Fenster „Neues Projekt“ die voraussichtliche Nummer nur an, und das Programm vergibt sie beim Speichern. Steckt der Kunde in der Nummer, wähl ihn zuerst aus. Mit „Auftragsnummer manuell vergeben“ trägst du eine beliebige eigene Nummer ein. Bestehende Projekte behalten ihre Nummer.

## Projekt aus einer Anfrage übernehmen

1. **Projektmanagement → Projekte** → „Neues Projekt“, Reiter „Von Anfrage übernehmen“.
2. Die Anfrage suchen (Bauvorhaben, Kunde, Kundennummer, Ort, E-Mail) und anklicken. Angezeigt werden nur Anfragen, aus denen noch kein Projekt wurde.
3. Kunde, Bauvorhaben, Adresse und Produktkategorien sind vorausgefüllt. Auftragsnummer und Projektart prüfen, dann „Projekt speichern“.

Das Projekt übernimmt aus der Anfrage die Beschreibung, Dateien, E-Mails, Tagebuch-Einträge mit Bildern (private bleiben privat), Angebote und Auftragsbestätigungen sowie die Termine. Danach ist die Anfrage nicht mehr unter Anfragen zu finden. Klappt die Übernahme nicht, zeigt das Fenster den Grund, und die Anfrage bleibt unverändert bestehen.

Nimmt ein Kunde ein Angebot digital an, legt das Programm das Projekt selbst an (siehe [Anfragen](anfragen.md)).

## Was zeigt ein Projekt?

Ein geöffnetes Projekt unter **Projektmanagement → Projekte** zeigt oben Bauvorhaben, „Bezahlt“ oder „Offen“, Kunde, Adresse und Auftragsnummer sowie die Knöpfe „Bearbeiten“, „Baustellenblatt“ und „mit Anfrage zusammenführen“. Daneben stehen:

- **„Brutto“** und **„Netto“**: die Auftragssumme mit und ohne Umsatzsteuer. Ohne Umsatzsteuer (Kleinunternehmer oder Bauleistung nach § 13b) steht dort nur **„Preis“**.
- **„Arbeitskosten“**: gebuchte Stunden mal Stundensatz der Tätigkeit.
- **„Material“**: von Hand erfasste Materialkosten, Ware aus dem eigenen Lager und zugeordnete Lieferantenrechnungen. Bestellte Ware zählt erst mit der Rechnung, damit nichts doppelt drinsteht.
- **„Skonto & Nachlässe“**: nur, wenn der Kunde bei der Zahlung etwas abgezogen hat, netto.
- **„Ergebnis“**: Netto minus Arbeitskosten, Material sowie Skonto und Nachlässe. Es zeigt, ob sich der Auftrag mit deinem Stundensatz gerechnet hat. Steuern sind nicht abgezogen. Dieselbe Rechnung steckt in der [Kundenakte](kunden.md#was-zeigt-die-kundenansicht) und in der [Erfolgsanalyse](erfolgsanalyse.md) unter „Top 10 Kunden“. Das „i“ daneben erklärt das auch im Programm.

Wer keine Rechnungen sehen darf, sieht bei „Material“ und „Ergebnis“ „nicht sichtbar“. Steht dort „–“, konnten die Zahlen nicht geladen werden; dann die Seite neu laden.

Darunter die Reiter „Zeiten“, „Material“, „Wareneingang“, „E-Mails“, „Geschäftsdokumente“, „Dateien“, „Beschreibung“ und „Tagebuch“. Rechts stehen unter „Projektdaten“ Kunde, Kundennummer, Ansprechpartner, Auftragsnummer, Anlagedatum, Kunden-E-Mails, Kategorien und die Projektadresse mit Karte.

## Arbeitszeiten im Projekt ansehen

Im Projekt (**Projektmanagement → Projekte**) zeigt der Reiter „Zeiten“ alle gebuchten Stunden, sortiert nach Produktkategorie, Tätigkeit und Mitarbeiter, jeweils in Stunden und Euro. Hier wird nur angezeigt. Gebucht wird in der Handy-App oder im Büro unter **Zeiterfassung → Kalender** (siehe [Zeiterfassung](zeiterfassung.md)).

## Materialkosten im Projekt erfassen

Im Projekt (**Projektmanagement → Projekte**) Reiter „Material“:

- **„Kosten erfassen“**: Fenster „Materialkosten erfassen“ mit „Beschreibung“ (z. B. Kleinmaterial), „Rechnungsnummer (Optional)“, „Betrag (€)“ und „Lieferant (Optional)“, dann „Speichern“.
- **„Artikel aus Lager“**: Artikel aus der Artikelliste suchen, ankreuzen, Menge eintragen und mit „Abschließen“ übernehmen. Stückware nur in ganzen Stück. Einen Lagerbestand führt das Programm nicht – es geht nur um die Kosten.

Einträge in beiden Listen lassen sich über den Papierkorb am Zeilenende („Aus dem Projekt entfernen“) wieder entfernen.

Lieferantenrechnungen, die dem Projekt zugeordnet sind, stehen im Reiter „Geschäftsdokumente“ und zählen ebenfalls zum Material.

## Wareneingang im Projekt

Der Reiter „Wareneingang“ zeigt, welche Ware für dieses Projekt kam, wer sie geprüft hat und was dabei herauskam. Das ist auch der Nachweis für den Prüfer nach EN 1090, direkt am Bildschirm. Eine Lieferung erscheint, sobald ihre Rechnung dem Projekt zugeordnet ist. Ansehen kann sie, wer Lieferscheine sehen darf. Mehr dazu unter [Ware angekommen](wareneingang.md#nachweis-für-den-prüfer-en-1090).

## E-Mails, Dokumente und Dateien im Projekt

- **„E-Mails“:** alle E-Mails zu diesem Projekt, mit Suche und Filter „Alle“ / „Eingang“ / „Ausgang“. Antworten sind zu einem Verlauf zusammengefasst; der Verlauf mit der neuesten Nachricht steht oben. Angezeigt werden zuerst 25 Verläufe, „Mehr laden“ holt die nächsten 25 (darunter steht z. B. „25 von 140 angezeigt“). Suche und Filter durchsuchen alle E-Mails, nicht nur die angezeigten; die Suche sucht in Absender, Empfänger, Betreff, Anhangnamen und Text. Ein Klick (oder Tab und Enter) öffnet den ganzen Verlauf, Escape schließt ihn wieder. Bild- und PDF-Anhänge öffnen eine Vorschau darüber; dort schließt Escape nur die Vorschau. „Neue E-Mail“ schreibt eine E-Mail, die gleich beim Projekt abgelegt wird; geöffnete E-Mails lassen sich beantworten. „Antworten“ im geöffneten Verlauf zeigt oben „Antwort“ mit dem Betreff. Der Pfeil links oben oder „Zurück zum Verlauf“ unten führen zurück zum Verlauf, die angefangene Antwort bleibt als Entwurf gespeichert; das X schließt den ganzen Verlauf. Einen Entwurf im Verlauf löscht der Papierkorb daneben; „Rückgängig“ in der Meldung holt ihn einige Sekunden lang zurück. Mehr dazu in [E-Mail-Center](email-center.md).
- **„Geschäftsdokumente“:** Angebote, Auftragsbestätigungen und Rechnungen. „Neues Dokument“ legt ein neues an (siehe [Rechnungen schreiben und stornieren](rechnungen.md)). Darunter stehen die zugeordneten Lieferantenrechnungen.
- **„Dateien“:** Ordner „Bilder“, „Geschäftsdokumente“, „Planungsdokumente“, „Kalkulationsdokumente“, „Zertifizierungsunterlagen“ (z. B. EN 1090, Werkstoffzeugnisse), „Eingangsrechnungen“ und „Diverse Dokumente“. Dateien in einen geöffneten Ordner ziehen oder „durchsuchen“ wählen. Beim Drüberfahren über eine Datei (oder mit der Tab-Taste) erscheinen „Öffnen“, „Herunterladen“ und „Löschen“, bei Excel, HiCAD und Tenado auch „Frühere Stände“.

### Werkstoffzeugnisse im Projekt

Im Ordner „Zertifizierungsunterlagen“ stehen über den hochgeladenen Dateien alle Werkstoffzeugnisse des Projekts. Hochladen musst du sie nicht: Ist eine Rechnung oder eine einzelne Position auf das Projekt gebucht, erscheint das passende Zeugnis von selbst, auch wenn es erst später kommt. Den Bereich sieht nur, wer Werkstoffzeugnisse sehen darf.

- **Ansehen:** Jede Zeile ist ein Material mit Werkstoff, Charge, Abmessung, Art, Lieferant, Lieferschein und Rechnung. Ein Klick öffnet das Zeugnis. Bei mehr als 50 Zeugnissen holt „Mehr laden“ die nächsten.
- **„Alle als PDF“:** lädt alle Zeugnisse des Projekts als eine Datei herunter, z. B. für den Prüfer.
- **„Zeugnis hinzufügen“:** für Lagerware und Reststücke. Such nach Charge, Werkstoff, Abmessung oder Lieferant (ab zwei Zeichen). Was schon im Projekt ist, ist gekennzeichnet. In der Liste steht danach „von Hand hinzugefügt“ mit Name und Datum. „Entfernen“ am Zeilenende nimmt das Zeugnis wieder aus dem Projekt, die Datei selbst bleibt.
- **„3 Zeugnisse warten auf deine Zuordnung“:** Klick auf „Zuordnen“. Bei jedem Zeugnis steht, was fehlt. „Vorschlag“: Hak die richtige Position an und wähl „Zuordnung speichern“. „Noch keine passende Position gefunden“: Such sie über „Position auswählen“ heraus, oder wähl „Gehört zu keiner Position“. „Auf der Rechnung fehlt noch die passende Position“: Auf dem Lieferschein ist sie schon gefunden und bleibt zugeordnet. Hak über „Position auswählen“ die Position der Rechnung dazu an.
- **„Kein Zeugnis“:** zeigt die Positionen des Projekts, zu denen es noch kein Zeugnis gibt. Das ist nur eine Übersicht. Ob du ein Zeugnis brauchst, entscheidest du. Die Übersicht sieht nur, wer Rechnungen sehen darf.

Wurde eine Rechnung des Projekts neu ausgelesen und das Programm hat nicht jede Position sicher wiedererkannt, steht über der Liste ein gelber Hinweis. Bis du sie neu aufteilst, können hier Zeugnisse fehlen oder zu viele stehen. Das geht im Reiter „Geschäftsdokumente“ unter „Eingangsrechnungen“ mit „Bearbeiten“, siehe [Rechnung zuordnen](bestellungen.md#rechnung-einem-projekt-oder-einer-kostenstelle-zuordnen).

Ist eine Rechnung nach Prozent oder Betrag aufgeteilt, erscheinen in jedem beteiligten Projekt alle Zeugnisse der Lieferung. Genau wird es, wenn du die Rechnung nach Positionen aufteilst, siehe [Rechnung zuordnen](bestellungen.md#rechnung-einem-projekt-oder-einer-kostenstelle-zuordnen).

### Frühere Stände von Excel-, HiCAD- und Tenado-Dateien

Für Dateien, die im freigegebenen Ordner weiterbearbeitet werden (`.xls`, `.xlsx`, `.xlsm`, `.sza`, `.tcd`), hebt das Programm auf Wunsch die fünf letzten Stände auf. PDFs und Bilder haben keine Stände.

- **Einschalten:** Beim Hochladen in „Planungsdokumente“ fragt das Programm „Frühere Stände aufheben?“ und nennt den Speicherbedarf. „Stände aufheben“ schaltet es für alle passenden Dateien ein, „Ohne Stände hochladen“ lässt es aus, „Abbrechen“ lädt nichts hoch. Später geht es an jeder passenden Datei über „Frühere Stände“ → „Stände aufheben“. Eingeschaltet steht „Stände an“ auf der Datei.
- **Neuer Stand:** Wird die Datei in Excel, HiCAD oder Tenado mit geändertem Inhalt gespeichert und danach rund 10 Minuten nicht mehr neu gespeichert, kommt von selbst ein Stand dazu. Der aktuelle zählt mit, der älteste fällt beim sechsten weg. Wer geändert hat, ist nicht zu sehen. Konnte der letzte Stand nicht gespeichert werden (zu wenig Speicherplatz frei oder die Datei ließ sich nicht lesen), steht das oben in „Frühere Stände“.
- **Zurückholen:** „Frühere Stände“ öffnen und beim gewünschten Stand „Herunterladen“ oder „Wiederherstellen“ wählen. Schließ die Datei vor dem Wiederherstellen überall in Excel, HiCAD oder Tenado. Sonst können deine Änderungen verloren gehen oder den Stand wieder überschreiben. Der jetzige Inhalt wird vorher als Stand gesichert.
- **Ausschalten:** „Keine Stände mehr aufheben“ löscht alle aufgehobenen Stände, das geht nicht rückgängig. Die Datei selbst bleibt. Wird die Datei im Programm gelöscht, verschwinden auch ihre Stände.
- **Speicher:** Jeder Stand ist eine ganze Datei, zusammen also bis zu fünfmal so viel Speicher zusätzlich.

## Beschreibung und Tagebuch

Im Projekt (**Projektmanagement → Projekte**):

- **„Beschreibung“:** freier Text zum Projekt, mit „Speichern“ sichern.
- **„Tagebuch“:** „Neuer Eintrag“ schreibt eine Notiz. „In mobiler App anzeigen“ (voreingestellt) zeigt sie auch auf den Handys der Mitarbeiter, „Nur für mich sichtbar“ macht sie privat. Mit „Bild hinzufügen“ hängen Fotos an einem Eintrag. Einträge lassen sich über Stift und Papierkorb ändern und löschen.

Für das Tagebuch muss der eigene Benutzer einem Mitarbeiter zugeordnet sein; das erledigt ein Admin unter „Benutzer verwalten“ (siehe [Einstellungen](einstellungen.md)).

## Baustellenblatt drucken

Im Projekt (**Projektmanagement → Projekte**) oben auf „Baustellenblatt“ klicken. In einem neuen Tab öffnet sich ein PDF zum Ausdrucken: oben Bauvorhaben, Auftragsnummer, Kunde, Adresse, Kundennummer und das heutige Datum, darunter feines Karopapier für Skizzen, Maße und Notizen von Hand auf der Baustelle. Gespeichert wird dabei nichts. Blockt der Browser den neuen Tab, Pop-ups für das Programm erlauben und noch einmal klicken.

## Projekt bearbeiten

Im Projekt (**Projektmanagement → Projekte**) oben auf „Bearbeiten“ klicken. Im Fenster „Projekt bearbeiten“ lassen sich Kunde, Bauvorhaben, Auftragsnummer, Projektart, Kategorien, E-Mail-Adressen und Adresse ändern, dann „Änderungen speichern“. Eine Kategorie, auf die schon Arbeitszeiten gebucht sind, lässt sich nicht entfernen, nur gegen eine andere tauschen.

## Projekt beenden oder wieder öffnen

- Auf der Karte in **Projektmanagement → Projekte** das Kästchen „Beendet“ anklicken – oder im Fenster „Projekt bearbeiten“ das Häkchen „Projekt beendet“ setzen. Zum Wiederöffnen das Häkchen entfernen. Es gibt keine Rückfrage.
- Ist ein Projekt komplett bezahlt, setzt das Programm „Beendet“ von selbst. Hat jemand das Häkchen bei einem Projekt einmal von Hand gesetzt oder entfernt, fasst das Programm es dort nicht mehr an.

Beendete Projekte sind auf der Karte ausgegraut, fehlen in „Liste: Projekte in Arbeit“ und lassen sich bei neuen Zeitbuchungen nicht mehr auswählen.

## Projekt mit einer Anfrage zusammenführen

Hat jemand ein Projekt ohne Anfrage angelegt, obwohl es eine passende Anfrage gibt: Im Projekt (**Projektmanagement → Projekte**) „mit Anfrage zusammenführen“ wählen, die Anfrage desselben Kunden aussuchen und mit „Zusammenführen und Anfrage löschen“ bestätigen. Dateien, Geschäftsdokumente, Beschreibung, Tagebuch und E-Mails wandern ins Projekt, danach verschwindet die Anfrage. Das geht nur, solange das Projekt selbst noch kein Angebot, keine Auftragsbestätigung und keine Rechnung hat.

## Projekt löschen

Ein Projekt lässt sich nicht löschen. Wird ein Projekt nicht mehr gebraucht, das Häkchen „Beendet“ setzen.
