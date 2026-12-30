# Lohn beim Mitarbeiter, Minijob-Grenze und Ehegattengehalt

Der Lohn einer Person wird an genau einer Stelle eingestellt, und nur von einem Admin: beim Mitarbeiter unter **Vorlagen & Stammdaten → Mitarbeiter**, „Bearbeiten“, Bereich **Lohn**. Der [Stundensatz-Rechner](stundensatz-rechner.md) und die Ehegattengehalt-Automatik im Kassenbuch nehmen den Betrag von dort.

**Mitarbeiter finden:** Die Übersicht zeigt 24 Mitarbeiter je Seite, sortiert nach Nachname. Darunter steht zum Beispiel „Seite 2 von 3 · 57 Mitarbeiter“, mit „Zurück“ und „Weiter“ blättert man. Das Suchfeld sucht nach Name oder E-Mail über alle Mitarbeiter.

**Nach Abteilung und Status filtern:** Neben dem Suchfeld stehen zwei Auswahlfelder. „Abteilung“ zeigt nur die Mitarbeiter einer Abteilung (zum Beispiel Werkstatt), Standard ist „Alle Abteilungen“. „Status“ steht zuerst auf „Aktiv“, also ohne ausgeschiedene Mitarbeiter; „Nicht aktiv“ zeigt nur die ausgeschiedenen, „Alle“ beide. Suche und Filter lassen sich kombinieren, jeder Wechsel springt auf Seite 1, und die Zahl unten zählt nur die gefilterten. Nicht aktive Mitarbeiter tragen auf der Karte das Kennzeichen „Nicht aktiv“ und sind grau statt rot. Findet ein Filter niemanden, nennt die Seite, wonach gefiltert ist, und „Filter zurücksetzen“ stellt alles wieder auf Standard. Ob jemand aktiv ist, stellt man im Mitarbeiter unter „Bearbeiten“ im Bereich „Status“ ein; ausgeschiedene Mitarbeiter werden nicht gelöscht, ihre Zeiten, Lohnabrechnungen und Dokumente bleiben gespeichert.

**Austritt eintragen:** Verlässt jemand den Betrieb, trägst du unter „Bearbeiten“ im Bereich „Beschäftigung“ das **Austrittsdatum** ein, also den letzten Arbeitstag. Bis dahin steht auf der Karte zum Beispiel „bis 31.01.2027“. Am Tag danach stellt das Programm den Mitarbeiter von selbst auf nicht aktiv. Dann gilt:
- In der Handy-App kann er sich nicht mehr anmelden, und in den Auswahllisten fehlt er.
- Seine Karte im [Organigramm](organigramm.md) zeigt „Position offen“, und bei Admins meldet sich die Glocke.
- Zeiten, Lohnabrechnungen und Dokumente bleiben gespeichert.
- **Offline gestempelt?** Die Handy-Anmeldung endet am Tag nach dem Austritt. Was dann noch nur auf dem Handy liegt, nimmt das Programm nicht mehr an. Lass die Person am letzten Arbeitstag die App mit Internet öffnen und prüfe, ob alle Zeiten da sind.
- **Letzte Lohnabrechnung:** Kommt sie erst nach dem Austritt, ordnet das Programm sie nicht mehr von selbst zu. Nimm „Sammel-PDF zuordnen“ und wähle die Person in der Liste unter „Ausgeschieden“.
- **Stundensatz-Rechner:** Er zählt nur aktive Mitarbeiter. Lohn und Stunden der Person fallen ganz heraus, auch für die Monate vor dem Austritt und für frühere Jahre. Der Stundensatz kann sich dadurch ändern.
- Resturlaub und Stundenkonto rechnet das Programm wegen des Austritts nicht um. Prüfe sie vor dem letzten Arbeitstag.
- **Einen Zugang am PC sperrst du selbst** unter „Benutzer verwalten“. Bis dahin kann sich die Person dort weiter anmelden.

Ein Datum in der Vergangenheit wirkt sofort beim Speichern. Kommt jemand zurück, schaltest du „Aktiv“ wieder ein. Ein vergangenes Austrittsdatum nimmt das Programm dabei aus dem Formular, danach „Speichern“.

**Position:** Neben der Qualifikation wählst du die Aufgabe im Betrieb, zum Beispiel Werkstattleiter. Sie steht auf der Seite des Mitarbeiters und im Organigramm. Welche Positionen es gibt, pflegst du unter **Firma → Organigramm → Positionen** (siehe [Organigramm und Positionen](organigramm.md)).

