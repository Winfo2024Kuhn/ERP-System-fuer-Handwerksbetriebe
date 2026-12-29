# Arbeitszeit, Urlaub und Feiertage

Damit die Zeiterfassung rechnen kann, braucht jeder Mitarbeiter eine Arbeitszeit (Soll-Stunden je Wochentag), einen Jahresurlaub und den Zugang zur Handy-App. Die Seiten dazu stehen unter **Vorlagen & Stammdaten → Mitarbeiter** und im Reiter **Zeiterfassung** („Zeitkonten“, „Feiertage“, „Urlaubsanträge“, „Lange Krankheit“). „Urlaubsanträge“ ist für jeden da, die anderen drei sehen nur Admins. Auch die Arbeitszeit beim Mitarbeiter sehen und ändern nur Admins.

## Mitarbeiter für die Zeiterfassung einrichten

Das können nur Admins.

1. **Vorlagen & Stammdaten → Mitarbeiter** → „Neuer Mitarbeiter“.
2. Wichtig für die Zeiterfassung:
   - „Abteilung(en)“: bestimmt, welche Tätigkeiten der Mitarbeiter in der App sieht, und welche Rechte er hat.
   - „Eintrittsdatum“: ab hier zählt das Soll.
   - „Jahresurlaub (Tage)“ (Pflicht).
   - „Geschäftsführer“: Geschäftsführer haben kein Soll und keinen Monatsabschluss; ihr Urlaub wird direkt eingetragen.
   - „Aktiv“: nur aktive Mitarbeiter können sich in der App anmelden.
   - „Arbeitszeit erfassen“ (voreingestellt): ausschalten für Personen, die nicht stempeln.
3. „Speichern“. Danach beim Mitarbeiter „Arbeitszeit einrichten“ wählen (siehe unten).

Abteilungen selbst legt ein Admin unter **Einstellungen → Abteilungen & Rechte → Abteilungen** an.

## Handy-App einrichten (QR-Code)

Beim Mitarbeiter (**Vorlagen & Stammdaten → Mitarbeiter**, Mitarbeiter öffnen) oben auf „Code erstellen“ klicken, bzw. auf „QR-Code“, wenn schon einer besteht. Der Dialog „QR-Code für die Handy-App“ zeigt den QR-Code und darunter den Code zum Abtippen („Code kopieren“, „Herunterladen“ speichert den QR-Code als Bild). Der Mitarbeiter öffnet die Handy-App, tippt „Kamera öffnen & QR-Code scannen“ und scannt den Code, oder er tippt „Code von Hand eingeben“. Danach bleibt er angemeldet; der Code läuft nicht ab. Den QR-Code sehen nur Admins und der Mitarbeiter selbst, und er lässt sich jederzeit wieder anzeigen.

**Als App aufs Handy legen:** Die Anmeldeseite der Handy-App zeigt die Anleitung unter „Als App aufs Handy legen“, umschaltbar zwischen iPhone und Android. Läuft die Seite schon als App, fehlt die Zeile.

iPhone (erst ablegen, dann in der App anmelden, weil sich die App die Anmeldung getrennt von Safari merkt):
1. Die Adresse der Handy-App in Safari öffnen.
2. „Teilen“ antippen (Quadrat mit Pfeil nach oben). Ist es nicht zu sehen, zuerst das Seitenmenü in der Adressleiste oder „…“ antippen und dort „Teilen“ wählen.
3. Nach unten scrollen und „Zu Home-Bildschirm hinzufügen“ antippen (auf manchen iPhones „Zum Home-Bildschirm“). Fehlt der Eintrag, ganz unten „Aktionen bearbeiten“ antippen.
4. „Als Web-App öffnen“ eingeschaltet lassen und „Hinzufügen“ antippen.
5. „Handwerkerprogramm“ vom Home-Bildschirm öffnen und dort den QR-Code scannen.

Android:
1. Die Adresse der Handy-App in Chrome öffnen.
2. Oben rechts die drei Punkte antippen.
3. „Installieren und Verknüpfung erstellen“ antippen, dann „Installieren“ (in manchen Versionen „App installieren“ oder „Zum Startbildschirm hinzufügen“).
4. „Handwerkerprogramm“ vom Startbildschirm öffnen und anmelden.

