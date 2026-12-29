# Anfragen

Unter **Projektmanagement → Anfragen** stehen alle Kundenanfragen, aus denen noch kein Auftrag geworden ist. Hier wird das Angebot geschrieben. Wird der Auftrag erteilt, geht die Anfrage in einem Projekt auf. Jeder angemeldete Benutzer darf Anfragen ansehen, anlegen, ändern und löschen.

## Anfragen finden

In **Projektmanagement → Anfragen** wird beim Tippen sofort gefiltert:

- „Freitext“ sucht in Bauvorhaben, Kundenname, Kundennummer, Anfragenummer, Ansprechpartner, Telefon, Ort und E-Mail-Adressen.
- „Jahr“: das Jahr, in dem die Anfrage angelegt wurde.
- „Angebots-Status“: „Angebot angenommen“, „Wartet auf Kunden“ oder „Link abgelaufen“.
- „Status“: „Nur offene“ (voreingestellt), „Nur beendete“ oder „Offene und beendete“.
- „Herkunft“: „Über die Webseite“ oder „Selbst angelegt“.
- „Sortierung“: „Neueste zuerst“ oder „Älteste zuerst“.
- „Filter zurücksetzen“ leert alle Felder.

Die Anfragen stehen als Karten, 12 pro Seite. Jede Karte zeigt Bauvorhaben, Kunde, Anlagedatum, Betrag und „Offen“ oder „Beendet“. Anfragen über das Formular der Webseite tragen „Webseite · neu“ bzw. „Webseite“. Wurde das Angebot digital verschickt, steht dort „… angenommen“, „… wartet auf Kunde“ oder „… – Link abgelaufen“.

## Neue Anfrage anlegen

1. **Projektmanagement → Anfragen** → „Neue Anfrage“.
2. Im Fenster „Neue Anfrage“ unter „Kunde“ den Kunden suchen oder mit „Neuer Kunde“ neu erfassen.
3. „Bauvorhaben“ eintragen (Pflicht).
4. Bei Bedarf die Projektadresse („Kundenadresse übernehmen“ oder von Hand) und weitere E-Mail-Adressen ergänzen, z. B. die des Architekten.
5. „Anfrage anlegen“. Die neue Anfrage steht dann in der Liste.

