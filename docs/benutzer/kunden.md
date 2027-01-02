# Kunden

Unter **Vorlagen & Stammdaten → Kunden** stehen alle Kunden des Betriebs. Jeder angemeldete Benutzer darf Kunden ansehen, anlegen und ändern. Ein grünes Zeichen „Kunde“ heißt: Es gibt mindestens ein Projekt. Ein gelbes „Anfrager“ heißt: bisher nur Anfragen, noch kein Projekt.

## Kunden suchen

In **Vorlagen & Stammdaten → Kunden** wird beim Tippen sofort gefiltert:

- „Freitext“ sucht in Name, Kundennummer, Straße, Ort, Telefon, Mobilnummer und E-Mail-Adresse. Auch alle Ansprechpartner werden gefunden: über Name, Aufgabe, Telefon, Handy und E-Mail-Adresse.
- „Kundennummer“ und „Ort“ grenzen gezielt ein.
- „Typ“: „Alle (Kunden & Anfrager)“, „Nur Kunden (mit Projekt)“ oder „Nur Anfrager (ohne Projekt)“.
- „Kundenart“: Privatkunden, Firmen oder öffentliche Auftraggeber.
- „Angaben für E-Rechnung fehlen“ (Häkchen unter den Feldern): zeigt nur Firmen ohne USt-IdNr. und öffentliche Auftraggeber ohne Leitweg-ID. So lassen sich fehlende Angaben nacheinander nachtragen.
- „Filter zurücksetzen“ leert alle Felder.

Die Kunden stehen als Karten nach Namen sortiert, 12 pro Seite („zurück“ / „Weiter“). Ein Klick auf eine Karte öffnet den Kunden. Jede Karte zeigt unter dem Ort die Kundenart („Privat“, „Firma“, „Öffentlich“); fehlt bei einer Firma die USt-IdNr. oder bei einem öffentlichen Auftraggeber die Leitweg-ID, steht daneben „USt-IdNr. fehlt“ bzw. „Leitweg-ID fehlt“.

**Nach dem Update:** Die Kundenart der bisherigen Kunden hat das Programm einmal anhand des Namens geschätzt (zum Beispiel „GmbH“ als Firma, „Stadt“ oder „Gemeinde“ als öffentlicher Auftraggeber, alles andere als Privatkunde). Am besten mit „Kundenart“ und „Angaben für E-Rechnung fehlen“ kurz durchgehen und falsch Eingeordnete im Kunden unter „Bearbeiten“ richtigstellen.

## Neuer Kunde

1. **Vorlagen & Stammdaten → Kunden** → „Neuer Kunde“.
2. Oben die **Kundenart** wählen: „Privatkunde“, „Firma“ oder „Öffentlicher Auftraggeber“ (Stadt, Gemeinde, Landkreis, Schule). Vorgewählt ist „Privatkunde“.
3. Den Namen eintragen. Das ist das einzige Pflichtfeld. Je nach Kundenart heißt das Feld „Kundenname“, „Firmenname“ oder „Name der Behörde / Einrichtung“.
4. Bei Bedarf „Anrede“ und „Geburtstag“ des Kunden selbst, Adresse, „Telefon“, „Mobiltelefon“ und „E-Mail-Adressen“ ausfüllen.
5. „Speichern“.

