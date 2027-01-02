# Belege

Unter **Finanzen & Controlling → Belege** landet alles Gescannte und Hochgeladene, das nicht bar bezahlt ist. Du prüfst es, danach legt das Programm es an die richtige Stelle. Bargeld hat eine eigene Seite: [Kasse](kasse.md).

## Was steht wo?

| Was | Wo es nach der Prüfung steht |
|---|---|
| Bar bezahlt | Kasse |
| Rechnung, noch offen | Rechnungen und Offene Posten |
| Rechnung, schon bezahlt | Rechnungen |
| Rechnung, bar bezahlt | Kasse und Rechnungen |
| Kassenbon mit EC-Karte | Belege, Reiter „Kassenbons“ |
| Lieferschein, Angebot, Auftragsbestätigung | Bestellungen |

Rechnungen und Gutschriften stehen erst nach der Prüfung bei den Rechnungen. Lieferscheine, Angebote und Auftragsbestätigungen erscheinen sofort unter Bestellungen, sobald der Lieferant bekannt ist.

## Beleg hochladen

Oben rechts „Beleg hochladen“, dann ein Foto oder PDF wählen oder ins Fenster ziehen. Links siehst du den Beleg, rechts erscheinen die Angaben, sobald die KI sie gelesen hat. Willst du nicht warten, klick auf „Angaben selbst eintragen“. Ist die KI aus, trägst du sie von Hand ein. Prüfen und speichern geht wie unten beschrieben.

Der Beleg ist schon nach dem Hochladen abgelegt. Machst du das Fenster vorher zu, liegt er unter „Noch zu prüfen“, ein bar bezahlter in der [Kasse](kasse.md). Steht da „Der Beleg wurde nicht angenommen“, darfst du diese Art von Papier nicht hochladen. Die Datei bleibt im Protokoll.

## Der Reihe nach prüfen

Der Reiter „Noch zu prüfen“ zeigt zwei Gruppen: „Rechnungen von Lieferanten“ und „Kassenbons und Quittungen“. An jeder Zeile steht, wo der Beleg danach liegt. „Der Reihe nach prüfen“ öffnet den ersten, ein Klick auf eine Zeile genau diesen.

1. **Beleg ansehen.** Links steht das Bild oder PDF, auf dem Handy hinter „Beleg ansehen“.
2. **Angaben prüfen.** Betrag, Datum, Nummer und Beschreibung hat die KI gelesen. Stimmt etwas nicht: „Angaben bearbeiten“. Änderst du Betrag oder MwSt-Satz, rechnet das Netto mit. Trägst du das Netto selbst ein, bleibt es stehen. Das gilt auch, wenn auf einem hochgeladenen Beleg mehrere MwSt-Sätze gemischt sind. Nur ein Klick auf einen der Satz-Knöpfe rechnet es neu aus. Sind Positionen auf Firma und Privat aufgeteilt, siehst du das darunter. Ändern lässt sich die Aufteilung hier nicht.
3. **Was ist das?** Rechnung von einem Lieferanten, Kassenbon oder Quittung. Gutschrift, Lieferschein, Angebot und Auftragsbestätigung gibt es auch.
4. **Von wem?** Eine Rechnung braucht einen Lieferanten. Kennt das Programm ihn nicht, schlägt es einen ähnlichen vor. Sonst „Neuer Lieferant“ oder „Anderen suchen“.
5. **Schon bezahlt?** oder **Womit bezahlt?** Ist eine Rechnung sicher schon bezahlt, steht das gleich da, mit dem Grund: „Bei diesem Lieferanten zahlst du im Voraus.“ (Haken „Vorauskasse“ beim Lieferanten) oder „Laut Rechnung schon bezahlt.“ Mit „Wechseln“ stellst du es um. Steht „Noch nicht“ nur vorn und du klickst nichts an, prüft das Programm beim Speichern noch einmal, ob die Rechnung schon bezahlt ist. Die Meldung danach sagt, wo sie steht. Bei bar fragt das Programm noch, wofür das war und, freiwillig, für welches Projekt oder welche Kostenstelle. Eine selbst angelegte Zahlungsart gilt nie als bar.
6. **Lesen, was passiert.** Über dem Knopf steht, wo der Beleg landet. Dann speichern.

**Nur mit der Tastatur:** Enter führt zum Knopf, noch einmal Enter speichert. Hast du an dem Beleg schon etwas eingetragen, geklickt oder eine andere Taste gedrückt, speichert das erste Enter. Solange der Beleg noch lädt, passiert nichts. So geht kein Beleg ungesehen durch, auch wenn du schnell hintereinander drückst. Was Enter gerade tut, steht unter dem Knopf.