Ohne weitere Einstellung hat eine Anfrage keine eigene Nummer: Als Nummer gilt die ihres Angebots, sie entsteht beim ersten Speichern des Angebots. Der Admin kann eigene Nummern für Anfragen einschalten, siehe [Nummern für Belege festlegen](einstellungen.md#nummern-für-belege-festlegen). Dann bekommt jede neue Anfrage sofort eine Anfragenummer, auch eine von der Webseite. Gibt es zusätzlich ein Angebot, stehen beide da: „Anfragenummer … · Angebotsnummer …“. Ältere Anfragen bekommen nachträglich keine.

## Anfragen von der Webseite

Schickt jemand das Anfrageformular auf der Webseite des Betriebs ab, legt das Programm die Anfrage selbst an:

- Den Kunden findet es über die E-Mail-Adresse oder legt ihn neu an.
- Die Nachricht und die Fotos stehen als erster Eintrag im Reiter „Tagebuch“ („Anfrage über Webseite vom …“).
- Der Interessent bekommt automatisch eine Bestätigungs-E-Mail. Ihren Text pflegt man unter **Kommunikation → E-Mail Vorlagen**, Vorlage „Webseite — Anfragebestätigung“. Mit dem Platzhalter `{{ANTWORTFRIST}}` steht darin, wann sich der Betrieb meldet (z. B. „3–4 Werktage“), `{{ANTWORTFRIST_DATUM}}` nennt das Datum.
- Im Kalender entsteht ein pinker Termin „Rückmeldung: …“ am letzten Tag der Frist (einstellbar unter **Einstellungen → Kalender**, siehe [Kalender](kalender.md)). Schreibt jemand dem Kunden selbst eine E-Mail oder schickt ihm ein Dokument, wird die Anfrage auf „Beendet“ gesetzt oder zum Projekt, gilt er als erledigt und wird durchgestrichen.
- Die Glocke oben rechts meldet die Anfrage unter „Neu von der Webseite“, bis sie beendet ist.
- Mitarbeiter einer Abteilung mit dem Recht „Neue Anfrage über Webseite“ bekommen eine Nachricht aufs Handy (Recht vergibt ein Admin unter **Einstellungen → Abteilungen & Rechte**).

Die Karte trägt „Webseite · neu“, bis aus der Anfrage ein Projekt wird oder sie beendet ist.

## Was zeigt eine Anfrage?

Ein Klick auf eine Anfrage unter **Projektmanagement → Anfragen** öffnet sie. Oben stehen Bauvorhaben, Anfragenummer (falls vorhanden), Kunde, Adresse, Anlagedatum, „Brutto“ und „Netto“ (ohne Umsatzsteuer nur „Preis“) sowie die Knöpfe „Bearbeiten“, „Baustellenblatt“ und „Löschen“. „Baustellenblatt“ öffnet in einem neuen Tab ein PDF zum Ausdrucken: oben die Daten der Anfrage (Bauvorhaben, Kunde, Adresse, Kundennummer, heutiges Datum), darunter feines Karopapier für Skizzen und Notizen von Hand beim Aufmaß. Gespeichert wird dabei nichts. Den Betrag gibt man nicht von Hand ein: Er kommt aus dem Angebot bzw. der Auftragsbestätigung. Rechts stehen unter „Anfragedaten“ Kunde, Kundennummer, Ansprechpartner, Kunden-E-Mails, Telefon und die Projektadresse mit Karte.

Hat der Betrieb einen eigenen Dienst zum Freischalten von Zugängen eingerichtet (z. B. für eine Demo oder einen Kundenbereich), steht bei passenden Anfragen zusätzlich ein Knopf „… freigeben“. Mehr dazu unter [Zugang für einen Interessenten freigeben](#zugang-für-einen-interessenten-freigeben).

Reiter:
- **„E-Mails“:** alle E-Mails zu dieser Anfrage, mit Suche, Filter „Alle“ / „Eingang“ / „Ausgang“, „Neue E-Mail“ und „Antworten“. Antworten sind zu einem Verlauf zusammengefasst; der Verlauf mit der neuesten Nachricht steht oben. Angezeigt werden zuerst 25 Verläufe, „Mehr laden“ holt die nächsten 25 (darunter steht z. B. „25 von 140 angezeigt“). Suche und Filter durchsuchen alle E-Mails, nicht nur die angezeigten; die Suche sucht in Absender, Empfänger, Betreff, Anhangnamen und Text. Ein Klick (oder Tab und Enter) öffnet den ganzen Verlauf, Escape schließt ihn. Beim Antworten steht oben „Antwort“ mit dem Betreff; der Pfeil links oben oder „Zurück zum Verlauf“ unten führen zurück zum Verlauf, die angefangene Antwort bleibt als Entwurf gespeichert. Das X schließt den ganzen Verlauf. Einen Entwurf im Verlauf löscht der Papierkorb daneben; „Rückgängig“ in der Meldung holt ihn einige Sekunden lang zurück.
- **„Geschäftsdokumente“:** Angebot bzw. Auftragsbestätigung (siehe unten).
- **„Dateien“:** Ordner für Bilder, Pläne, Kalkulationen und sonstige Dateien; hochladen per Ziehen oder „durchsuchen“. Bei Excel-, HiCAD- und Tenado-Dateien hebt das Programm auf Wunsch die fünf letzten Stände auf (siehe [Projekte](projekte.md#frühere-stände-von-excel--hicad--und-tenado-dateien)). Wird aus der Anfrage ein Projekt, wandern die Stände mit.
- **„Beschreibung“:** freier Text zur Anfrage mit „Speichern“.
- **„Tagebuch“:** Notizen mit Fotos, wie im Projekt („Neuer Eintrag“, „Bild hinzufügen“).

## Zugang für einen Interessenten freigeben

Diese Funktion ist nur zu sehen, wenn sie für den Betrieb eingerichtet ist, und nur bei Anfragen, deren Titel dazu passt. Wie der Zugang heißt, legt die Einrichtung fest; der Knopf heißt dann z. B. „Demo freigeben“ oder „Zugang freigeben“.

1. Anfrage öffnen und oben „… freigeben“ wählen.
2. Im Fenster steht die E-Mail-Adresse, die freigeschaltet wird. Hat die Anfrage mehrere Adressen, die richtige auswählen.
3. Bestätigen. Eine Notiz steht danach im Reiter „Tagebuch“ (nicht in der Handy-App). Ist eine Mail mit der Anleitung vorgesehen, geht sie automatisch raus und steht dann im Reiter „E-Mails“. Je nach Einrichtung passiert das erst einige Minuten später, damit der Zugang bis dahin bereit ist. Solange die Mail wartet, steht oben in der Anfrage z. B. „Mail geht um 19:35 Uhr raus“. Die Anfrage gilt dann als beantwortet, der Termin „Rückmeldung: …“ im Kalender ist erledigt.

Oben in der Anfrage steht dann, bis wann der Zugang frei ist. Er endet an diesem Tag von selbst, auch wenn die Anfrage vorher beendet oder zum Projekt wird. „Verlängern“ setzt ein neues Datum; ist eine Mail vorgesehen, geht sie noch einmal raus. Nach „Entziehen“ ist keine neue Anmeldung mehr möglich. Eine Mail geht dabei nicht raus, und eine noch wartende Mail wird nicht mehr verschickt. Mit „Weitere Adresse freigeben“ bekommt eine zweite Adresse aus der Anfrage ebenfalls Zugang.

- **Titel oder E-Mail-Adresse ändern:** Entzieh vorher den Zugang. Sonst läuft er bis zum Datum weiter und ist in der Anfrage nicht mehr zu sehen.
- **Meldung „… aber die Mail ging nicht raus“:** Der Zugang ist frei. Mit „Verlängern“ geht die Mail noch einmal raus, oder du schreibst dem Interessenten selbst über den Reiter „E-Mails“.
- **Die Uhrzeit der wartenden Mail springt nach hinten:** Der Versand hat nicht geklappt, das Programm versucht es später noch einmal. Klappt es auch beim letzten Versuch nicht, steht eine Notiz im „Tagebuch“.
- **Anfrage wird zum Projekt, während eine Mail noch wartet:** Die Mail geht dann nicht mehr raus, und es gibt keinen Hinweis. Das gilt auch, wenn der Kunde ein Angebot online annimmt. Warte mit dem Übernehmen, bis die Mail im Reiter „E-Mails“ steht, oder schreib dem Interessenten selbst. Der Zugang bleibt frei.
- **Knopf ist grau:** Der Grund steht darunter. Fehlt die E-Mail-Adresse, trag sie über „Bearbeiten“ ein. Antwortet der Dienst nicht, später auf „Erneut versuchen“ klicken.

## Angebot schreiben und verschicken

1. In der Anfrage (**Projektmanagement → Anfragen**) Reiter „Geschäftsdokumente“ → „Neues Dokument“ → „Angebot“.
2. Das Angebot öffnet sich im Dokument-Editor in einem neuen Tab. Positionen, Texte und Rabatte fügt man dort genauso ein wie bei Rechnungen (siehe [Rechnungen schreiben und stornieren](rechnungen.md), Abschnitt „Rechnung im Editor ausfüllen“).
3. Zum Verschicken im Editor „Versenden“ → „Per E-Mail senden“ wählen. Ein Format musst du nicht aussuchen, Angebote gehen immer als normales PDF raus. Trägt das Angebot ein älteres Datum, fragt das Programm zuerst nach dem „Datum oben auf dem Dokument“: „Heute“ ist vorausgewählt, „Bisheriges Datum behalten“ lässt das alte stehen, „Anderes Datum …“ öffnet den Kalender. Das Datum lässt sich später im Editor noch ändern.
4. Entscheide, ob der Kunde das Angebot online annehmen kann: „Ja, mit Link zum Annehmen“ oder „Nein, nur das PDF schicken“. Mit Link bei „Wie lange soll der Annahme-Link gültig sein?“ 7, 14, 21 oder 30 Tage oder ein eigenes Datum wählen, dann „Weiter zum E-Mail-Versand“.
5. Empfänger, Betreff und Text prüfen und „E-Mail senden“. Die E-Mail steht danach im Reiter „E-Mails“.

Pro Anfrage gibt es ein Angebot. Ein Angebot bleibt änderbar, bis der Kunde es annimmt. „⋯ Weitere Aktionen“ → „Entwurf senden“ verschickt das Angebot zur Ansicht mit dem Aufdruck „ENTWURF“ und ohne Annahme-Link.

## Was passiert, wenn der Kunde das Angebot digital annimmt?

Über den Link in der E-Mail öffnet der Kunde das Angebot im Browser. Er bekommt einen Code per E-Mail, gibt Vor- und Nachnamen ein und nimmt an. Unter **Projektmanagement → Anfragen** zeigt die Karte vorher „… wartet auf Kunde“, danach „… angenommen“ mit Datum; nach Ablauf der Frist „… – Link abgelaufen“.

Nach der Annahme macht das Programm von selbst weiter:
- Das Angebot wird festgeschrieben und lässt sich nicht mehr ändern.
- Aus der Anfrage wird ein Projekt (Projektart „Pauschalpreis“, Auftragsnummer automatisch). Alles aus der Anfrage wandert dorthin.
- Eine Auftragsbestätigung entsteht und geht per E-Mail an den Kunden.
- Abteilungen mit dem Recht „Kunde hat angenommen“ bekommen eine Nachricht aufs Handy.

## Anfrage in ein Projekt übernehmen

In der Anfrage selbst gibt es dafür keinen Knopf. Es gibt drei Wege:
- **Projektmanagement → Projekte** → „Neues Projekt“ → Reiter „Von Anfrage übernehmen“ (siehe [Projekte](projekte.md)).
- Im schon angelegten Projekt „mit Anfrage zusammenführen“.
- Automatisch, wenn der Kunde das Angebot digital annimmt.

In allen drei Fällen ist die Anfrage danach nicht mehr unter Anfragen zu finden; ihr Inhalt steht im Projekt.

## Anfrage absagen oder beenden

Wird aus einer Anfrage nichts: auf ihrer Karte unter **Projektmanagement → Anfragen** das Kästchen „Beendet“ anklicken. Die Anfrage verschwindet aus der Standardansicht; mit „Status“ → „Nur beendete“ ist sie wieder zu sehen. Zum Wiederöffnen das Häkchen entfernen. Ein Grund wird nicht abgefragt, und der Kunde bekommt keine Nachricht.

## Anfrage löschen

In der Anfrage (**Projektmanagement → Anfragen**) oben „Löschen“ wählen und bestätigen. Löschen geht nur, solange noch keine E-Mails, Dateien, Angebote oder eigene Tagebuch-Einträge an der Anfrage hängen; sonst nennt das Programm den Grund. Dann die Anfrage stattdessen „Beendet“ setzen.

Hängt der Kunde nur an dieser einen Anfrage und hat keine Projekte, wird er mitgelöscht – darauf weist die Rückfrage hin.