Handy verloren oder Code in falschen Händen: im selben Dialog „Neuen Code erstellen“ klicken und die Rückfrage bestätigen. Der alte Code gilt sofort nicht mehr. Ein Handy, das noch mit dem alten Code angemeldet war, meldet sich ab und zeigt „Dieses Handy ist abgemeldet. Bitte im Büro einen neuen QR-Code holen und scannen.“ Bei manchen Codes zeigt das Programm den Code nur einmal direkt nach dem Erstellen an; dann steht im Dialog, dass er jetzt notiert oder gleich am Handy eingegeben werden sollte. Wird ein Code später nicht mehr angezeigt, hilft „Neuen Code erstellen“.

Die Adresse der Handy-App steht unter **Einstellungen → Zeiterfassung → Link und QR-Codes**. Auf dem Startbildschirm heißt die App „Handwerkerprogramm“. Steht auf einem iPhone noch der alte Name „Zeiterfassung“, die App vom Startbildschirm entfernen und im Browser neu zum Home-Bildschirm hinzufügen.

## Arbeitszeit-Vorlagen anlegen

Nur Admins: Unter **Zeiterfassung → Zeitkonten**, Karte „Arbeitszeit-Vorlagen“ → „Neue Vorlage“:
- „Bezeichnung“, z. B. „Werkstatt Vollzeit“,
- Stunden für „Montag“ bis „Sonntag“,
- optional „Spätestes Ende“: Läuft eine Buchung darüber hinaus, beendet das Programm sie automatisch und meldet das in der Glocke („Kein Feierabend gestempelt“).

Eine geänderte Vorlage gilt nicht von selbst: Nach dem Speichern öffnet sich „Vorlagenänderung übernehmen“. Dort „Gültig ab“ wählen, bei den betroffenen Mitarbeitern „Vorschau“ laden, anhaken und „Für Auswahl speichern“. Eine Vorlage, die schon einmal jemandem zugewiesen war, lässt sich nicht mehr löschen.

## Arbeitszeit eines Mitarbeiters ändern

Nur Admins: Unter **Zeiterfassung → Zeitkonten**, Karte „Mitarbeiter mit Zeitkonto“, beim Mitarbeiter „Arbeitszeit bearbeiten“ (oder beim Mitarbeiter selbst „Arbeitszeit einrichten“):

1. „Gültig ab“ wählen.
2. Eine Vorlage wählen oder „Individuelle Arbeitszeit“ und die Stunden je Wochentag eintragen.
3. „Vorschau laden“ – sie zeigt je Monat, wie sich das Soll ändert.
4. „Speichern“.

Ab dem Stichtag gilt die neue Arbeitszeit, frühere Zeiten bleiben erhalten. Abgeschlossene Monate ändern sich nie; liegt ab dem Stichtag schon ein abgeschlossener Monat, einen späteren Tag wählen oder den Monat erst wieder öffnen. Schon gebuchte Urlaubs- und Krankheitsstunden passen sich nicht an.

Ausschalten lässt sich die Arbeitszeit beim Mitarbeiter mit „Arbeitszeit ausschalten“; die bisherigen Stunden bleiben erhalten.

## Feiertage

Unter **Zeiterfassung → Feiertage** (nur Admins) stehen die Feiertage des gewählten Jahres für das Bundesland aus den Firmendaten (**Vorlagen & Stammdaten → Firma → Firmendaten → Name und Anschrift**, Feld „Bundesland“). Dort schlägt das Programm das Bundesland anhand der Postleitzahl vor („Übernehmen“) und zeigt aufklappbar, welche Feiertage damit gelten. Die gesetzlichen Feiertage lädt das Programm selbst. Nach einem Wechsel des Bundeslands rechnet es alle noch nicht abgeschlossenen Monate neu; abgeschlossene Monate bleiben unverändert.

Je Feiertag kannst du:
- „Halber Tag“ einschalten: Der Tag bleibt ein Arbeitstag mit vollem Soll, gutgeschrieben wird die Hälfte (z. B. Heiligabend, Silvester).
- „Gilt bei uns“ ausschalten: für Feiertage, die nur in einem Teil des Bundeslands gelten (z. B. Mariä Himmelfahrt). Der Tag zählt dann als normaler Arbeitstag und ist mit „Abgeschaltet“ markiert.
- mit „Neuer Feiertag“ einen Betriebsfeiertag anlegen (Datum, Bezeichnung, optional halber Tag). Eigene Feiertage lassen sich wieder löschen, gesetzliche nur abschalten.

