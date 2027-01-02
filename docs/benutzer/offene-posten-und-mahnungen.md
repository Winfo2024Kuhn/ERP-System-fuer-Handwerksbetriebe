# Offene Posten und Mahnungen

Unter **Finanzen & Controlling → Offene Posten** stehen alle Rechnungen, die noch nicht bezahlt sind. Die Seite hat zwei Reiter: „Ausgangsrechnungen“ (Rechnungen an Kunden) und „Eingangsrechnungen“ (Rechnungen von Lieferanten). Mahnungen an Kunden verschickt das Programm automatisch per E-Mail, sobald ein Admin das Mahnverfahren eingeschaltet hat. Hat der Kunde keine E-Mail-Adresse, legt es die Mahnung zum Drucken an.

## Welche Kundenrechnungen stehen in den offenen Posten?

Unter **Finanzen & Controlling → Offene Posten**, Reiter „Ausgangsrechnungen“, steht jede Rechnung, Abschlags-, Teil- und Schlussrechnung, sobald sie gebucht ist – also gedruckt, als PDF gespeichert oder per E-Mail verschickt (siehe [Rechnungen schreiben und stornieren](rechnungen.md)). Entwürfe stehen hier nicht. Eine stornierte Rechnung verschwindet von selbst, Stornorechnungen erscheinen nicht. Gutschriften erscheinen nicht als eigene Zeile: Sie mindern den Betrag ihrer Rechnung. Die Spalte „Betrag“ zeigt dann den Rest, darunter klein „Rechnung … · Gutschrift −…“, und die „Offene Summe“ rechnet mit dem Rest. Eine Gutschrift über die ganze Rechnung erledigt sie. Bezahlte Kundenrechnungen blendet die Seite aus; der Schalter „Bezahlte anzeigen“ holt die der letzten 12 Monate dazu.

Oben stehen „Offene Summe“, „Rechnungen“, „Überfällig“ und „Mit Mahnung“. Die Tabelle zeigt „Projekt“ (Klick öffnet das Projekt), „Kunde“, „Rechnungsnr.“, „Datum“, „Versandt“, „Fällig“, „Tage“, „Skonto“, „Betrag“, „Dokument“ und „Status“. „Skonto“ nennt Prozent und wie lange es noch gilt („noch 4 Tage“, „nur noch heute“, „abgelaufen“). Die neuesten Rechnungen stehen oben. Suche und Filter gibt es hier nicht.

## Wann ist eine Rechnung überfällig?

Fällig ist eine Rechnung am Rechnungsdatum plus Zahlungsziel. Das Zahlungsziel steht in der Rechnung (Summenzeile im Dokument-Editor), sonst gilt das des Kunden.

In **Finanzen & Controlling → Offene Posten** zeigt die Spalte „Tage“, wie viele Tage noch bleiben: Gelb heißt „Heute fällig“, Rot heißt überfällig („Überfällig seit … Tagen“ beim Drüberfahren). Überfällige Rechnungen meldet außerdem die Glocke oben rechts unter „Zu tun“; ein Klick springt direkt zur Zeile.

## Kundenrechnung als bezahlt markieren

1. **Finanzen & Controlling → Offene Posten**, Reiter „Ausgangsrechnungen“.
2. In der Zeile der Rechnung in der Spalte „Status“ das Häkchen „Bezahlt“ setzen. Es öffnet sich „Ist das Geld da?“.
3. Unter „Bezahlt am“ den Tag eintragen, an dem das Geld auf dem Konto war. Vorbelegt ist heute.
4. Darunter steht „So viel muss auf dem Konto sein“. Liegt der Tag noch in der Skontofrist, ist das Skonto schon abgezogen und die Rechnung dazu steht darunter. Ist die Frist vorbei, steht der volle Betrag da.
5. Stimmt der Betrag, „Stimmt, als bezahlt markieren“ klicken. Die Rechnung verschwindet aus der Liste.

