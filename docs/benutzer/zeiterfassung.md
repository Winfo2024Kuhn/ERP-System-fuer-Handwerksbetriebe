# Zeiterfassung

Die Mitarbeiter stempeln ihre Zeiten in der Handy-App. Im Büro prüft und korrigiert man sie unter **Zeiterfassung → Kalender**. Nicht verwechseln mit **Projektmanagement → Kalender** – dort stehen die Termine (siehe [Kalender](kalender.md)). Arbeitszeiten, Urlaubsanträge und Feiertage richtet man unter [Arbeitszeit, Urlaub und Feiertage](arbeitszeit-urlaub-feiertage.md) ein, den Monatsabschluss beschreibt [Monatsabschluss](monatsabschluss.md). „Monatsabschluss“, „Report Centre“, „Zeitkonten“, „Feiertage“ und „Lange Krankheit“ sehen nur Admins. Den übrigen Bereich **Zeiterfassung** sehen am PC nur Administratoren, die Geschäftsführung und Abteilungen mit dem Recht „Zeiterfassung im Menü sehen“ (siehe [Einstellungen](einstellungen.md)).

## Wie stempeln Mitarbeiter mit dem Handy?

In der Handy-App (Anmeldung einmalig per QR-Code, siehe [Arbeitszeit, Urlaub und Feiertage](arbeitszeit-urlaub-feiertage.md)):

1. „Zeit erfassen“ antippen.
2. Projekt wählen, dann die Kategorie (oder „Ohne Kategorie fortfahren“) und die Tätigkeit.
3. „Zeiterfassung starten“.