„Feiertage neu generieren“ lädt das angezeigte und das folgende Jahr neu; eigene Feiertage und Einstellungen wie „Halber Tag“ oder „Abgeschaltet“ bleiben erhalten.

Feiertage zählen im Zeitkonto als bezahlter Tag mit dem vollen Tagessoll. An Feiertagen lässt sich kein Urlaub buchen, und sie zählen nicht als Urlaubstage.

## Urlaub beantragen (PC)

Unter **Zeiterfassung → Urlaubsanträge** oder oben rechts im Benutzermenü „Urlaub beantragen“. Das geht auch ohne das Recht „Zeiterfassung im Menü sehen“. Admins wählen oben „Meine Anträge“. Links steht der Resturlaub, darunter, was davon aus dem Vorjahr stammt.

1. Art wählen: „Urlaub“, „Zeitausgleich“, „Fortbildung“ oder „Krankheit“.
2. „Von“ und „Bis“, wenn nötig eine Bemerkung. Bei Urlaub steht sofort da, was er kostet, zum Beispiel „Kostet 8 Urlaubstage, danach bleiben 12“. Reicht der Resturlaub nicht, ist „Antrag stellen“ gesperrt.
3. „Antrag stellen“. Der Antrag geht an die Admins. Sie genehmigen ihn oder lehnen ihn ab.

Unter „Meine Anträge“ stehen alle deine Anträge, auch vergangene und die aus der Handy-App. Oben filterst du nach „Offen“, „Genehmigt“, „Abgelehnt“ und „Storniert“. Die Entscheidung meldet auch die Glocke unter „Meine Anträge“. Ist der Urlaub genehmigt, führt „Abwesenheit einstellen“ zur [automatischen Antwort](email-center.md) für diese Tage.

**Zurückziehen** (gilt am PC und in der Handy-App):

- Offener Antrag: „Zurückziehen“, Rückfrage bestätigen. Er ist sofort storniert.
- Genehmigter Antrag: „Zurückziehen beantragen“. Er bleibt bestehen, bis ein Admin zustimmt. Solange steht „Zurückziehen beantragt“ daneben. Die Entscheidung kommt über die Glocke.

Dafür muss dem Benutzer ein Mitarbeiter zugeordnet sein (Benutzermenü → „Benutzer verwalten“, macht ein Admin).

## Urlaub beantragen (Handy)

In der Handy-App „Abwesenheit beantragen“:
1. Art wählen: „Urlaub“, „Krankheit“, „Fortbildung“ oder „Zeitausgleich“.
2. „Vom (Erster Tag)“ und „Bis (Letzter Tag)“, optional eine Bemerkung.
3. Senden, z. B. mit „Antrag senden“.

Bei Urlaub zeigt die App vorher die übrigen Urlaubstage; reichen sie nicht, lässt sich nicht senden. Unter „Meine Anträge“ stehen alle Anträge mit denselben Filtern wie am PC, ältere holt „Mehr laden“. Zurückziehen geht genauso wie am PC, braucht aber Verbindung.

Entscheidet ein Admin über einen Antrag, bekommt der Mitarbeiter eine Push-Nachricht aufs Handy (wenn er Benachrichtigungen erlaubt hat). Zusätzlich steht die Entscheidung in der Handy-App unter der Glocke oben rechts neben dem Zahnrad. Dort sammelt die App alle Nachrichten, auch die Warnung vor verfallendem Resturlaub. Mit „Gelesen“ verschwindet eine Nachricht aus der Liste.

Im Urlaub krank geworden? In der Handy-App einen Antrag „Krankheit“ für diese Tage stellen und das Attest im Büro abgeben. Dann kommen die Urlaubstage zurück.

## Urlaubsanträge genehmigen oder ablehnen

Das macht ein Admin. Unter **Zeiterfassung → Urlaubsanträge**, Ansicht „Genehmigen“, zeigt die Auswahl oben zuerst „Offene Anträge“; umschaltbar auf „Genehmigte Anträge“, „Abgelehnte Anträge“ und „Stornierte Anträge“. Bei vielen Anträgen holt „Mehr laden“ am Ende der Liste die nächsten 25. Jeder Antrag zeigt Art, Name, Zeitraum, Jahresurlaub und Bemerkung. „Genehmigen“ oder „Ablehnen“ wählen und bestätigen. Die Glocke oben rechts meldet den Admins neue Anträge.