Personen beim Kunden trägst du danach in der Kundenakte im [Reiter „Ansprechpartner“](#ansprechpartner-eines-kunden) ein.

- **Kundenart:** Sie legt fest, welche Angaben das Programm braucht und was in die E-Rechnung kommt. Bei „Firma“ und „Öffentlicher Auftraggeber“ ist die Anrede beim Anlegen auf „Firma“ (im Brief „Sehr geehrte Damen und Herren“) vorbelegt und lässt sich ändern.
- **USt-IdNr.:** nur bei Firmen und öffentlichen Auftraggebern, freiwillig. Sie beginnt mit dem Länderkürzel, z. B. „DE123456789“ (bei deutschen Nummern genau 9 Ziffern). Leerzeichen und Kleinbuchstaben sind egal, das Programm schreibt sie zusammen und groß. Die Nummer kommt in die E-Rechnung. Du brauchst sie bei Kunden im EU-Ausland und bei Bauleistungen an Baubetriebe: Ohne sie lässt sich [§ 13b im Dokument](rechnungen.md#bauleistung-an-baubetrieb--13b) nicht einschalten.
- **Leitweg-ID:** nur bei öffentlichen Auftraggebern, freiwillig, aber meist nötig: Ohne sie lehnt das Rechnungsportal der Behörde die E-Rechnung in der Regel ab. Sie steht im Auftrag oder in der Bestellung der Behörde, z. B. „04011000-1234512345-06“. Das Programm prüft Aufbau und Prüfziffer am Ende schon beim Verlassen des Feldes; stimmt sie nicht, steht die Meldung direkt darunter und gespeichert wird erst mit richtiger Leitweg-ID. Wechselt man auf „Privatkunde“, werden USt-IdNr. und Leitweg-ID nicht gespeichert, bei „Firma“ die Leitweg-ID nicht. Bereits verschickte Rechnungen ändern sich nicht.
- **Kundennummer:** Mit dem Häkchen „Automatisch“ vergibt das Programm die nächste freie Nummer beim Speichern. Ohne Häkchen eine eigene Nummer eintragen; doppelte Nummern lehnt das Programm ab.
- **Adresse:** Ab drei Buchstaben im Feld „Straße“ schlägt das Programm Adressen vor. Passt keiner, die Adresse einfach von Hand eintragen.
- **Telefon:** Ist das Feld leer, schlägt das Programm die Vorwahl zum Ort vor.
- **Anrede:** für die Begrüßung in Dokumenten und E-Mails, solange kein Hauptansprechpartner eingetragen ist.
- **Skonto:** nur sichtbar, wenn es im Betrieb eingeschaltet ist, siehe [Skonto beim Kunden](#skonto-beim-kunden).
- **Geburtstag:** freiwillig, der des Kunden selbst. Ansprechpartner haben ihren eigenen. Ein Tag in der Zukunft lässt sich nicht wählen. Der Geburtstag erscheint im [Kalender](kalender.md) am PC und in der Handy-App, nur mit Tag und Monat, ohne Alter. Wer ihn dort sieht, legt ein Admin unter **Einstellungen → Kalender** fest.
- **E-Mail:** Mit „Hinzufügen“ bis zu fünf Adressen. Ältere E-Mails von diesen Adressen ordnet das Programm danach selbst den Projekten und Anfragen des Kunden zu.

Einen neuen Kunden kann man auch direkt beim Anlegen eines Projekts oder einer Anfrage erfassen („Neuer Kunde“). Kundenart, USt-IdNr. und Leitweg-ID gibt es dort genauso.

## Doppelte Kunden vermeiden

Schon beim Tippen prüft das Programm, ob es den Kunden vielleicht schon gibt (gleiche E-Mail, gleiche Telefon- oder Mobilnummer, gleicher Name mit gleicher PLZ oder Straße). Ein roter oder gelber Hinweis im Formular nennt die Treffer.

Beim Speichern erscheint dann „Möglicher Doppel-Eintrag“:
- „Trotzdem speichern“, wenn es wirklich ein anderer Kunde ist.
- „Diesen verwenden“, wenn der Kunde schon da ist. Dann wird nichts angelegt; den vorhandenen Kunden in der Liste suchen und öffnen.
- „Abbrechen“ führt zurück ins Formular.

## Kundendaten ändern

In **Vorlagen & Stammdaten → Kunden** den Kunden öffnen und oben rechts auf „Bearbeiten“ klicken. Daten ändern und „Speichern“ klicken. Auch die Kundenart lässt sich hier ändern. Auch die Kundennummer lässt sich hier ändern; sie muss eindeutig bleiben.

## Skonto beim Kunden

Das Feld „Skonto“ steht beim Anlegen und unter „Bearbeiten“ neben dem Zahlungsziel. Was dort geht, stellt ein Admin unter [Nummern & Belege → Skonto](einstellungen.md#skonto-für-kunden-einstellen) ein:

- **Je Kunde einstellbar:** „Wie in den Einstellungen“, „Eigenes Skonto“ (Prozent und Tage eintragen) oder „Kein Skonto“ wählen und „Speichern“.
- **Für alle Kunden gleich:** Der Wert steht mit einem Schloss da und lässt sich hier nicht ändern.
- **Kein Skonto:** Das Feld fehlt ganz.

In der Kundenansicht steht das geltende Skonto bei den Kontaktdaten, zum Beispiel „2 % in 10 Tagen“. Der Wert kommt in neue Angebote für diesen Kunden und von dort in Auftragsbestätigung und Rechnung. Eine Rechnung ohne Angebot bekommt ihn direkt. Bestehende Dokumente ändern sich nicht.

## Kunden löschen

Einen Kunden löschen geht nicht. Einzige Ausnahme: Hängt ein Kunde nur an einer einzigen Anfrage und hat keine Projekte, wird er beim Löschen dieser Anfrage mitgelöscht – die Rückfrage beim Löschen der Anfrage weist darauf hin.

## Was zeigt die Kundenansicht?

Ein Klick auf einen Kunden unter **Vorlagen & Stammdaten → Kunden** öffnet seine Ansicht. Oben stehen Name, Kundennummer, Kundenart, Adresse sowie „Gesamtumsatz (brutto)“ (alle Projekte zusammen, mit Umsatzsteuer) und „Ergebnis“. Das Ergebnis rechnet ohne Umsatzsteuer: Nettopreise minus gebuchte Stunden mal Stundensatz minus Material, genauso wie [im Projekt](projekte.md#was-zeigt-ein-projekt). Es wird deshalb nicht vom Bruttoumsatz daneben abgezogen.

Darunter die Reiter, jeweils mit Anzahl:
- **E-Mails:** alle E-Mails, die Projekten oder Anfragen des Kunden zugeordnet sind, mit Suche und Filter „Eingang“/„Ausgang“. Antworten sind zu einem Verlauf zusammengefasst; der Verlauf mit der neuesten Nachricht steht oben. Angezeigt werden zuerst 25 Verläufe, „Mehr laden“ holt die nächsten 25 (darunter steht z. B. „25 von 140 angezeigt“). Suche und Filter durchsuchen alle E-Mails, nicht nur die angezeigten; die Suche sucht in Absender, Empfänger, Betreff, Anhangnamen und Text. E-Mails, die noch keinem Projekt und keiner Anfrage zugeordnet sind, stehen hier nicht; die stehen im E-Mail-Center. Neue E-Mails und Antworten schreibt man im Projekt oder in der Anfrage. Das (i) neben dem Filter erklärt das in der Akte.
- **Ansprechpartner:** die Personen beim Kunden (siehe unten). Bei gesperrten Kunden fehlt der Reiter.
- **Anrufe:** nur mit dem Recht „Anrufe & Anrufbeantworter“ (siehe unten).
- **Projekte:** mit „Bezahlt“ / „Offen“ und „Beendet“. Klick öffnet das Projekt.
- **Anfragen:** Klick öffnet die Anfrage.
- **Dokumente:** alle Angebote, Auftragsbestätigungen, Rechnungen, Stornos und Mahnungen des Kunden, die neuesten oben. Stornierte Rechnungen tragen „storniert“. Ein Klick öffnet das zugehörige Projekt bzw. die Anfrage.
- **Notizen:** eigene Notizen zum Kunden.

Rechts stehen die „Kontaktdaten“ (darunter der Hauptansprechpartner und der Geburtstag des Kunden, z. B. „17.12.“; bei Firmen die USt-IdNr., bei öffentlichen Auftraggebern die Leitweg-ID, fehlt sie, steht dort „Nicht eingetragen“) und unter „Standort“ eine Karte mit der Adresse. Ein Klick auf eine E-Mail-Adresse öffnet das E-Mail-Programm des Rechners, nicht das E-Mail-Center.

## Ansprechpartner eines Kunden

Ein Kunde kann mehrere Ansprechpartner haben, z. B. „Max Mustermann, Bauleitung“ und „Erika Musterfrau, Einkauf“. In der Kundenansicht, Reiter „Ansprechpartner“:

- „Ansprechpartner hinzufügen“ öffnet das Formular: Anrede, Vorname, „Nachname“ (Pflicht), „Aufgabe“, Telefon, Handy, E-Mail, „Geburtstag“ (freiwillig, erscheint im Kalender ohne Alter) und Notiz. Hat der Kunde eine eigene E-Mail-Endung, reicht bei der E-Mail der Teil vor dem @.
- Einer ist der „Hauptansprechpartner“. Sein Name und seine Anrede stehen auf neuen Dokumenten und in E-Mails. Der erste Eintrag wird es von selbst; bei den anderen steht „Als Hauptansprechpartner festlegen“.
- Hat der Hauptansprechpartner keine Anrede, beginnen Briefe und E-Mails mit „Sehr geehrte Damen und Herren“.
- Der Stift öffnet das Formular zum Ändern, der Papierkorb löscht nach einer Rückfrage. Löschst du den Hauptansprechpartner, rückt niemand nach: Neue Dokumente und E-Mails nehmen dann den Kundennamen, bis du jemanden festlegst.
- Beim Verschicken von E-Mails lässt sich eine andere Person wählen, siehe [E-Mail-Center](email-center.md#ansprechpartner-beim-kunden-wählen).

Was im Hintergrund passiert: Ruft jemand von einer hier eingetragenen Nummer an, zeigt das Anruf-Fenster den Kunden und den Namen der Person. Ist das FRITZ!Box-Telefonbuch eingeschaltet, stehen die Personen dort ebenfalls. E-Mails von ihren Adressen ordnet das Programm dem Kunden zu. Fertige Dokumente ändern sich nicht.

**Nach dem Update:** Was früher beim Kunden im Feld „Ansprechpartner“ stand, steht jetzt mit Anrede und Geburtstag im Reiter „Ansprechpartner“, der ganze Name im Feld „Nachname“.

## Notizen zum Kunden

In der Kundenansicht Reiter „Notizen“ → „Neue Notiz“, Text eingeben, „Speichern“. Jede Notiz zeigt Datum und Uhrzeit. Zum Löschen mit der Maus über die Notiz fahren und auf den Mülleimer klicken. Nachträglich ändern lässt sich eine Notiz nicht – stattdessen löschen und neu schreiben.

## Anrufe eines Kunden

Wer das Recht „Anrufe & Anrufbeantworter“ hat (vergibt ein Admin je Abteilung unter **Einstellungen → Abteilungen & Rechte**), sieht in der Kundenansicht den Reiter „Anrufe“: angenommene, verpasste und ausgehende Anrufe sowie Nachrichten auf dem Anrufbeantworter, die sich direkt abspielen lassen, die neuesten zuerst. Angezeigt werden zuerst 50 Anrufe und 50 Nachrichten, „Mehr laden“ holt die nächsten (darunter steht z. B. „50 von 140 Anrufen“). Über „…“ lässt sich ein Anruf einem anderen Kontakt zuordnen.

Ein Link der Form `/kunden?kundeId=7&anruf=90` (z. B. per E-Mail an einen Kollegen geschickt) öffnet die Kundenansicht gleich im Reiter „Anrufe“ und hinterlegt diesen Anruf rosa. Ist er älter und steht nicht unter den ersten 50, holt das Programm ihn dazu und zeigt ihn ganz oben. Gehört der Anruf inzwischen zu einem anderen Kontakt, zeigt der Reiter einfach die Anrufe dieses Kunden. Wechselt man den Reiter, fällt die Hervorhebung weg. Die Glocke selbst führt weiterhin in die Anrufliste unter **Kommunikation → Anrufe**.

Nummern, die beim Zuordnen eines Anrufs gemerkt wurden, stehen bei den Kontaktdaten unter „Weitere Rufnummern“. Entfernen darf sie nur, wer das Telefon-Recht hat.