Während die Zeit läuft, lassen sich Tätigkeit, Auftrag und Kategorie wechseln. „Pause“ unterbricht, „Arbeit fortsetzen“ geht weiter, „Gehen (Feierabend)“ beendet den Tag. Die App funktioniert auch ohne Netz und überträgt später. Unter „Heute gearbeitet“ sieht der Mitarbeiter seine Buchungen, ändern kann er sie dort nicht. Das geht am PC, siehe [Wer darf Zeiten ändern?](#wer-darf-zeiten-ändern).

Wählbar sind nur Projekte, die nicht beendet sind. Ohne eingerichtete Arbeitszeit zeigt die App „Zeiterfassung derzeit nicht verfügbar“.

## Zeiten eines Mitarbeiters ansehen

1. **Zeiterfassung → Kalender**.
2. Oben den „Mitarbeiter“ wählen (mit dem Filter davor auch nicht aktive), dann „Monat“ und „Jahr“.

Oben stehen „Soll-Stunden“, „Ist-Stunden“ und „Differenz“ des Monats, dazu das „Gesamtstundenkonto“ (Überstunden seit Eintritt) und der „Resturlaub“ des Jahres mit Anspruch, genommen und geplant. Halbe Urlaubstage zählen dabei als 0,5. „Ist-Stunden“ enthält auch Urlaub, Krankheit, Feiertage und Korrekturen.

Im Monatsraster zeigt jeder Tag seine Buchungen (z. B. das Projekt als „2026/11/09600 – Handlauf Außenbereich (Mustermann)“, „URLAUB“, „KRANK“, „PAUSE“) und rechts oben die Stunden des Tages. Feiertage sind rosa hinterlegt. Bei Geschäftsführern steht nur die erfasste Arbeitszeit, ohne Soll und ohne Monatsabschluss.

## Zeiten am PC eintragen oder ändern

1. In **Zeiterfassung → Kalender** den Mitarbeiter und Monat wählen.
2. Doppelklick auf den Tag. Es öffnet sich die „Tageserfassung“.
3. Mit „Neue Buchung“ eine Zeile anlegen oder eine vorhandene ändern:
   - „Von“ und „Bis“ (z. B. 7, 7:30 oder 0730),
   - „Projekt / Auftrag“ (Suchfenster; angezeigt mit Projektnummer, Bauvorhaben und Kunde, auch bei beendeten Projekten),
   - „Tätigkeit“,
   - „Produktkategorie (optional)“,
   - „Bemerkung“.
4. „Pause“ fügt 12:00–12:30 ein und teilt überlappende Buchungen automatisch.
5. „Alle Speichern“. Überschneiden sich Zeiten, fragt das Programm nach (siehe unten).

Ohne Admin-Recht geht das nur am heutigen Tag. Jeder andere Tag öffnet sich nur zum Ansehen, und ein Hinweis sagt, warum. Mehr unter [Wer darf Zeiten ändern?](#wer-darf-zeiten-ändern).

Jede Buchung braucht ein Projekt. Eine Buchung ohne „Bis“ gilt als laufend; das Programm beendet sie spätestens zum eingestellten Feierabend bzw. um 23:59 und meldet das in der Glocke. „Schließen“ verwirft nicht gespeicherte Änderungen.

Gespeichert werden nur Uhrzeiten, die du geändert hast. Stempelt das Handy um 16:43:55 und du änderst am PC nur das „Bis“, bleibt der Beginn sekundengenau stehen.

### Buchungen überschneiden sich

Sind Zeiten doppelt gebucht, zeigt das Programm vor dem Speichern, welche Einträge betroffen sind und wie viele Minuten doppelt zählen. Du hast drei Möglichkeiten:

- **Kürzen und speichern:** Das Programm passt die Uhrzeiten so an, dass jede Minute nur einmal gebucht ist. Was sich ändert, steht vorher da, z. B. „07:00–12:15 wird 07:00–12:00“.
  - Überschneiden sich Arbeit und Pause, bleibt die Pause, wie sie ist. Die Arbeitszeit wird gekürzt oder geteilt.
  - Bei zwei Arbeitszeiten oder zwei Pausen endet die frühere, wo die spätere beginnt. Liegt die spätere mitten in der früheren, wird die frühere geteilt. Beginnen beide gleich, bleibt die kürzere und die längere fängt danach an.
- **Trotzdem speichern:** Die Zeiten bleiben, wie sie sind. Die doppelte Zeit zählt dann doppelt in die Stunden. Beginnen zwei Einträge genau gleich, geht das nicht.
- **Abbrechen** (oder Esc): Nichts wird gespeichert, deine Eingaben bleiben stehen.

Liegt eine Arbeitszeit ganz in einer Pause oder liegen zwei Einträge auf genau derselben Zeit, ist „Kürzen und speichern“ gesperrt. Der Hinweis nennt den Eintrag, den du selbst ändern oder löschen musst.

Überschneidungen unter einer Minute, wie sie durch die Sekunden vom Handy entstehen, schließt das Programm beim Speichern von selbst, auch bei „Trotzdem speichern“. In der Rückfrage können sie als „1 Min. doppelt“ stehen. Nach dem Speichern zeigt die Tageserfassung die Zeiten, die wirklich gespeichert sind.

## Meldungen „Zeiten prüfen“ öffnen

Auf der Seite [Benachrichtigungen](benachrichtigungen.md) stehen unter „Zu tun“ Überschneidungen von Handy- und Büro-Zeiten und Tage ohne Feierabend (Thema „Zeiten prüfen“). „Zeiten prüfen“ an der Meldung führt direkt in die Tageserfassung des Mitarbeiters an diesem Tag. Die betroffenen Buchungen sind gelb umrandet und tragen „Aus Meldung“; darüber erklärt ein Hinweis, was passiert ist (mehr über das (i) daneben). Korrigiert wird wie gewohnt. Ist der Tag nicht heute, korrigiert ihn ein Admin (außer der Betrieb hat nachträgliches Ändern erlaubt). Nach „Schließen“ bleibt der Kalender auf Mitarbeiter und Monat stehen; neu laden öffnet den Tag nicht noch einmal. Liegt der Tag in einem abgeschlossenen Monat, kommt erst die Rückfrage zum Monatsabschluss, „Nur ansehen“ zeigt die Markierung schreibgeschützt.

## Buchung löschen

In **Zeiterfassung → Kalender** den Tag doppelklicken und in der „Tageserfassung“ bei der Buchung auf den Papierkorb klicken, Rückfrage bestätigen. Die Buchung ist sofort gelöscht, ohne „Alle Speichern“. Das Programm hält jede Änderung und Löschung im Hintergrund fest. Ohne Admin-Recht lassen sich nur Buchungen von heute löschen.

## Urlaub, Krankheit oder Zeitausgleich eintragen

Normalerweise beantragen Mitarbeiter Urlaub in der Handy-App oder am PC unter **Zeiterfassung → Urlaubsanträge** (siehe [Arbeitszeit, Urlaub und Feiertage](arbeitszeit-urlaub-feiertage.md)). Ein Admin trägt sie unter **Zeiterfassung → Kalender** auch direkt ein. Alle anderen sehen die Knöpfe dafür nicht.

- **In der Tageserfassung** (Doppelklick auf den Tag): „Urlaub“ (ganzer oder halber Tag), „Krankheit“ (ganzer Tag) oder „Zeitausgleich“ (Stunden wählbar).
- **Per Rechtsklick** auf einen Tag: Menü „Abwesenheit buchen“ mit „Urlaub (ganzer Tag)“, „Urlaub (halber Tag)“, „Krankheit“, „Fortbildung“ und „Zeitausgleich“. Fortbildung gibt es nur hier.
- **Mehrere Tage**: mit gedrückter Maustaste über die Tage ziehen (oder Umschalt-Klick), dann Rechtsklick in die Markierung. Gebucht werden nur Montag bis Freitag ohne Feiertage. Ein Rechtsklick auf einen Tag außerhalb der Markierung bucht nur diesen einen Tag.

Nicht möglich ist eine Abwesenheit an Feiertagen und an Tagen ohne Soll-Stunden. Zeitausgleich braucht genug Überstunden. War der Mitarbeiter an einem Krankheitstag schon arbeiten, füllt die Krankheit nur den Rest bis zum Soll auf. Entfernen kann sie ein Admin in der Tageserfassung über den Papierkorb.

## Stunden oder Urlaubstage korrigieren

Stunden und Urlaubstage korrigieren nur Admins, egal was unter „Zeiten nachträglich ändern“ eingestellt ist. In **Zeiterfassung → Kalender** oben „Korrekturen“ (oder Rechtsklick → „Zeitkonto-Korrektur“) öffnet „Korrekturen verwalten“:

1. „Neue Korrektur“.
2. „Typ“: „Stunden“ oder „Urlaubstage“.
3. „Datum“, Anzahl und Vorzeichen (+ oder −).
4. „Begründung“ eintragen (Pflicht) und „Speichern“.

Stunden-Korrekturen zählen im Monat des Datums, Urlaubs-Korrekturen im Jahr des Datums. Den Rest aus dem Vorjahr überträgt das Programm selbst; einen abweichenden Wert trägt ein Admin beim Mitarbeiter ein (siehe [Arbeitszeit, Urlaub & Feiertage](arbeitszeit-urlaub-feiertage.md)). Korrekturen werden nicht gelöscht, sondern über den Papierkorb mit Grund storniert.

Alle anderen sehen dort „Korrekturen ansehen“: dieselbe Liste, ohne „Neue Korrektur“ und ohne Papierkorb.

## Abgeschlossene Monate

Ist ein Monat abgeschlossen, öffnet ein Doppelklick in **Zeiterfassung → Kalender** den Hinweis „Monatsabschluss ist festgeschrieben“: „Nur ansehen“ zeigt die Zeiten schreibgeschützt, „Monatsabschluss zurücksetzen“ öffnet den Monat wieder. Wieder öffnen können ihn nur Admins; bei allen anderen fehlt dieser Knopf. Mehr in [Monatsabschluss](monatsabschluss.md).

## Wer darf Zeiten ändern?

Wer den Bereich **Zeiterfassung** am PC sehen darf, sieht im Kalender die Zeiten aller Mitarbeiter. Ändern darf er so viel:

| | Zeiten von heute | Zeiten von anderen Tagen | Korrekturen (Stunden, Urlaubstage) |
| --- | --- | --- | --- |
| Admin | ja | ja | ja |
| Mitarbeiter ohne Admin-Recht | ja, eigene und die von Kollegen | nur ansehen | nur ansehen |

„Andere Tage“ sind auch künftige. Hat jemand gestern den Feierabend vergessen, trägt ihn also ein Admin nach. Es zählt der Tag in Deutschland. Ein Admin kann unter **Einstellungen → Zeiterfassung → Zeiten nachträglich ändern** auf „Auch nachträglich“ umstellen, dann ändern alle auch andere Tage. Abgeschlossene Monate bleiben für alle gesperrt. Das Stempeln am Handy ist davon nicht betroffen, auch wenn eine Zeit ohne Netz erst am nächsten Tag ankommt.

Steht im Kalender „konnte nicht geprüft werden“, fehlte kurz die Verbindung zum Server. Bis „Neu laden“ klappt, öffnen sich alle Tage nur zum Ansehen.

Zum Speichern muss der eigene Benutzer einem Mitarbeiter zugeordnet sein – das erledigt ein Admin unter „Benutzer verwalten“ (siehe [Einstellungen](einstellungen.md)). Auf dem Handy sieht jeder nur seine eigenen Zeiten.

## Stunden eines Projekts auswerten

Unter **Zeiterfassung → Auswertung**:

1. „Projekt“ wählen (auch beendete).
2. „Auswertung laden“.
3. Unter „Gruppierung“ wählen, wie die Stunden sortiert werden: nach „Arbeitsgang“, „Qualifikation“, „Mitarbeiter“, „Datum“ oder „Produktkategorie“.

Jede Gruppe zeigt Mitarbeiter, Tätigkeit, Datum, Zeit, Dauer und Bemerkung mit Summe. „PDF Export“ erstellt einen Stundennachweis ohne Preise für den Kunden (Regiebericht). Pausen zählen nicht mit.

## Stunden ans Steuerbüro schicken

Unter **Zeiterfassung → Report Centre** (nur Admins):

1. „Neuer Bericht“, dann „An Steuerberater schicken“ und „Weiter“.
2. Monat wählen und die Mitarbeiter anhaken. Mit „Stundenkonto zeigen“ und „Resturlaub zeigen“ kommen diese Spalten dazu. „Weiter“.
3. Die Vorschau prüfen: je Mitarbeiter eine Zeile mit Tagessoll, Arbeitsstunden, Urlaub, Feiertagen, Krankheit, Fortbildung, auf Wunsch Stundenkonto und Resturlaub (Tage) und ob der Monat abgeschlossen ist. Alle Werte in Stunden, der Resturlaub in Tagen.
4. „PDF ansehen“ oder „An Steuerberater senden“. „PDF ansehen“ öffnet die Stundenaufstellung im PDF-Betrachter; dort gibt es „Herunterladen“, „Neuer Tab“ und Drucken. Beim Senden Empfänger und Text prüfen und „Senden“; die Stundenaufstellung hängt als PDF an.

Gesamtstunden stehen absichtlich nicht drin: Es gibt keine Spalte mit den Sollstunden des Monats und keine Summenzeile, weder in der Vorschau noch im PDF. So rechnet das Steuerbüro mit den Stunden je Mitarbeiter und nicht mit einer Gesamtsumme. Vorschau und PDF zeigen dieselben Werte; das PDF hat zusätzlich eine laufende Nummer.

Ob Soll- oder Iststunden übermittelt werden, legt ein Admin unter **Einstellungen → Zeiterfassung** fest. Ist der Monat für einen Mitarbeiter noch nicht abgeschlossen, steht ein gelber Hinweis über der Tabelle; seine Werte können sich dann noch ändern.

**Anrede in der Mail:** Die Nachricht beginnt mit der Anrede des gewählten Ansprechpartners, z. B. „Sehr geehrte Frau Musterfrau,“. Wer unter „Empfänger“ eine andere Adresse wählt oder eintippt, bekommt die Anrede dazu: Gehört die Adresse einem Ansprechpartner des Steuerberaters, springt die Auswahl „Ansprechpartner“ auf ihn und die Anrede wird persönlich. Gehört sie keinem (z. B. die Haupt-E-Mail der Kanzlei), steht „Sehr geehrte Damen und Herren,“ da. Getauscht wird nur die Anredezeile; was im übrigen Text schon geändert wurde, bleibt stehen. Wurde die Anrede von Hand umgeschrieben oder gelöscht, ändert das Programm sie nicht mehr.

Den Steuerberater mit Ansprechpartnern legt ein Admin unter **Vorlagen & Stammdaten → Firma → Steuerberater → Kontakte** an. Wer mit DATEV arbeitet, nutzt stattdessen den [DATEV-Export](datev-lodas-export.md).

## Bericht für Mitarbeiter

Unter **Zeiterfassung → Report Centre** (nur Admins):

1. „Neuer Bericht“, dann „Bericht für Mitarbeiter“ und „Weiter“.
2. Mitarbeiter anhaken (höchstens 50 auf einmal) und den Zeitraum wählen: „Monat“, „Ganzes Jahr“ oder „Von–bis“ (höchstens 366 Tage). Mit „Tagesliste“ und „Unterschriftszeile“ festlegen, was im Bericht steht. „Weiter“.
3. Die Zusammenfassung prüfen und „PDF erstellen“. Der Bericht öffnet sich im PDF-Betrachter; dort gibt es „Herunterladen“, „Neuer Tab“ und Drucken.

Alle in dieser Sitzung erstellten Berichte stehen unter „Zuletzt erstellt“. „Ansehen“ öffnet sie wieder im Betrachter. Beim Verlassen der Seite ist die Liste leer, gespeichert wird dort nichts.

Für den laufenden Monat fehlen noch Stunden. Sie würden sonst als Minusstunden erscheinen. Darum gilt je nach Zeitraum:

- **Monat:** Nur vergangene Monate. Den laufenden oder einen späteren Monat lehnt das Formular ab: „Dieser Monat ist noch nicht vorbei. Bitte einen vergangenen Monat wählen.“
- **Ganzes Jahr:** Nur vergangene Monate. Im laufenden Jahr endet der Bericht mit dem Vormonat. Das Formular sagt das vorher an, zum Beispiel am 02.12.2026 beim ganzen Jahr 2026: „Der Bericht endet am 30.11.2026 (Ende des Vormonats).“ Die Datei heißt dann `Zeitbericht_2026-01-01_bis_2026-11-30.pdf`. Ist im gewählten Jahr noch kein Monat vorbei (etwa im Januar), kommt: „In diesem Jahr ist noch kein Monat vorbei. Bitte ein früheres Jahr wählen.“
- **Von–bis:** Für einen Zwischenstand. Der Bericht endet spätestens gestern, das Formular nennt das Ende vorher. Ein Zeitraum, der erst heute oder später beginnt, lässt sich nicht wählen.

Zeiten stehen im Bericht in Stunden mit zwei Nachkommastellen. Urlaub, Krankheit, Fortbildung und Feiertage stehen oben in Tagen (halbe Tage als 0,5).

### Was im PDF steht

Jeder Mitarbeiter beginnt auf einer neuen Seite. Die erste Seite ist die **Gesamtübersicht**, von oben nach unten:

- **Kacheln:** Soll, Arbeit, Ist und „Plus/Minus im Zeitraum“ in Stunden, Urlaub, Krank, Fortbildung und Feiertage in Tagen.
- **Erklärzeile** darunter, zum Beispiel: „Im Zeitraum 0,14 Std. über dem Soll. Mit dem Stand vom 31.12.2025 (+72,07) ergibt das ein Stundenkonto von +72,21 Std.“
- **Stundenkonto** als Rechnung: Stand vorher + Plus/Minus + Korrekturen = Stand am Ende des Zeitraums.
- **Urlaub** des Jahres in Tagen: Anspruch, Übertrag Vorjahr, Korrektur, Verfallen, Genommen, Geplant und Rest.
- **Monat für Monat:** erscheint ab zwei Monaten. Je Monat stehen die Stunden, der Stand des Stundenkontos und der Resturlaub am Monatsende.
- **Korrekturen im Zeitraum:** von Hand im Büro nachgetragene Stunden oder Urlaubstage mit Datum und Grund. Gibt es keine, fehlt der Teil. Bei mehr als sechs Korrekturen stehen sie auf einer eigenen Seite.
- **So wird gerechnet:** ein kurzer Kasten erklärt die Rechnung. Ist = Arbeit + Gutschrift für Urlaub, Krankheit, Fortbildung und Feiertage. Plus/Minus = Ist minus Soll.
- **Unterschriftszeile** (Schalter „Unterschriftszeile“): Datum und Unterschrift von Mitarbeiter und Betrieb.

Mit dem Schalter „Tagesliste“ folgt danach **je Monat genau eine Seite**: oben der Monat mit Soll, Ist, Plus/Minus, Urlaub und Stundenkonto am Monatsende, darunter Tag für Tag Datum, Soll, Arbeit, Abwesenheit mit ihrer Gutschrift, Plus/Minus und ein kurzer Hinweis. Nach jeder Woche folgt eine farbige Wochenzeile mit den Summen. Geht der Bericht nur über einen Monat, steht die Tagesliste gleich unter der Übersicht.

Plus/Minus steht immer mit Vorzeichen, zum Beispiel „+1,50“ oder „-2,00“. Ein Tag mit Zeitausgleich schreibt keine Stunden gut. Er steht mit minus Soll in der Tagesliste und baut so Überstunden ab.

Geschäftsführer führen kein Stundenkonto. In ihrem Bericht fehlt der Teil zum Stundenkonto, dort steht stattdessen ein kurzer Hinweis.