Möchte jemand genehmigten Urlaub zurückziehen, steht das darüber unter „Möchten zurückziehen“. „Zurückziehen genehmigen“ storniert den Antrag und löscht die Tage aus dem Kalender, auch schon vergangene. „Ablehnen“ lässt alles, wie es ist. Der Mitarbeiter bekommt Bescheid.

Beim Genehmigen bucht das Programm für jeden Tag, an dem der Mitarbeiter laut Arbeitszeit Sollstunden hat, die Abwesenheit mit dem Tagessoll – also auch den Samstag, wenn samstags gearbeitet wird. Feiertage und freie Tage (z. B. ein freier Mittwoch) kosten keinen Urlaub. Geschäftsführer ohne Arbeitszeit: Montag bis Freitag. Läuft für den Mitarbeiter gerade eine lange Krankheit, weist ein gelber Kasten darauf hin. Liegen in einem Krankheitsantrag Urlaubstage, fragt das Programm „Liegt ein Attest vor?“: „Ja, Urlaub zurückgeben“ macht daraus Krankheitstage und der Resturlaub steigt wieder, bei „Nein, Urlaub bleibt“ zählen die Tage weiter als Urlaub. Hat der Mitarbeiter für einen der Tage keine Arbeitszeit oder liegt ein Tag in einem abgeschlossenen Monat, klappt das Genehmigen nicht; das Programm sagt dann, woran es liegt.

## Genehmigten Urlaub zurücknehmen

Als Admin geht das auch ohne Anfrage des Mitarbeiters: Unter **Zeiterfassung → Urlaubsanträge** hat jeder offene und genehmigte Antrag den Knopf „Stornieren“. Nach der Rückfrage bekommt der Antrag den Stand „Storniert“, und alle Urlaubstage, die er im Kalender eingetragen hat, werden gelöscht. Der Resturlaub steigt entsprechend. Liegt ein Urlaubstag in einem abgeschlossenen Monat, zuerst den Monat wieder öffnen.

## Resturlaub

Resturlaub = Jahresurlaub plus Rest aus dem Vorjahr minus verfallene Tage minus genehmigte Urlaubstage des Jahres plus Urlaubs-Korrekturen. Offene Anträge zählen noch nicht. Ein halber Urlaubstag zählt als 0,5 Tage, auch Korrekturen dürfen halbe Tage sein. Er steht in **Zeiterfassung → Kalender** („Resturlaub“), bei offenen Anträgen unter **Zeiterfassung → Urlaubsanträge** (Stand zum ersten Urlaubstag) und in der Handy-App unter „Saldenauswertung“ und im Urlaubsantrag.

Der Jahresurlaub folgt dem Bundesurlaubsgesetz:

- Gesetzlicher Mindesturlaub sind 24 Werktage bei einer 6-Tage-Woche, also 20 Tage bei 5 und 16 Tage bei 4 Arbeitstagen. Die Arbeitstage kommen aus der Arbeitszeit des Mitarbeiters (Tage mit Soll-Stunden), ohne Arbeitszeit gilt die 5-Tage-Woche. Liegt der Jahresurlaub darunter, gilt das Minimum.
- Wer spätestens am 1. Juli anfängt, erfüllt die Wartezeit von sechs Monaten (§ 4 BUrlG) noch im selben Jahr und bekommt den vollen Jahresurlaub – auch den Teil über dem gesetzlichen Minimum, solange Arbeits- oder Tarifvertrag nichts anderes sagen.
- Wer später anfängt, bekommt ein Zwölftel des Jahresurlaubs je vollem Beschäftigungsmonat bis zum 31.12. Bruchteile ab einem halben Tag werden auf einen ganzen Tag aufgerundet, kleinere auf einen halben Tag (§ 5 Abs. 2 BUrlG).
- Sehen Arbeits- oder Tarifvertrag auch bei Eintritt bis 1. Juli Zwölftel vor, unter **Einstellungen → Zeiterfassung → Urlaub im Eintrittsjahr** „Immer anteilig“ wählen. Dann gibt es ein Zwölftel je Monat, bei Eintritt bis 1. Juli aber mindestens den gesetzlichen Mindesturlaub.
- Beispiele bei 30 Tagen Jahresurlaub und 5-Tage-Woche: Eintritt 15.03. → 30 Tage („immer anteilig“: 22,5 → 23); Eintritt 01.06. → 30 Tage („immer anteilig“: 17,5 → 18, angehoben auf 20); Eintritt 01.08. → 12,5 → 13 Tage.
- Die Arbeitstage je Woche nimmt das Programm aus der Arbeitszeit des Jahres; gibt es mehrere, zählt die höchste.
- Ausscheiden im Jahr und Urlaub, den ein früherer Arbeitgeber im selben Jahr schon gewährt hat (§ 6 BUrlG), rechnet das Programm nicht. Diese Tage als Urlaubs-Korrektur abziehen.

