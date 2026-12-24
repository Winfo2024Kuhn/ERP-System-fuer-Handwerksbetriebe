# Stundensatz ausrechnen

Was muss eine Stunde kosten, damit alle Kosten gedeckt sind und am Ende etwas übrig bleibt? Das rechnet die Seite **Stundensatz ausrechnen**. Admins öffnen sie unter **Vorlagen & Stammdaten → Arbeitsgänge** mit dem Knopf „Was muss meine Stunde kosten?“.

Die Rechnung: Lohnkosten + laufende Kosten + zusätzliche Kosten, geteilt durch die verkaufbaren Stunden, ergibt die Selbstkosten pro Stunde. Darauf kommen Wagnis und Gewinn, das ist der Verkaufspreis pro Stunde.

Oben rechts wählt man das Jahr. Alles, was man einträgt, speichert das Programm für dieses Jahr. Im nächsten Jahr prüft man die Werte nur noch und übernimmt den Satz. Rechts steht immer der aktuelle Stand („Selbstkosten … / Std.“, „Verkaufspreis … / Std.“), jede Änderung wirkt dort sofort.

Die fünf Schritte stehen oben als Leiste. Man kann sie der Reihe nach mit „Weiter“ durchgehen oder direkt anklicken. Jahr und Schritt stehen in der Adresse, der Zurück-Knopf des Browsers springt zum vorherigen Schritt.

## 1. Meine Leute

Lohnkosten pro Person und Jahr: Brutto, Arbeitgeber-Anteil zur Sozialversicherung, Berufsgenossenschaft und Sachbezüge. „Woher“ sagt, ob die Zahlen aus den Lohnabrechnungen kommen, aus dem Stundenlohn hochgerechnet sind, ob es der Unternehmerlohn ist, ein „Fester Monatslohn“ oder die „Minijob-Grenze“ (beides stellt man beim Mitarbeiter ein, siehe [Lohn beim Mitarbeiter](mitarbeiter-lohn.md)). „Geschätzter Wert, bitte prüfen“ heißt: Es fehlten Daten, das Programm hat geschätzt. Bei festem Monatslohn und Minijob-Grenze steht der Hinweis nie, der Betrag ist bekannt.