Danach kommt der nächste Beleg, oben steht zum Beispiel „2 von 5 erledigt“. „Überspringen“ und Schließen gehen jederzeit. Bei ungespeicherten Änderungen fragt das Programm vorher nach. „Zwischenspeichern“ hebt deine Angaben auf, ohne den Beleg als geprüft zu melden. Bei schon geprüften Belegen gibt es das nicht, dort müssen alle Angaben stimmen. Datum und Beträge lassen sich ersetzen, aber nicht leeren.

## Kassenbons

Hier liegen die geprüften Bons, die mit Karte oder von der Bank bezahlt sind, zum Beispiel vom Tanken. Die Suche geht über alle. Ein Klick öffnet den Bon. In der [Erfolgsanalyse](erfolgsanalyse.md#kennzahlen) zählen sie unter „Kassenbons & Barausgaben“.

## Projekt und Kostenstelle

Bei bar bezahlten Ausgaben geht das gleich beim Prüfen. Alles andere, und was du dort leer lässt, steht unter [Bestellungen](bestellungen.md) im Reiter „Kosten zuordnen“. Es ist dieselbe Zuordnung, die Kosten zählen genau einmal.

## Meldungen beim Speichern

- **„Rechnung … war schon da“:** Sie kam zum Beispiel vorher per E-Mail und wird nicht noch einmal angelegt. Als dieselbe gilt sie nur bei gleichem Lieferanten, gleicher Nummer und gleichem Betrag. Bei einer aufgeteilten Rechnung reicht der Anteil der Firma oder der ganze Betrag. Fehlt irgendwo der Betrag, entscheidet das Datum. Die Meldung sagt gleich, wie sie dort steht:
  - **„… ist als bezahlt eingetragen“:** Alles erledigt.
  - **„… bleibt offen, weil …“:** Der Betrag weicht ab, ein Teil ist privat, oder jemand hat sie wieder auf offen gesetzt. Ist sie bezahlt, trägst du das unter [Offene Posten](offene-posten-und-mahnungen.md#lieferantenrechnung-als-bezahlt-markieren) ein.
  - **„… bleibt als bezahlt eingetragen“:** Du hast „Noch nicht“ gewählt, die vorhandene Rechnung ist aber schon bezahlt. Das steht auch schon vor dem Speichern da. Stimmt es nicht: **Offene Posten**, Reiter „Eingangsrechnungen“, „Bezahlte anzeigen“ anhaken und den Haken „Bezahlt“ herausnehmen.
- **Bezahlt mit Skonto:** War bei einer Rechnung Skonto möglich und du prüfst sie hier als bezahlt, steht sie unter **Offene Posten**, Reiter „Eingangsrechnungen“, „Bezahlte anzeigen“ mit „Betrag bestätigen“. Dort trägst du ein, wie viel du wirklich gezahlt hast.
- **„Lieferschein … war schon da“:** genauso bei Angebot, Auftragsbestätigung und Werkstoffzeugnis. Es wird nichts doppelt angelegt.
- **„Die Rechnung ist schon genehmigt oder bezahlt …“:** Der Beleg ist gespeichert, die Rechnung behält Betrag, Datum und Nummer.
- **„Der Monat dieses Datums ist bereits abgeschlossen.“:** Bargeld kommt nicht mehr in einen abgeschlossenen Monat. Die Meldung bleibt im Fenster stehen, deine Eingaben auch. Nimm als Datum einen Tag im laufenden Monat und schreib das echte Datum in die Notiz. Belege, die nicht bar sind, kannst du weiter prüfen. Der nächste Abschluss nimmt sie mit.
- **„Diese Rechnung ist als Lagerbestellung markiert.“ oder „Die Kosten dieser Rechnung sind unter Bestellungen schon zugeordnet.“:** Projekt und Kostenstelle lassen sich dann nur unter Bestellungen ändern. Nimm dort die Lagerbestellung zurück oder ändere die Zuordnung, oder lass beides am Beleg, wie es war.
- **„So viel Bargeld ist nicht in der Kasse.“:** Erst eintragen, woher das Geld kam, dann speichern.

## Für den Steuerberater

Oben rechts „Für den Steuerberater“, Monat wählen, „Paket erstellen“ oder gleich per E-Mail schicken. Das Fenster zeigt vorher, welche Belege noch nicht fertig sind. Ein Klick darauf öffnet den Beleg.