Der Kalender, die Handy-App und **Mitarbeiter → Konditionen** zeigen neben dem Anspruch, warum er abweicht („anteilig wegen Eintritt am …“, „gesetzlicher Mindesturlaub“). Der Info-Button dort erklärt die Regeln.

Ein neuer Urlaubsantrag wird gegen den Resturlaub geprüft: Tage bis zum Verfallstag dürfen den Rest aus dem Vorjahr nutzen, Tage danach nur den Jahresurlaub.

### Rest aus dem Vorjahr

Was am Jahresende übrig ist, nimmt das Programm von selbst ins neue Jahr mit (erstmals ins Jahr nach dem Update). Urlaub im neuen Jahr zählt zuerst gegen diesen Rest. Wie lange er gilt, steht unter **Einstellungen → Zeiterfassung → Resturlaub ins neue Jahr**: Voreingestellt ist die gesetzliche Regel, nach dem 31. März verfällt der nicht genommene Rest. Der Betrieb kann einen anderen Tag wählen oder „Resturlaub verfällt nicht“ einstellen. Ein Tag vor dem 31. März ist nur erlaubt, wenn der Tarifvertrag das vorsieht; das Programm fragt dann vor dem Speichern nach. Der Rest wird immer neu ausgerechnet: Wer im alten Jahr Urlaub nachträgt oder den Jahresurlaub ändert, ändert damit auch den Übertrag. Wurde im alten Jahr mehr genommen als da war, ist der Übertrag 0 – abgezogen wird nichts. Gesetzlich verfällt Resturlaub nur, wenn die Mitarbeiter vorher rechtzeitig darauf hingewiesen wurden; die Handy-App erinnert zwei Monate vor dem Verfallstag unter der Glocke.

Stimmt der ausgerechnete Rest nicht (z. B. weil früher auf Papier geplant wurde), unter **Mitarbeiter → Konditionen → Resturlaub aus dem Vorjahr** den richtigen Wert eintragen. „Wieder ausrechnen lassen“ nimmt den Handwert zurück. Beides können nur Admins; alle anderen sehen den Wert nur.

## Lange Krankheit

Das sieht und ändert nur ein Admin. Unter **Zeiterfassung → Lange Krankheit** behält er längere Krankheiten im Blick. Zuerst zahlt der Betrieb 42 Tage weiter Lohn („Lohnfortzahlung durch den Betrieb“), danach zahlt die Krankenkasse („Krankengeld der Krankenkasse“). Kommt der Mitarbeiter schrittweise zurück, folgt die „Wiedereingliederung“. Die Krankheitstage trägt das Programm selbst ein: jeden Arbeitstag bis heute, auch rückwirkend ab dem Beginn. Ganze Feiertage, freie Tage und abgeschlossene Monate lässt es aus. Tage mit einer anderen Abwesenheit, etwa Urlaub, bleiben, wie sie sind. An den eingetragenen Tagen entstehen keine Minusstunden. Während der Wiedereingliederung wird normal gestempelt.

Jede Karte zeigt fünf Schritte: „Krank gemeldet“, „Betrieb zahlt Lohn“, „Krankenkasse zahlt“, „Langsam zurück“ (nur falls nötig) und „Wieder da“. Der aktuelle Schritt ist rot. Darunter steht unter „Jetzt dran“, was als Nächstes zu tun ist. Oft ist es „Nichts zu tun“.