Unter der Tabelle steht, mit welchem BG-Satz gerechnet wird und woher er kommt, z. B. „BG-Satz 2,14 % aus deinem Bescheid für 2025“, „… Standard für Metallbau, noch kein Bescheid eingetragen“ oder „… von dir eingetragen“. „bearbeiten“ führt zu Firma → Unfallversicherung. Dort wechselst du links zu „Beiträge je Jahr“, wo man den Beitragsbescheid der Berufsgenossenschaft einträgt (siehe [Unfallversicherung](einstellungen.md#unfallversicherung-bg-beitrag)). Für ein Jahr mit Bescheid gilt dessen Satz, sonst der des letzten Bescheids davor; gibt es davor keinen, der des nächsten danach.

Liegen für das laufende Jahr schon Lohnabrechnungen vor, rechnet das Programm deren Brutto aufs ganze Jahr hoch, zum Beispiel 10 Monate mal 12 durch 10. In „Woher“ steht dann etwa „aus 10 Lohnabrechnungen hochgerechnet“, ohne Schätz-Hinweis. Je mehr Abrechnungen vorliegen, desto genauer die Lohnkosten. Ohne Abrechnungen schätzt das Programm aus Stundenlohn und Arbeitszeit. Beim Unternehmerlohn zählt immer der eingetragene Betrag.

Fehlen Daten (Arbeitszeiten, Lohnabrechnungen, Zeitbuchungen), steht oben ein gelber Hinweis. „Beheben“ führt direkt an die Stelle, an der man sie nachträgt.

## 2. Laufende Kosten

Laufende Kosten sind alles, was die Firma kostet, ohne einem Auftrag zuzugehören: Miete, Versicherungen, Fahrzeuge, Telefon, Steuerberater und so weiter.

- **Mit BWA:** Liegt für das Jahr eine Summen- und Saldenliste vom Steuerberater vor, nimmt der Rechner alle laufenden Kosten daraus. Darin steht jede Buchung, auch Lastschriften ohne Rechnung im Programm (Versicherungen, Kfz-Steuer, Kammerbeitrag, Leasing). Im laufenden Jahr wird der Stand aufs ganze Jahr hochgerechnet, bei Stand September also mal 12 durch 9. Die Belege im Programm zählen dann nicht noch einmal mit; ihre Summe steht nur zum Vergleich unter der Tabelle.
- **Ohne BWA:** Die Kosten kommen aus den Belegen auf den Gemeinkosten-Kostenstellen.

Knöpfe: „BWA hochladen“ (nur PDF), „Zeilen von Hand eintragen“ (wenn es keine Datei gibt) und „Zeilen ansehen und bearbeiten“.

Jeder **Betrag pro Jahr** lässt sich überschreiben: Zahl eintippen, mit Enter oder Verlassen des Feldes übernehmen, Escape verwirft. Der eigene Betrag gilt nur für dieses Jahr, neue BWAs ändern die Zeile dann nicht mehr. „Automatischen Wert nehmen“ holt den Wert aus BWA oder Belegen zurück. „Fehlt hier was?“ steht an Zeilen ohne Betrag, falls dort etwas vergessen wurde.

**Feste Kosten:** Hat eine Kostengruppe im Jahr weder einen Wert aus der BWA noch einen eigenen, nimmt der Rechner die Jahressumme der festen Kosten dieser Gruppe aus der Erfolgsanalyse (Fenster „Was zahlst du regelmäßig ohne Rechnung?“, siehe [Erfolgsanalyse](erfolgsanalyse.md#feste-kosten-ohne-rechnung)). Die Zeile zeigt dann „aus deinen festen Kosten“. Ein eigener Betrag oder ein BWA-Wert geht vor.

**Abschreibungen:** Große Anschaffungen wie Maschinen, Fahrzeuge oder die Halle verteilt der Steuerberater über mehrere Jahre. Den Jahresanteil bucht er erst beim Jahresabschluss, unterm Jahr steht er in der BWA auf 0. Liegt der Jahresabschluss vom Vorjahr im Programm, nimmt der Rechner dessen Wert automatisch („aus BWA Vorjahr“). Sonst steht über der Tabelle der gelbe Hinweis „Abschreibungen fehlen noch“. „Betrag eintragen“ springt in das Feld der Zeile „Abschreibungen (große Anschaffungen)“; dort den Jahresbetrag aus dem letzten Jahresabschluss eintragen. Ohne diesen Betrag fällt der Stundensatz zu niedrig aus.

**Privatanteil:** Die private Nutzung von Firmenwagen und Telefon bucht der Steuerberater als Einnahme. Der Rechner zieht diesen Betrag von den Fahrzeug- bzw. Telefonkosten ab, gerechnet wird nur, was der Betrieb wirklich trägt. In den BWA-Zeilen stehen solche Konten (zum Beispiel 8921) mit Minus. Unter 0 fällt eine Kostengruppe dadurch nie.

**Zusätzliche Kosten** kommen immer dazu, egal woher die laufenden Kosten stammen. Gedacht für Kosten, die nirgends gebucht sind, zum Beispiel eine privat bezahlte Versicherung. Nichts eintragen, was schon in der BWA steht, sonst zählt es doppelt.

## 3. Verkaufbare Stunden

Sollstunden je Person minus Urlaub, Krankheit, Feiertage und interne Stunden. Mit ≈ markierte Werte sind geschätzt. Steht unter dem Namen „Büro, keine verkaufbaren Stunden“, zählt die Person mit 0 verkaufbaren Stunden; ihr Lohn bleibt in den Lohnkosten (Schalter beim Mitarbeiter). Beim **Geschäftsführer** steht unter dem Namen, woher seine Stunden kommen, etwa „aus deiner Angabe: 30 Std./Woche“. Fehlt die Angabe, steht dort ein gelber Hinweis; gerechnet wird dann mit 8 Std. pro Werktag. „Angeben“ bzw. „Ändern“ öffnet den Mitarbeiter direkt am Feld, eingetragen wird nur dort ([Lohn beim Mitarbeiter](mitarbeiter-lohn.md#produktive-stunden-des-geschäftsführers)). **Interne Stunden** sind Zeit, die kein Kunde bezahlt: aufräumen, Angebote schreiben, Fortbildung. Hat ein Mitarbeiter im laufenden Jahr schon mindestens 20 Stunden gebucht, rechnet das Programm seinen eigenen Anteil aus den Zeitbuchungen (Stunden auf internen Projekten geteilt durch alle gebuchten Stunden); unter den internen Stunden steht dann „aus Zeitbuchungen: 62,4 %“. Der Prozentwert oben gilt nur für Mitarbeiter mit weniger Buchungen; bei ihnen steht „Standard 5 %“ mit ≈. Für vergangene Jahre zählen immer die echten Zeitbuchungen.

## 4. Gewinn & Wagnis

- **Gewinn** in Prozent auf die Selbstkosten: das, was am Ende wirklich übrig bleiben soll.
- **Wagnis** in Prozent auf die Selbstkosten: deckt, was keiner plant, etwa Gewährleistung, Nacharbeit oder einen Kunden, der nicht zahlt.
- **Auf- oder Abschlag je Abteilung** in Euro, zum Beispiel mehr für Montage auf der Baustelle. Abschlag mit Minus.

Alle Werte werden beim Verlassen des Feldes oder mit Enter gespeichert, nicht bei jedem Tastendruck.

## 5. Ergebnis

Der Rechenweg Schritt für Schritt bis zum Verkaufspreis pro Stunde, darunter der Satz je Abteilung.

**Deine Sätze im Vergleich:** Je Arbeitsgang stehen der eingetragene Satz für das Jahr (oder „noch keiner“), der Vorschlag (Verkaufspreis plus Auf- oder Abschlag der Abteilung) und der Unterschied in Euro und Prozent. Zu niedrige Sätze stehen oben und sind gelb mit „zu niedrig“ markiert. Die Liste ändert nichts. Wie viele Sätze zu niedrig sind, steht auch rechts im Kasten „Stand“, „Sätze ansehen“ springt hierher.

„Nur zu niedrige Sätze erhöhen“ trägt nach einer Rückfrage den Vorschlag nur dort ein, wo noch kein Satz steht oder er darunter liegt; höhere Sätze bleiben stehen. „Auf alle Arbeitsgänge für … übernehmen“ trägt nach einer Rückfrage den Verkaufspreis plus Auf- oder Abschlag der Abteilung bei allen Arbeitsgängen für das gewählte Jahr ein. Ein schon eingetragener Satz für dieses Jahr wird überschrieben. Neue Angebote und Rechnungen rechnen mit dem neuen Satz, schon gespeicherte bleiben, wie sie sind. Ohne verkaufbare Stunden ist der Knopf gesperrt, der Grund steht daneben.

## BWA vom Steuerberater

Die BWA kommt per E-Mail vom Steuerberater (siehe [Firma → Steuerberater](einstellungen.md#steuerberater)) oder wird hochgeladen, unter **Firma → Steuerberater → BWA / Auswertungen** oder direkt im Rechner.

- **Art der Datei:** Der Steuerberater schickt oft zwei Dateien pro Monat. Für den Stundensatz zählt nur die **Summen- und Saldenliste**, weil darin jedes Konto steht. Die **Auswertung** (zum Beispiel Vorjahresvergleich) bleibt nur als PDF abgelegt. Hat das Programm die Art falsch erkannt, lässt sie sich je Datei ändern. Monat und Jahr genauso.
- **Lesen ohne KI:** Das Programm liest die PDF auf dem eigenen Server. Nichts verlässt dabei den Betrieb. Lohn- und Gehaltskonten, Privatkonten, Erlöse (außer dem Privatanteil für Firmenwagen und Telefon) und Material werden dabei weggelassen und nicht gespeichert: In kleinen Betrieben könnte man daran ablesen, was einzelne Leute verdienen.
- **Nicht lesbar?** Dann steht im Fenster „Diese Datei konnte nicht gelesen werden“. Die Kostenzeilen trägt man mit „Zeile hinzufügen“ von Hand ein (Konto, Bezeichnung, Kostengruppe, Betrag im Monat und/oder bis Monat). Wer möchte, kann unter **Einstellungen → KI-Funktionen** bei „Steuerberater-Auswertungen (BWA) auslesen“ den Schalter „Einschalten“ umlegen. Dann geht eine BWA, die der Server nicht lesen konnte, als ganze PDF an den gewählten KI-Anbieter, auch mit Lohnkonten. Standard ist aus.
- **Zeilen ändern:** Jede Zeile lässt sich ändern, einer anderen Kostengruppe zuordnen oder löschen. Selbst angelegte oder geänderte Zeilen sind mit „von Hand geändert“ markiert und bleiben beim „Neu lesen“ unverändert. Gelöschte gelesene Zeilen kommen beim nächsten „Neu lesen“ wieder.
- Gelesene Zeilen wirken sofort im Rechner, eine Freigabe gibt es nicht.
- **Falsche Datei hochgeladen?** „BWA löschen“ oben im Fenster löscht die BWA mit allen Kostenzeilen nach einer Rückfrage. Das lässt sich nicht rückgängig machen. Kam die Datei per E-Mail, bleibt der Anhang in der E-Mail erhalten.
