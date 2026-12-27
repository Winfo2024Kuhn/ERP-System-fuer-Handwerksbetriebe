# Monatsabschluss

So machst du den Monatsabschluss: Monat wählen, Stunden prüfen, Mitarbeiter markieren und „Monat jetzt abschließen“ klicken. Die Schritte im Einzelnen stehen weiter unten.

Unter **Zeiterfassung → Monatsabschluss** lassen sich die Monatsstunden mehrerer Mitarbeiter gemeinsam prüfen und abschließen. Die Seite sehen nur Admins. Dein Benutzer muss mit einem aktiven Mitarbeiter verknüpft sein (Benutzermenü → „Benutzer verwalten“), denn dessen Name steht im Verlauf. Das frühere Abteilungsrecht „Monate abschließen und wieder öffnen“ gibt es nicht mehr. Wer kein Admin ist, sieht im Zeiterfassungs-Kalender nur, ob ein Monat noch offen oder schon abgeschlossen ist.

Geschäftsführer und Mitarbeiter ohne Zeiterfassung haben keinen Monatsabschluss.

## Ab wann abgeschlossen werden muss

Die Glocke erinnert unter „Zeiten prüfen“ an Monate, die noch nicht abgeschlossen sind. Hat der Betrieb die Zeiterfassung erst später eingeführt, unter **Einstellungen → Zeiterfassung → Start der Zeiterfassung** im Feld „Zeiterfassung eingeführt am“ das Datum eintragen. Monate davor müssen dann nicht mehr abgeschlossen werden; der Monat des Einführungstags selbst schon. Ohne Datum gilt das Eintrittsdatum bzw. die erste Buchung jedes Mitarbeiters.

## Zeiten prüfen und auswählen

1. Monat und Jahr wählen. Beim Öffnen ist der letzte vergangene Monat eingestellt.
2. Bei Bedarf nach Mitarbeiter, Abteilung oder Status („Noch offen“ / „Abgeschlossen“) filtern.
3. Die Stunden prüfen. Die Tabelle zeigt je Mitarbeiter **Arbeit**, **Urlaub**, **Krankheit**, **Zeitausgleich**, **Feiertage**, **Korrektur** (von Hand im Büro nachgetragene Stunden), **Gesamt**, **Soll** und **Differenz**. Die Spalte **Sonstige** erscheint nur, wenn es dort Stunden gibt. Das sind Fortbildungen und ältere Abwesenheiten, die beim Abschluss noch nicht aufgeteilt wurden. **Gesamt** ist die Summe aus Arbeit, Urlaub, Krankheit, Sonstige, Feiertagen und Korrekturen. **Zeitausgleich** zählt nicht dazu: Er baut Überstunden ab und steht nur zur Information in der Tabelle. Bei älteren abgeschlossenen Monaten steckt Zeitausgleich, der damals noch ins Gesamt zählte, unter **Sonstige**, damit die Summe aufgeht. **Differenz** ist Gesamt minus Soll.
4. Einzelne Mitarbeiter markieren oder das Auswahlkästchen im Tabellenkopf verwenden. Die Gesamtauswahl und die Summenzeile („Alle gefilterten Mitarbeiter“) beziehen sich auf **alle gefilterten Mitarbeiter**, auch auf weiteren Seiten.

Ein Wechsel von Monat oder Filter leert die Auswahl. Mehr als 500 Mitarbeiter müssen durch einen engeren Filter aufgeteilt werden. **Neu laden** lädt die Zahlen neu.

Ganz unten zeigt der **Jahresvergleich** (gewähltes Jahr gegen Vorjahr) Arbeitsstunden, Krankheitstage und Urlaubstage für alle zwölf Monate. Er übernimmt Jahr, Mitarbeiter und Abteilung, aber nicht den Statusfilter; noch offene Monate zählen mit ihrem aktuellen Stand mit. Über die Knöpfe „Alle 3 Charts“, „Arbeitsstunden“, „Krankheitstage“ und „Urlaubstage“ lässt sich die Ansicht umschalten.

## Gemeinsam abschließen

**Monat jetzt abschließen** öffnet eine Bestätigung mit Monat und Mitarbeiterzahl; mit **Abschließen** wird der geprüfte Stand festgehalten. Nur vergangene Monate lassen sich abschließen. Bereits abgeschlossene Monate werden bei einer Wiederholung nicht erneut abgeschlossen.

Das Ergebnis wird je Mitarbeiter unter „Ergebnis des Abschlusses“ angezeigt. Wenn ein Abschluss fehlschlägt, bleiben erfolgreiche Abschlüsse bestehen. Fehlgeschlagene Einträge bleiben ausgewählt, damit ihre Zeiten geprüft und der Abschluss erneut versucht werden kann.

In einem abgeschlossenen Monat lassen sich Zeitbuchungen am PC und von Hand gebuchte Abwesenheiten nicht mehr anlegen, ändern oder löschen. Muss doch noch etwas korrigiert werden, den Monat zuerst wieder öffnen.

Über **Verlauf anzeigen** (Verlaufs-Symbol in der Zeile) ist nachvollziehbar, wann und von wem der Monat abgeschlossen oder wieder geöffnet wurde. **Im Kalender prüfen** öffnet den passenden Mitarbeiter und Monat im Zeiterfassungs-Kalender. **Monat wieder öffnen** (Symbol mit offenem Schloss in der Zeile oder Knopf im Verlauf) hebt den Abschluss nach einer Rückfrage auf; der Monatsstand wird dann wieder aus den vorhandenen Zeiten berechnet.

## An das Steuerbüro übergeben

Im Bereich **DATEV für das Steuerbüro** auf derselben Seite werden die abgeschlossenen Monatsstände mit **Für DATEV exportieren** übergeben. Für Einrichtung und Ablauf siehe [DATEV-Export einrichten und verwenden](datev-lodas-export.md). Die dortige Vorprüfung und die bewusste Bestätigung ausgelassener Stunden gehören vor jeden Download. Ein Download bestätigt noch keinen Import beim Steuerbüro.

## Zahlen eingeben

Mengen und Beträge werden mit deutschem Dezimalkomma eingegeben, zum Beispiel `7,7`. Eine angezeigte Null wird beim Anklicken oder beim Erreichen mit der Tab-Taste geleert. Beim Tippen darf das Feld vorübergehend leer sein; vor dem Speichern benötigen Pflichtfelder eine gültige Zahl. Personalnummern und andere Kennnummern behalten ihre führenden Nullen.