Ist jemand seit vier Wochen krank und noch nicht hier eingetragen, steht er oben auf der Seite und in der Glocke. „Neue lange Krankheit“ öffnet dann das Formular mit Name und Beginn.

1. „Neue lange Krankheit“: Mitarbeiter und „Beginn“ wählen. „Lohnfortzahlung bis“ schlägt das Programm vor. In die interne Notiz keine Diagnosen eintragen. Der Beginn darf höchstens zwei Jahre zurück und ein Jahr voraus liegen. Nach dem Speichern klappt die Karte auf. Fehlen Krankheitstage in einem abgeschlossenen Monat, steht das dort.
2. Am letzten Tag der Lohnfortzahlung erscheint auf der Karte „Auf Krankengeld umstellen“. Der Knopf bleibt, bis umgestellt ist; ab dem Tag danach steht auf der Karte „Lohnfortzahlung vorbei“. Im Fenster ist unter „Krankengeld ab“ schon der Tag nach dem Ende der Lohnfortzahlung eingetragen. Wenn nötig ändern, dann „Umstellen“ wählen.
3. Für die Wiedereingliederung unter „Details“ im „Stufenplan“ die Stunden pro Tag eintragen; sie ersetzen dann das Tagessoll. Das geht auch schon vor Ablauf der 42 Tage. Der Abschnitt, der gerade läuft, endet automatisch am Tag vor der neuen Zeile. Zwischen zwei Abschnitten darf kein Tag frei bleiben, sonst lehnt das Programm die Zeile ab. Löschst du die letzte Zeile wieder, läuft der Abschnitt davor weiter: die Lohnfortzahlung bis zu ihrem Stichtag, Krankengeld und die vorige Zeile im Stufenplan ohne festes Ende.
4. Zum Schluss auf „Wieder voll im Einsatz“ klicken, den „Ersten Arbeitstag“ wählen (vorgeschlagen ist heute) und „Krankmeldung abschließen“. Der Tag davor ist der letzte Krankheitstag; das Fenster zeigt ihn an. Geplante Abschnitte danach fallen weg. Muss dabei ein automatisch eingetragener Krankheitstag in einem abgeschlossenen Monat weg, geht das Abschließen erst, wenn der Monat wieder offen ist. Liegt noch Urlaub in der Krankheit, erinnert ein gelber Kasten daran, ihn zuerst zurückzugeben, wenn ein Attest vorliegt. Sind Krankheitstage nach der Lohnfortzahlung noch nicht auf Krankengeld umgestellt, weist ein gelber Kasten darauf hin: erst umstellen, sonst stehen sie beim Steuerbüro als normale Krankheit.

**Urlaub in der Krankheit:** Liegen Urlaubstage in der langen Krankheit, steht das auf der Karte und in der Glocke. Liegt dir das Attest vor, klicke auf „Attest liegt vor, Urlaub zurückgeben“ und bestätige. Aus den Urlaubstagen werden Krankheitstage, und der Resturlaub steigt wieder. Kommt in derselben Krankheit noch mehr Urlaub, gibt das Programm ihn auch zurück. Ohne Attest bleibt der Urlaub verbraucht (§ 9 Bundesurlaubsgesetz).

**Gespräch zur Rückkehr:** Wer in einem Jahr über sechs Wochen krank ist, muss ein Gespräch zur Rückkehr angeboten bekommen (§ 167 SGB IX). Die Karte und die Glocke erinnern daran. „Gespräch angeboten“ merkt sich nur das heutige Datum, es geht keine Nachricht raus.

Die Glocke meldet den Admins außerdem, wenn die Lohnfortzahlung bald endet und wenn umgestellt werden muss. Ein Klick öffnet die passende Karte.

Zu früh abgeschlossen? Oben „Abgeschlossen“ wählen und unter „Details“ auf „Doch noch krank“ klicken. Einen weggefallenen Stufenplan trägst du danach neu ein. Eine Krankmeldung, die es gar nicht geben sollte, nimmst du mit „Zurücknehmen“ zurück. Die automatisch eingetragenen Krankheitstage werden dabei gelöscht, und zurückgegebener Urlaub zählt wieder als Urlaub.

Die Auswahl oben zeigt „Läuft noch“, „Abgeschlossen“ oder „Zurückgenommen“. Umstellen muss ein Admin selbst, das Programm macht es nicht automatisch.