Seite, Suche und Filter stehen in der Adresse, ein Lesezeichen oder der Zurück-Knopf führt also genau dorthin.

**Wer sieht den Lohn?** Für alle Lohndaten gilt eine Regel: Admins, Geschäftsführer und Mitarbeiter einer Abteilung mit dem Häkchen „Löhne & Lohnabrechnungen sehen“ (Einstellungen → Abteilungen & Rechte, Standard aus). Sie sehen Lohnbeträge, den Stundenlohn-Verlauf und die Lohnabrechnungen eines Mitarbeiters und die Löhne in der Erfolgsanalyse. Andere Benutzer sehen die Mitarbeiter ohne Beträge. Die Handy-App zeigt nie Lohnbeträge.

**Wer ändert Mitarbeiter?** Nur Admins legen Mitarbeiter an, ändern oder löschen sie, laden Dokumente hoch, schreiben Notizen und tragen Löhne und Lohnabrechnungen ein. Alle anderen sehen Stammdaten, Dokumente und Notizen nur an. Beim Mitarbeiter steht dann „Du kannst hier nur ansehen. Ändern können das nur Admins.“ Auch die Lohn-Stammdaten unter Firma ändern nur Admins.

## Lohnabrechnung von Hand nachtragen

Lohnabrechnungen kommen normalerweise automatisch aus den E-Mails des Steuerberaters. Fehlt eine, trägt ein Admin sie beim Mitarbeiter im Reiter **Lohnabrechnungen** mit „Lohnabrechnung nachtragen“ nach. Links stehen Mitarbeiter, Monat und Jahr (vorbelegt ist der Vormonat, künftige Monate gehen nicht) und der Bruttolohn, rechts liegt die PDF.

**PDF ablegen:** Die PDF einfach irgendwo auf das Fenster ziehen oder „PDF auswählen“ drücken. Das darf auch die Sammel-PDF vom Steuerberater mit allen Mitarbeitern sein, bis 20 MB. Zum Auslesen geht die PDF an die KI (siehe unten). Die PDF ist freiwillig; ohne PDF schreibt man den Bruttolohn von Hand ab.

**Vorschlag der KI:** Ist unter Einstellungen → KI-Funktionen ein Schlüssel eingetragen, liest die KI die abgelegte PDF („KI liest die PDF …“, das kann bis zu anderthalb Minuten dauern). Sie sucht die Seiten des gewählten Mitarbeiters und seinen Bruttolohn und trägt beides ein, wenn man die Felder noch nicht selbst ausgefüllt hat. Steht in der PDF ein anderer Monat, schlägt sie auch den vor, außer Monat und Jahr sind fest vorgegeben. Alles, was von der KI kommt, ist mit „Vorschlag der KI – bitte prüfen“ markiert. Die Vorschau rechts springt auf die erste vorgeschlagene Seite, damit man vergleichen kann. Solange die KI liest, lässt sich nicht speichern. Findet sie nichts oder klappt das Auslesen nicht, sagt das Programm das, und man trägt die Werte selbst ein. Gespeichert wird erst mit „Lohnabrechnung speichern“.

**Seiten für diesen Mitarbeiter:** Bei einer Sammel-PDF legt das Programm nur diese Seiten beim Mitarbeiter ab, zum Beispiel `3` oder `3-4` oder `1,3`. Daneben steht, wie viele Seiten die PDF hat. Hat die PDF mehr als eine Seite, müssen die Seiten eingetragen sein, sonst lässt sich nicht speichern. Bei einer einseitigen PDF darf das Feld leer bleiben. Für alle Mitarbeiter auf einmal gibt es „Sammel-PDF zuordnen“ (nächster Abschnitt).