**Anderer Betrag:** Ist mehr oder weniger gekommen, „Anderer Betrag eingegangen“ anklicken und den Betrag eintragen. Fehlt etwas, das nicht durch Skonto gedeckt ist, steht dort „Es fehlen …“. Dann gibt es zwei Wege: „Den Rest verlange ich nicht mehr“ anhaken und als bezahlt markieren, oder „Abbrechen“ und die Rechnung offen lassen. So geht auch Skonto nach Ablauf der Frist. Mehr als der offene Betrag ist erlaubt, zum Beispiel mit Mahngebühr.

Den Abzug teilt das Programm in Netto und Umsatzsteuer auf. In der [Erfolgsanalyse](erfolgsanalyse.md#kennzahlen) zählt er als „Skonto & Nachlässe“ im Monat der Zahlung.

**Zahlung bearbeiten:** „Bezahlte anzeigen“ einschalten. Unter dem Betrag steht, wann und wie viel gezahlt wurde. „Bearbeiten“ unter dem Häkchen öffnet Datum und Betrag noch einmal. Änderst du nur das Datum, bleibt der gespeicherte Betrag stehen. Liegt das neue Datum nach der Skontofrist, fehlt damit ein Rest, und du musst bestätigen, dass du ihn nicht mehr verlangst. Bei Rechnungen, die vor dieser Funktion abgehakt wurden, steht „Datum unbekannt“; dort lässt sich das Datum nachtragen.

**Gutschrift nach der Zahlung:** Buchst oder stornierst du eine Gutschrift zu einer bezahlten Rechnung und entsteht dadurch ein Nachlass, zeigt das Programm einen Hinweis mit Rechnungsnummer und Betrag. Prüf die Rechnung dann hier.

Ein versehentlich gesetztes „Bezahlt“ nimmt man zurück, indem man „Bezahlte anzeigen“ einschaltet und bei der Rechnung das Häkchen „Bezahlt“ wieder entfernt. Das Programm fragt vorher nach, weil Datum und Betrag der Zahlung dabei gelöscht werden. Die Rechnung steht dann wieder in den offenen Posten und kann wieder gemahnt werden; ein Projekt, das dadurch nicht mehr voll bezahlt ist, gilt wieder als offen. Stornierte Rechnungen erscheinen dort nicht und bleiben erledigt.

Teilzahlungen gibt es bei Kundenrechnungen nicht: Eine Rechnung ist entweder offen oder bezahlt. Einen Abgleich mit dem Bankkonto oder einen Kontoauszug-Import gibt es nicht.

Sind alle Rechnungen eines Projekts bezahlt und decken sie samt Skonto und erlassenem Rest den Auftrag ab, zeigt das Projekt „Bezahlt“ und wird automatisch „Beendet“.

## Barzahlung über die Kasse buchen

Zahlt ein Kunde bar, geht es auch über **Finanzen & Controlling → Kasse** → „Geld eingenommen“. Gerechnet wird wie beim Haken „Bezahlt“:

1. Die offene Rechnung auswählen und unter „Wann?“ den Tag eintragen, an dem du das Geld bekommen hast.
2. Unter „So viel bekommst du bar“ steht der Betrag. In der Skontofrist ist das Skonto schon abgezogen, darunter steht die Rechnung dazu.
3. Hat der Kunde mehr oder weniger gegeben, „Anderer Betrag“ anklicken und eintragen. Fehlt etwas, das kein Skonto deckt, musst du „Den Rest verlange ich nicht mehr“ anhaken. Sonst lässt sich nicht speichern.
4. „Speichern“. Die Rechnung ist als bezahlt markiert, mit Datum und Betrag aus der Kasse.

War es nur eine Anzahlung, muss die Rechnung offen bleiben. Dann hier nicht speichern.

- **Kassenbuchung stornieren:** Die Rechnung ist wieder offen. Steht dort inzwischen eine andere Zahlung, bleibt sie bezahlt, und das Programm weist dich darauf hin. Prüf sie dann in den Offenen Posten.
- **Vor dem Monatsabschluss ändern oder verwerfen:** Die Rechnung zieht mit. Änderst du Betrag oder Datum, gilt das auch für die Zahlung. Würde dadurch Geld fehlen, das kein Skonto deckt, lehnt das Programm die Änderung ab. Verwirf die Buchung dann und trag sie unter „Geld eingenommen“ neu ein. Verwirfst du die Buchung, ist die Rechnung wieder offen.

## Wie funktionieren Mahnungen?

Mahnungen verschickt das Programm **automatisch per E-Mail**. Hat der Kunde keine E-Mail-Adresse, legt es die Mahnung nur an, und du druckst sie und verschickst sie per Post (siehe „Mahnung drucken und per Post verschicken“). Von Hand lässt sich keine Mahnung anlegen. Es gibt drei Stufen: „Zahlungserinnerung“, „1. Mahnung“ und „2. Mahnung“. Nach der 2. Mahnung kommt nichts mehr.

Gemahnt wird jeden Morgen um 9 Uhr, und nur, wenn:
- das automatische Mahnverfahren eingeschaltet ist (siehe nächster Abschnitt),
- die Rechnung mit dem Programm geschrieben wurde, zu einem Projekt gehört, gebucht und nicht bezahlt ist,
- bei Kunden mit E-Mail-Adresse (es wird die erste genommen) für die Stufe eine aktive E-Mail-Vorlage besteht.

Die Mahnung bekommt die Rechnungsnummer mit Endung `-Z` (Zahlungserinnerung), `-M1` oder `-M2`. Das PDF zeigt die offene Forderung: Rechnungsnummer, Rechnungsdatum, ursprüngliche Fälligkeit, Tage überfällig, offener Betrag und ein neues Zahlungsziel. Mahngebühren oder Verzugszinsen rechnet das Programm nicht dazu.

## Automatisches Mahnen einschalten und einstellen

Das darf nur ein Admin:

1. **Vorlagen & Stammdaten → Einstellungen → Nummern & Belege → Mahnungen**.
2. „Automatisch mahnen“ einschalten.
3. Je Schritt eine Zahl eintragen (1 bis 365 Tage):

| Schritt | Was die Zahl bedeutet | Voreingestellt |
| --- | --- | --- |
| „Rechnung fällig“ | So viele Tage wartet das Programm bis zur Zahlungserinnerung. | 7 |
| „Zahlungserinnerung“, „1. Mahnung“, „2. Mahnung“ | So viele Tage hat der Kunde Zeit zum Zahlen. Die Frist steht auf dem Schreiben. Ist sie abgelaufen, kommt am Tag danach die nächste Stufe. | je 7 |

4. „Speichern“.

Rechts daneben rechnet ein Beispiel beim Tippen mit. Mit 3 Tagen Warten und je 7 Tagen Zeit zum Zahlen: Rechnung fällig am 1.3., Zahlungserinnerung am 4.3. (zahlbar bis 11.3.), 1. Mahnung am 12.3. (zahlbar bis 19.3.), 2. Mahnung am 20.3. (zahlbar bis 27.3.). Danach mahnt das Programm nicht weiter.

Geänderte Tage gelten für neue Schreiben und für Briefe, die noch nicht gedruckt sind. Die nächste Stufe kommt nie, bevor die Frist abgelaufen ist, die schon auf einem Schreiben steht. Bei Briefen läuft die Frist erst ab dem Druck.

Rechnungen, die beim Einschalten schon überfällig sind, beginnen mit der Zahlungserinnerung.

Den Text der Mahn-E-Mails pflegt man unter **Kommunikation → E-Mail Vorlagen** in der Gruppe „Mahnwesen“. Verschickt wird über das Postfach, das unter **Einstellungen → E-Mail** mit „Für Rechnungen & Mahnungen“ markiert ist, sonst über das Hauptpostfach. Die Mahn-E-Mail wird im Projekt abgelegt.

## Mahnungen ansehen

In **Finanzen & Controlling → Offene Posten** steht jede Mahnung als gelbe Zeile unter ihrer Rechnung („↳ Zahlungserinnerung“, „↳ 1. Mahnung“ …). „Fällig“ zeigt dort die Frist, die auf dem Schreiben steht. Bei einem Brief, der noch nicht gedruckt ist, steht „ab Druck“. „Versandt“ zeigt den Tag der E-Mail, bei Briefen „Nicht versendet“ oder „Gedruckt am …“. Das Symbol „Mahnung öffnen“ zeigt das PDF, vor dem Druck nur als Vorschau. An der Rechnungsnummer hängt ein gelbes Zeichen mit der letzten Mahnstufe; muss sie noch gedruckt werden, steht darunter „Noch nicht gedruckt“. Mahnungen stehen auch im Projekt (Reiter „Geschäftsdokumente“) und beim Kunden (Reiter „Dokumente“).

## Mahnung drucken und per Post verschicken

Hat der Kunde keine E-Mail-Adresse, steht an der Mahnung „Nicht versendet“ und darunter „Keine E-Mail-Adresse hinterlegt. Bitte drucken und per Post verschicken.“ Über der Tabelle zählt „… Mahnungen zum Drucken“, wie viele es sind; das (i) daneben erklärt den Ablauf.

1. **Finanzen & Controlling → Offene Posten**, Reiter „Ausgangsrechnungen“.
2. In der gelben Zeile rechts auf „Drucken“ klicken. Bis du ihn als gedruckt bestätigst, bekommt der Brief bei jedem Drucken das heutige Datum, die aktuelle Anschrift und die Frist ab heute. Druck nicht aus der Vorschau: Dort können noch ein altes Datum und eine alte Frist stehen.
3. Im Druckfenster drucken. Danach fragt das Programm, ob die Mahnung gedruckt wurde, denn der Browser meldet das nicht.
4. „Ja, gedruckt“ klicken. Ab diesem Tag läuft die Zahlungsfrist. In der Zeile stehen dann „Gedruckt am …“, „Per Post“ und unter „Fällig“ der letzte Tag der Frist. Mit „Noch nicht“ bleibt es bei „Nicht versendet“, und beim nächsten Drucken wird der Brief wieder auf den aktuellen Stand gebracht, auch mit dem Betrag, der noch offen ist.
5. Den Brief selbst per Post verschicken.

Solange der Brief nicht gedruckt ist, läuft keine Frist. Die nächste Mahnstufe kommt erst, wenn die vorige gedruckt und ihre Frist abgelaufen ist. Trägst du beim Kunden eine E-Mail-Adresse ein, geht die nächste Stufe wieder per E-Mail raus. Hast du den Brief selbst per E-Mail verschickt, gilt er auch ohne Druck als versendet: „Versandt“ zeigt den Tag der E-Mail, „Fällig“ die Frist, und er zählt nicht mehr zu den „Mahnungen zum Drucken“.

Mit „Drucken“ lässt sich ein Brief später noch einmal drucken. Das Druckdatum ändert sich dabei nicht.

## Gescannte Rechnung in den Offenen Posten

Eine gescannte Rechnung steht im Reiter „Eingangsrechnungen“, sobald sie unter „Belege“ geprüft ist, mit Lieferant und „Noch nicht“ bei „Schon bezahlt?“. Ist sie schon bezahlt, taucht sie hier nicht auf. Mehr dazu unter [Belege](belege.md).

## Lieferantenrechnung als bezahlt markieren

1. **Finanzen & Controlling → Offene Posten**, Reiter „Eingangsrechnungen“.
2. In der Spalte „Status“ das Häkchen setzen. Es öffnet sich „Wie viel hast du bezahlt?“ mit dem vorgeschlagenen Betrag (brutto).
3. Betrag prüfen, bei Bedarf ändern (z. B. Teilzahlung oder Mahngebühr) und „Als bezahlt markieren“ klicken. Als Zahltag gilt heute.

Ein Betrag über dem Rechnungsbetrag wird gelb angemerkt, lässt sich aber speichern. Ohne Betrag oder mit 0 € wird nichts gespeichert. Weicht der gezahlte Betrag vom Rechnungsbetrag ab, zeigt die Spalte „Brutto“ darunter „gezahlt: … €“; ein Klick darauf öffnet den Dialog wieder zum Ändern. Die Erfolgsanalyse rechnet mit dem gezahlten Betrag (auf netto zurückgerechnet).

**Skonto:** Steht Skonto auf der Rechnung, schlägt der Dialog innerhalb der Frist den Betrag mit Skonto vor und zeigt „Rechnungsbetrag … · mit 2 % Skonto …“. Mit „Mit Skonto“ und „Voller Betrag“ wechselst du mit einem Klick. Ist die Frist abgelaufen, steht das dabei und vorgeschlagen ist der volle Betrag. Die Spalte „Skonto“ zeigt die verbleibenden Tage („noch … Tage“, gelb und rot, wenn es knapp wird), „abgelaufen“ oder „✓ genutzt“. Skonto-Prozent und -Tage stehen in der Lieferantenrechnung unter „Zahlungsbedingungen“.

**Gutschriften** fragen nicht nach einem Betrag: Das Häkchen erledigt sie direkt.

**Zurücknehmen:** „Bezahlte anzeigen“ anhaken und das Häkchen wieder entfernen. Das geht ohne Dialog, der gezahlte Betrag wird dabei zurückgesetzt.

**Automatisch bezahlt:** Bei Lieferanten mit „Vorauskasse“ und bei Rechnungen, auf denen Lastschrift, Kreditkarte, PayPal o. Ä. steht, setzt das Programm das Häkchen beim Eingang selbst, mit dem Rechnungsbetrag als gezahltem Betrag. Diese Rechnungen stehen deshalb nicht in der Liste. Mit „Bezahlte anzeigen“ erscheinen sie, neben der Nummer steht die erkannte Zahlungsart (z. B. „SEPA-Lastschrift“). War auf so einer Rechnung Skonto möglich, steht in der Zeile gelb „Betrag bestätigen“: Ein Klick öffnet den Dialog, dort den wirklich abgebuchten Betrag eintragen. Häkchen entfernen, und die Rechnung ist wieder offen. „Vorauskasse“ beim Lieferanten abzuschalten ändert nur neue Rechnungen.

**E-Rechnung:** Hat der Lieferant eine E-Rechnung (XML-Datei) geschickt, steht unter der Rechnungsnummer „E-Rechnung“ oder „E-Rechnung · Lesefassung“. Das (i) daneben erklärt den Unterschied, der Pfeil nach unten lädt die Original-XML herunter, zum Beispiel für den Steuerberater. Mehr dazu in der Anleitung „Lieferanten“, Abschnitt „E-Rechnung vom Lieferanten: Lesefassung und Original-XML“.

Gutschriften von Lieferanten stehen eingerückt unter der Rechnung, zu der sie gehören. Überfällige Lieferantenrechnungen sind rot markiert; die Glocke meldet sie ab drei Tagen vor Fälligkeit.

**Bitte prüfen:** Lieferantenrechnungen liest das Programm automatisch aus, aus der E-Rechnung oder per KI aus dem PDF. Fehlt dabei die Rechnungsnummer, das Rechnungsdatum, der Betrag oder das Zahlungsziel, liegt das Zahlungsziel nicht nach dem Rechnungsdatum, nennt die Rechnung eine neue, noch nicht bestätigte oder eine deaktivierte Bankverbindung des Lieferanten oder war sich die KI unsicher, ist die Zeile gelb und neben der Nummer steht „Bitte prüfen“. Darunter steht klein, was fehlt (z. B. „Zahlungsziel fehlt“). Über der Tabelle zählt „… Rechnungen bitte prüfen“ alle markierten; das (i) daneben erklärt die Markierung. Geht es um die Bankverbindung, führt „Bankverbindung prüfen“ in der Zeile direkt zu den Bankdaten des Lieferanten. Sonst die Rechnung über das Dokument-Symbol öffnen (bereits genehmigte Rechnungen beim Lieferanten im Reiter „Dokumente“ über den Stift), Werte ergänzen und speichern (ist sie schon freigegeben, geht das nur mit dem Recht „Rechnungen genehmigen“): Danach lädt die Liste neu und die Markierung ist von selbst weg. Geändert wird nichts automatisch. Bezahlte Rechnungen werden nie markiert. Ist eine Rechnung überfällig und zu prüfen, bleibt die Zeile rot und beide Schilder stehen nebeneinander.

**Zurückgestellt:** Fehlt Ware oder ist eine Reklamation offen, steht „Zurückgestellt“ neben der Nummer und darunter der Grund, zum Beispiel „2 Stk Rohr 60,3 fehlen (Lieferschein 4711).“ „Lieferung ansehen“ führt zum [Wareneingang](wareneingang.md#im-büro-ansehen-und-klären), dort steht, was noch offen ist. Ist eine Reklamation offen, klärst du den Mangel, danach ist die Rechnung wieder frei. Fehlt nur noch Ware, wird sie frei, sobald der Rest da ist. Zurückgestellte Rechnungen kommen nicht in die Sammelüberweisung. Einzeln bezahlen geht trotzdem, zum Beispiel wegen Skonto: Beim Haken fragt das Programm nach, „Trotzdem bezahlen“ führt weiter. Zurückgestellt wird nur, wenn die „Erweiterte Wareneingangskontrolle“ eingeschaltet ist.

## Sammelüberweisung: mehrere Lieferantenrechnungen auf einmal bezahlen

Statt jede Rechnung im Onlinebanking abzutippen, lädt das Programm eine Überweisungsdatei (SEPA-Sammelüberweisung, XML), die du im Onlinebanking hochlädst.

1. **Finanzen & Controlling → Offene Posten**, Reiter „Eingangsrechnungen“.
2. Links in der Zeile die Rechnungen ankreuzen, die du bezahlen willst. Der Haken im Tabellenkopf wählt alle aus, die überwiesen werden können. Unten erscheint eine Leiste mit Anzahl und Summe, z. B. „3 Rechnungen · 4.210,50 €“.
3. „Überweisung herunterladen“ klicken. Im Dialog „Sammelüberweisung“ das Ausführungsdatum wählen (heute bis 90 Tage voraus). Die Übersicht zeigt je Rechnung Empfänger mit IBAN, Verwendungszweck und Betrag. Skonto wird zum Ausführungsdatum gerechnet; mit „Mit Skonto“ und „Voller Betrag“ wechselst du, oder du trägst einen eigenen Betrag ein. Mehr als den Rechnungsbetrag (z. B. mit Mahngebühr) darf nur eintragen, wer Rechnungen genehmigen darf; bei allen anderen steht dann „Höchstens der Rechnungsbetrag.“ am Feld und die Datei lässt sich nicht herunterladen. Die Summe unten rechnet mit.
4. „Datei herunterladen“ klicken. Die Datei heißt z. B. `Sammelueberweisung_2026-12-22.xml`.
5. Danach fragt das Programm „Jetzt als bezahlt markieren?“. „Als bezahlt markieren“ setzt bei allen Rechnungen der Datei den Haken, mit dem Betrag aus der Datei und dem Ausführungsdatum als Zahltag. Gibst du die Überweisung erst später frei, wähle „Später“ und setze die Haken dann in der Liste. Ist eine Rechnung inzwischen nicht mehr überweisbar (z. B. schon von jemand anderem bezahlt), bleibt sie offen; das Programm meldet, wie viele übersprungen wurden.

Im Onlinebanking die Datei hochladen (bei vielen Banken unter „Vorlage Sammelüberweisung importieren“ oder „SEPA-Datei hochladen“) und dort freigeben. Erst dann geht das Geld raus; das Programm schickt nichts an die Bank.

**Nicht ankreuzbar** ist eine Rechnung, wenn sie schon bezahlt ist, eine Gutschrift ist, noch nicht genehmigt ist, zurückgestellt ist, per Lastschrift, Vorauskasse oder Karte bezahlt wird, kein Betrag da ist, der Lieferant keine Bankverbindung hat, die Bankverbindung noch nicht bestätigt oder deaktiviert ist oder der Lieferant mehrere Bankverbindungen ohne Standard hat. Der genaue Grund kommt vom Programm. Der Grund steht, wenn du mit der Maus über den Haken fährst. Liegt es an der Bankverbindung, steht er auch in der Zeile, mit einem Link zum Reiter „Bankdaten“ des Lieferanten („Bankverbindung hinterlegen“, „Bankverbindung prüfen“ oder „Standard festlegen“). Gutschriften werden nicht mit Rechnungen verrechnet.

**Vorher nötig:** Unter **Firma** müssen Firmenname und IBAN deines Kontos stehen. Fehlt etwas, zeigt der Dialog einen roten Hinweis; Admins kommen dort über „Firmendaten öffnen“ direkt hin, alle anderen bitten einen Admin. Die Bankverbindungen der Lieferanten pflegst du in der Lieferantenansicht im Reiter „Bankdaten“ (siehe Anleitung „Lieferanten“).

**Wer darf was:** Die Sammelüberweisung dürfen alle mit dem Recht „Rechnungen genehmigen“ oder „Genehmigte Rechnungen sehen“. Rechnungen freigeben und neue Bankverbindungen bestätigen dürfen nur alle mit „Rechnungen genehmigen“.

**So läuft es im Betrieb:** Der Meister prüft die Rechnung und gibt sie frei. Danach kreuzt die Buchhaltung sie an, lädt die Überweisungsdatei herunter und markiert sie als bezahlt. Selbst freigeben muss die Buchhaltung dafür nicht können. Ihre Abteilung braucht dafür drei Haken unter **Einstellungen → Abteilungen & Rechte**:

- „Genehmigte Rechnungen sehen“
- unter „Dokumente & Belege“ in der Zeile „Rechnung“ den Haken „Sehen“, sonst bleibt die Liste leer
- „Darf „Finanzen & Controlling“ sehen“, sonst fehlt der Bereich im Menü

Nimmt jemand die Freigabe zurück, während die Buchhaltung die Datei vorbereitet, bleibt diese Rechnung draußen. Der Dialog sagt, wie viele es sind.

## Lieferantenrechnungen genehmigen und wer was sieht

In **Finanzen & Controlling → Offene Posten**, Reiter „Eingangsrechnungen“, gibt das Schild-Symbol in der Spalte „Genehmigt“ eine Rechnung frei. Noch nicht genehmigte Rechnungen lassen sich über das Dokument-Symbol korrigieren, genehmigte nur noch ansehen.

Die Eingangsrechnungen hängen an Abteilungsrechten, die ein Admin unter **Einstellungen → Abteilungen & Rechte** vergibt: „Rechnungen genehmigen“ (sieht alle, darf genehmigen und überweisen) oder „Genehmigte Rechnungen sehen“ (sieht nur freigegebene, darf sie überweisen und als bezahlt markieren, z. B. die Buchhaltung). Ohne eines davon bleibt der Reiter leer. Den Reiter „Ausgangsrechnungen“ sieht jeder angemeldete Benutzer und darf dort Rechnungen als bezahlt markieren.
