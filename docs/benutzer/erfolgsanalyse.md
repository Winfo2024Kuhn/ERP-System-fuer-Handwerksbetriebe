# Erfolgsanalyse

Unter **Finanzen & Controlling → Erfolgsanalyse** steht, wie der Betrieb gerade dasteht. Alle Beträge sind netto, ohne Umsatzsteuer. Ausnahme: Ist unter „Firma“ [Kleinunternehmer](einstellungen.md#firmendaten-pflegen) eingestellt, zählen Eingangsrechnungen, Kassenbons und Barausgaben mit Umsatzsteuer, für alle Jahre. Gerechnet wird mit echtem Geld: Umsatz aus gestellten Kundenrechnungen (netto) minus Skonto und Nachlässe, bezahlte Eingangsrechnungen, Kassenbons und Barausgaben, gezahlte Löhne und feste Kosten. Stunden mal Stundensatz zählen hier nicht, das bleibt Sache der Nachkalkulation je Projekt.

Was nach allen Ausgaben im Betrieb übrig bleibt, heißt hier **„Bleibt übrig“**. Steuern sind davon noch nicht abgezogen. Die Zahl ist ein schneller Überblick und ersetzt nicht die Auswertung des Steuerberaters.

Oben „Geschäftsjahr“ und „Monat“ wählen und „Filtern“. Ohne Monat gilt das ganze Jahr. Im laufenden Jahr zählen nur die Monate bis heute, damit feste Kosten künftiger Monate nicht schon jetzt abgezogen werden.

## Kennzahlen

Oben stehen „Bleibt übrig“, „Umsatz (netto)“ und „Ausgaben“, darunter die Ausgaben einzeln (Einkauf, Kassenbons & Barausgaben, Löhne, Feste Kosten). Haben Kunden Skonto oder einen Nachlass abgezogen, steht oben zusätzlich „Skonto & Nachlässe“. Das „i“ an „Bleibt übrig“, Skonto & Nachlässen, Kassenbons & Barausgaben, Löhnen und festen Kosten erklärt, woher die Zahl kommt.

- **Bleibt übrig:** Umsatz (netto) minus Skonto & Nachlässe und Ausgaben, vor Steuern. Belege, die noch nicht geprüft sind, fehlen.
- **Umsatz (netto):** alle Kundenrechnungen, die gebucht oder verschickt sind. Jede zählt mit ihrem Nettobetrag im Monat des Rechnungsdatums, auch wenn sie noch nicht bezahlt ist. Gutschriften ziehen ab. Wird eine Rechnung storniert, zieht die Stornorechnung den Betrag im Monat des Stornos wieder ab. Die Summe eines Monats ist dieselbe wie die „Gesamtsumme“ in der [Rechnungsübersicht](rechnungen.md#wo-sehe-ich-alle-rechnungen) für diesen Monat. Welche Rechnungen noch nicht bezahlt sind, steht unter „Offene Posten“. Das „i“ am Diagramm „Entwicklung: Umsatz und was übrig bleibt“ erklärt das ebenfalls; die Linien dort zeigen den Umsatz netto.
- **Skonto & Nachlässe:** was Kunden bei der Zahlung abgezogen haben, netto: Skonto und Beträge, die du erlassen hast (siehe [Kundenrechnung als bezahlt markieren](offene-posten-und-mahnungen.md#kundenrechnung-als-bezahlt-markieren)). Der Umsatz bleibt so hoch wie berechnet; der Abzug zählt im Monat, in dem der Kunde gezahlt hat. Ohne Abzüge fehlt die Karte.
- **Einkauf:** bezahlte Eingangsrechnungen.
- **Kassenbons & Barausgaben:** geprüfte [Belege](belege.md) und Ausgaben aus der [Kasse](kasse.md), zu denen es keine Lieferantenrechnung im Programm gibt, zum Beispiel Tanken oder Baumarkt.
  - Jeder Beleg zählt mit seinem Nettobetrag im Monat des Belegdatums, bei gemischten Bons nur der Anteil für die Firma. Gutschriften ziehen ab.
  - Steht die Rechnung schon beim Lieferanten, zählt sie unter „Einkauf“, sobald sie bezahlt ist.
  - Dieselbe Ausgabe erkennt das Programm an der Verknüpfung oder daran, dass Lieferant, Nummer und Betrag gleich sind. Dann zählt sie nur einmal.
  - Doppelt zählen kann eine Ausgabe, wenn am Bon kein Lieferant eingetragen ist und die Rechnung noch einmal per E-Mail kommt, oder wenn die Rechnung später mit eigener Nummer kommt, zum Beispiel ein Tankbon und danach die Sammelrechnung der Tankkarte, oder ein bar bezahlter Lieferschein und danach die Rechnung dazu.
  - Nicht dabei sind ungeprüfte, noch nicht bezahlte und stornierte Belege, Löhne, Privatentnahmen und Geld zwischen Kasse und Bank.
- **Top 10 Kunden:** zusammengerechnet aus Rechnungen fertiger Projekte und Rechnungen ohne Projekt. Spalte „Umsatz (netto)“, danach ist die Liste zuerst sortiert. „Ergebnis laut Nachkalkulation“ zieht vom Nettopreis der fertigen Projekte die gebuchten Stunden mal Stundensatz, das Material sowie Skonto und Nachlässe ab, gerechnet wie das „Ergebnis“ [im Projekt](projekte.md#was-zeigt-ein-projekt). Es zählt immer das ganze Projekt, auch wenn nur ein Monat gewählt ist. Das ist ein kalkulierter Wert und lässt sich nicht zu „Bleibt übrig“ dazurechnen.
- **Löhne** sieht nur, wer Löhne sehen darf (Admin, Geschäftsführer oder Abteilung mit „Darf Löhne & Lohnabrechnungen sehen“). Alle anderen sehen „Nur mit Recht auf Löhne sichtbar“; „Bleibt übrig“ und „Ausgaben“ fehlen dann ebenfalls.
- Fehlen Lohnabrechnungen, steht darunter eine Liste; nachtragen kann nur ein Admin (siehe [Mitarbeiter & Lohn](mitarbeiter-lohn.md)).

## Feste Kosten ohne Rechnung

Miete, Versicherungen, Kfz-Steuer, Bankgebühren und Ähnliches gehen oft vom Konto ab, ohne dass eine Rechnung oder ein Kassenbon ins Programm kommt. Damit „Bleibt übrig“ trotzdem stimmt, trägt man sie einmal ein:

1. Auf die Karte **Feste Kosten** klicken (oder, solange noch nichts eingetragen ist, im gelben Hinweis „Feste Kosten fehlen noch. ‚Bleibt übrig‘ ist dadurch zu hoch.“ auf „Jetzt eintragen“). Es öffnet sich „Was zahlst du regelmäßig ohne Rechnung?“.
2. Einen Schnellknopf wählen (Miete, Versicherungen, Kfz-Steuer …) oder „Eigene …“. Es erscheint eine neue Zeile.
3. „Wofür“, „Betrag“, „Wie oft“ (jeden Monat, alle 3 Monate, einmal im Jahr), „Ab“ und bei Bedarf „Bis“ ausfüllen. Ohne Ende steht „läuft weiter“.
4. „Speichern“ in der Zeile. Gespeicherte Zeilen zeigen „Gespeichert“; ändert man etwas, erscheint „Speichern“ wieder.

Beträge alle 3 Monate oder einmal im Jahr verteilt das Programm gleichmäßig auf die Monate. Unten im Fenster steht „Zusammen: ca. … im Monat“. Löschen geht über den Papierkorb, mit Rückfrage. Schließt man das Fenster mit ungespeicherten Zeilen, fragt das Programm nach.

**Strom, Tanken oder Telefon** nicht eintragen, wenn die Rechnung oder der Kassenbon dafür schon im Programm ist. Sonst zählen sie doppelt.

### Vorschläge vom Steuerberater

Liegt eine Summen- und Saldenliste des Steuerberaters im Programm, stehen im Fenster unter „Vorschläge von deinem Steuerberater“ die Konten daraus, zum Beispiel „bis November: 5.500,00 € → ca. 500,00 € im Monat“. „Speichern“ legt den Betrag als monatliche Kosten ab Januar an. Bei Konten, die meist als Rechnung kommen, steht „Kommt meist als Rechnung oder Kassenbon. Nur speichern, wenn beides nicht im Programm ist.“ Übernommene Konten verschwinden aus den Vorschlägen.

Die festen Kosten zählen auch im [Stundensatz-Rechner](stundensatz-rechner.md): Hat eine Kostengruppe weder einen Wert aus der BWA noch einen eigenen, nimmt er die festen Kosten des Jahres („aus deinen festen Kosten“).

## So stehst du gerade

Die Karte unter den Kennzahlen zeigt wie ein Kontoauszug den Umsatz („gestellte Rechnungen, netto“), was abging (Skonto & Nachlässe, falls es welche gibt, Material & Einkauf, Kassenbons & Barausgaben, Löhne, Feste Kosten) und was vor Steuern übrig bleibt: links der gewählte Monat (ohne Wahl der aktuelle), rechts das Jahr bis heute. Darunter:

- **Kommt noch rein:** Summe der offenen Kundenrechnungen, so wie sie der Kunde bezahlt („brutto“, bei Rechnungen ohne Umsatzsteuer der volle Betrag), egal aus welchem Jahr. Im Umsatz und in „Bleibt übrig“ sind sie schon enthalten; hier steht, wie viel Geld davon noch aufs Konto kommt.
- **Zum Vergleich: dein Steuerberater:** das Ergebnis aus seiner neuesten Auswertung des Jahres und daneben, was das Programm für dieselben Monate rechnet (zum Beispiel „bis November“). Ohne Recht auf Löhne steht nur der Wert des Steuerberaters da.

## Wer sieht die Erfolgsanalyse?

Der ganze Bereich „Finanzen & Controlling“ ist nur mit dem Abteilungsrecht „Darf „Finanzen & Controlling“ sehen“ sichtbar (Admins und der Geschäftsführer immer), siehe [Einstellungen](einstellungen.md#rechte-pro-abteilung).