Arbeitgeberanteil und Berufsgenossenschaft rechnet das Programm selbst dazu. Der Lohn zählt danach sofort in der Erfolgsanalyse und im Stundensatz-Rechner mit. Für Jahre mit eingetragenem BG-Bescheid zählt die Erfolgsanalyse genau den Beitrag laut Bescheid, verteilt nach den Löhnen der Monate; für die anderen Jahre gilt der Satz für die Kalkulation (siehe [Unfallversicherung](einstellungen.md#unfallversicherung-bg-beitrag)).

## Lohnabrechnung korrigieren

Jede Zeile im Reiter **Lohnabrechnungen** hat für Admins einen Stift, auch Zeilen ohne PDF. Er öffnet dasselbe Fenster unter „Lohnabrechnung bearbeiten“. Ändern lassen sich nur der Bruttolohn und die PDF; Mitarbeiter, Monat und Jahr bleiben gleich. Ist eine Abrechnung beim falschen Mitarbeiter oder im falschen Monat gelandet, legt man sie dort neu an. Löschen geht hier nicht.

Die bisherige PDF steht rechts. „PDF ersetzen“ öffnet die Ablage für eine neue PDF; sie wird wie beim Nachtragen von der KI gelesen, die Seiten lassen sich wählen. Gelöscht wird dabei nichts: Die bisherige PDF und der bisherige Bruttolohn bleiben als frühere Fassung gespeichert. Ändert sich der Bruttolohn, ist der Nettolohn danach leer, der alte steht in der früheren Fassung. „Bisherige PDF behalten“ bricht das Ersetzen ab. Solange nichts geändert ist, bleibt „Lohnabrechnung speichern“ gesperrt.

**Frühere Fassungen:** Wurde eine Abrechnung schon einmal geändert, steht in der Liste zum Beispiel „2 frühere Fassungen“. Im Fenster „Lohnabrechnung bearbeiten“ klappt „Frühere Fassungen“ unter dem Bruttolohn die Liste auf: wann geändert, von wem, welcher Bruttolohn galt. „PDF ansehen“ zeigt die alte PDF rechts, „Zur aktuellen PDF“ wechselt zurück.

**Bearbeiten direkt in der Liste:** Wer die Abrechnungen vom Steuerberater monatlich durchgeht, muss dafür nicht zum Mitarbeiter wechseln. Unter **Vorlagen & Stammdaten → Firma → Steuerberater → Lohnabrechnungen im System** hat jede Zeile denselben Stift neben dem Auge. Er öffnet dasselbe Fenster „Lohnabrechnung bearbeiten“. Nach dem Speichern zeigt die Zeile den neuen Bruttolohn und zum Beispiel „1 frühere Fassung“; Jahr, Monat, Steuerberater und Seite bleiben eingestellt.

## Sammel-PDF zuordnen (alle Mitarbeiter auf einmal)

Schickt der Steuerberater eine PDF mit den Abrechnungen aller Mitarbeiter, geht es schneller unter **Vorlagen & Stammdaten → Firma → Steuerberater → Lohnabrechnungen im System** mit „Sammel-PDF zuordnen“.

1. Die PDF auf das Fenster ziehen. Die KI liest sie („KI liest die PDF …“) und trägt Monat und Jahr ein, wenn sie in der PDF stehen.
2. Links steht je gefundener Abrechnung eine Zeile mit Mitarbeiter, Seiten und Bruttolohn, markiert mit „Vorschlag der KI. Bitte prüfen.“ Ein Klick in eine Zeile zeigt rechts ihre erste Seite.
3. Unter jeder Auswahl steht, welcher Name in der PDF steht, zum Beispiel „In der PDF: Max Mustermann“. Bitte vergleichen: Eine falsch zugeordnete Lohnabrechnung landet sonst in der Akte eines anderen. Findet die KI einen Namen nicht bei den Mitarbeitern, steht dort gelb „In der PDF: Erika Musterfrau. Bitte Mitarbeiter wählen.“ Ausgeschiedene Mitarbeiter stehen in der Auswahl unten unter „Ausgeschieden“, etwa für die letzte Abrechnung nach dem Austritt. Hat jemand für den Monat schon eine Lohnabrechnung, wird seine Zeile nicht mitgespeichert; das steht in der Zeile.
4. Zeilen lassen sich entfernen, mit „Zeile hinzufügen“ trägt man fehlende selbst ein. Jeder Mitarbeiter darf nur einmal vorkommen, jede Seite nur bei einem.
5. „5 Lohnabrechnungen speichern“ legt alle zusammen ab oder keine. Jeder Mitarbeiter bekommt nur seine Seiten in seine Akte.

Ohne KI-Schlüssel kommt nur eine leere Zeile; dann trägt man alles selbst ein.

Die Erfolgsanalyse (Finanzen & Controlling → Erfolgsanalyse) listet unter den Kennzahlen, welche Lohnabrechnungen fehlen, mit Monat und Namen. Eintragen können sie nur Admins: „Nachtragen“ öffnet dasselbe Fenster mit Mitarbeiter und Monat schon eingetragen. „Kein Lohn in diesem Monat“ nimmt den Eintrag aus der Liste, zum Beispiel bei unbezahltem Urlaub; mit „Rückgängig“ in der Meldung kommt er zurück. Hat ein vergangenes Jahr gar keine Lohnabrechnung, steht dort nur ein Satz und der Knopf „Lohnabrechnung nachtragen“.

## Produktive Stunden des Geschäftsführers

Der Geschäftsführer hat meist kein Zeitkonto. Damit der Stundensatz-Rechner trotzdem weiß, wie viele Stunden er Kunden berechnen kann, trägt man bei ihm im Bereich **Geschäftsführer** unter dem Wunschlohn ein, wie viele Stunden pro Woche er selbst produktiv arbeitet (Baustelle, Werkstatt), 0 bis 80. Leer heißt „keine Angabe“. „Angeben“ bzw. „Ändern“ im Stundensatz-Rechner öffnet genau dieses Feld. Der Rechner verteilt sie auf Montag bis Freitag, lässt Feiertage weg und zieht Urlaub und Krankheit ab. Bürozeit steckt darin schon nicht, deshalb rechnet er für ihn keine internen Stunden ab. Ohne Angabe rechnet er mit 8 Stunden je Werktag und erinnert daran. Bei allen anderen Personen gibt es das Feld nicht.

## Lohnart

- **Stundenlohn:** wie bisher. Bei bestehenden Mitarbeitern pflegt man ihn im Reiter „Stundenlohn-Verlauf“, auch rückwirkend.
- **Fester Monatslohn:** Brutto im Monat, jeden Monat gleich. Pflichtfeld, mehr als 0 €.
- **Minijob-Grenze:** nur bei Anstellungsart Minijob wählbar. Die Person bekommt in jedem Monat genau die Minijob-Grenze, die unter Firma → Lohn-Stammdaten → Minijob-Grenze für diesen Monat eingetragen ist (2026: 603 € im Monat). Steigt die Grenze, gilt ab dem neuen Monat automatisch der neue Betrag. Ist die Anstellungsart nicht mehr Minijob, verlangt das Programm vor dem Speichern eine andere Lohnart.

Bei Geschäftsführern gibt es keine Lohnart: Der Stundensatz-Rechner rechnet dort mit dem Wunschlohn.

Unter **Konditionen** zeigt die Mitarbeiter-Ansicht bei festem Monatslohn und Minijob-Grenze den Betrag im Monat statt des Stundenlohns.

## Keine verkaufbaren Stunden

Der Schalter „Keine verkaufbaren Stunden (z. B. Büro)“ ist für Leute, die nur im Büro arbeiten. Der Stundensatz-Rechner zählt ihre Stunden nicht als Stunden, die man Kunden berechnen kann; ihr Lohn zählt trotzdem zu den Lohnkosten. Der Stundensatz steigt dadurch. Zeiterfassung und Zeitkonto ändern sich nicht.

## Minijob-Grenze pflegen

Unter **Vorlagen & Stammdaten → Firma → Lohn-Stammdaten → Minijob-Grenze** steht je Zeile, ab wann welcher Betrag im Monat gilt. „Grenze eintragen“ schlägt den nächsten 1. Januar vor. Ändern über den Stift, Löschen über den Papierkorb mit Rückfrage. Frühere Monate rechnen weiter mit dem alten Betrag.

## Ehegattengehalt aus der Kasse

In den Kassen-Einstellungen (Kassenbuch, Zahnrad) wählt man unter „Wer bekommt das Gehalt?“ die Person, dazu den Tag im Monat. Den Betrag gibt man dort nicht mehr ein: Er kommt vom Mitarbeiter (fester Monatslohn oder Minijob-Grenze) und steht als „… € im Monat, laut Mitarbeiter“ darunter. Hat die Person keinen festen Monatslohn, sagt das Programm das und lässt nicht speichern.

Zu jeder Zahlung legt das Programm eine Lohnquittung an den Beleg im Kassenbuch. Ausdrucken, unterschreiben lassen und aufheben: Das Finanzamt erkennt ein Ehegattengehalt nur an, wenn es jeden Monat pünktlich gezahlt wird. Am sichersten ist eine Überweisung auf ein Konto, über das die Person selbst verfügt. Wurde ein Monat nicht gebucht, meldet das die Glocke unter „Finanzen“.
