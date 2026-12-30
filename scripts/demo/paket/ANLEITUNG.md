# ERP-Demo zum Ausprobieren

Ein erfundener Handwerksbetrieb („Mustermann Metallbau GmbH“) mit Beispieldaten: Anfragen, laufende und abgeschlossene Projekte mit Angeboten, Rechnungen, Stunden, Material, Bautagebuch, E-Mails und Auswertungen. Alles läuft nur auf Ihrem eigenen Rechner. Sie können frei herumklicken, ändern und löschen; ein Doppelklick setzt alles wieder auf Anfang.

**Download:** [ERP-Demo.zip](https://github.com/Winfo2024Kuhn/ERP-System-fuer-Handwerksbetriebe/releases/download/demo/ERP-Demo.zip)

## Was Sie brauchen

- Einen Rechner mit **Windows 10/11** oder **macOS**, 8 GB Arbeitsspeicher, etwa 3 GB freien Platz
- **Docker Desktop** in einer aktuellen Version (kostenlos für kleine Betriebe): [docker.com/products/docker-desktop](https://www.docker.com/products/docker-desktop/)
- Beim ersten Start eine Internetverbindung (Docker lädt etwa 1 GB herunter)

## Einmal einrichten

1. **Docker Desktop installieren** und einmal starten. Den Fragen bei der Installation einfach zustimmen, eine Anmeldung bei Docker ist nicht nötig („Skip“ bzw. „Continue without signing in“).
   - *Windows:* Die Installation richtet „WSL 2“ ein und verlangt danach oft einen Neustart des Rechners.
   - Docker Desktop ist bereit, wenn unten links „Engine running“ steht (grün).
2. **ERP-Demo.zip herunterladen** und entpacken, z. B. auf den Desktop. Es entsteht ein Ordner „ERP-Demo“.

## Demo starten

Im Ordner „ERP-Demo“ doppelklicken:

- *Windows:* **Demo starten.cmd**
- *macOS:* **Demo starten.command**

Ein schwarzes Fenster zeigt, was passiert. Beim ersten Mal dauert es einige Minuten (Download und Einfüllen der Beispieldaten), danach unter einer Minute. Zum Schluss öffnet sich der Browser mit **http://localhost:8080**.

**Anmelden:** Benutzer `demo`, Passwort `demo123`

Verschickte E-Mails gehen nicht wirklich hinaus. Sie landen in einem Test-Postfach unter **http://localhost:8025**, dort können Sie sie ansehen.

## Zum Ausprobieren: der Wareneingang

Ware kommt an, in der Werkstatt wird am Handy geprüft, das Büro klärt den Rest. So sehen Sie den ganzen Weg:

1. **Prüfen:** Handy-App öffnen (Adresse unter „Gut zu wissen“) und auf **Ware angekommen** tippen. Bei Lieferschein **SB-LS-77930** passt alles. Bei **SM-LS-795** kamen nur 150 von 200 Schrauben.
2. **Mangel sehen:** Am PC **Einkauf → Bestellungen**, Reiter **Wareneingang**, Lieferschein **SB-LS-77901**. Zwei von zehn Rohren fehlen, mit Foto. Die Rechnung **SB-24630** steht deshalb unter **Offene Posten** auf „Zurückgestellt“.
3. **Klären:** „Mangel klären“ anklicken, „Nachgeliefert“ wählen und **Speichern**. Danach ist die Rechnung wieder frei.
4. **Nachweisen:** Projekt **Neubau Wohnanlage Hafen, Haus B**, Reiter **Wareneingang**. Hier steht für den Prüfer, was wann von wem kontrolliert wurde, mit Werkstoff und Charge.

## Beenden und auf Anfang setzen

- **Demo beenden** – hält die Demo an. Ihre Eingaben bleiben, „Demo starten“ macht dort weiter. Wer Docker Desktop schließt, beendet die Demo ebenfalls.
- **Demo zuruecksetzen** – löscht alles, was Sie in der Demo eingegeben haben, und lädt die Beispieldaten frisch, mit dem heutigen Datum. Holt dabei auch die neueste Version.
- **Ganz entfernen:** in Docker Desktop unter „Containers“ den Eintrag **erp-demo** löschen und unter „Volumes“ die vier Einträge **erp-demo_…**. Danach den Ordner „ERP-Demo“ löschen.

## Gut zu wissen

- Die Demo ist **nur auf diesem Rechner** erreichbar. Handy, Tablet oder andere Rechner im Büro kommen nicht hinein; das ist Absicht, denn Passwort und Zugangscodes der Demo sind öffentlich bekannt. Bitte keine echten Passwörter oder Kundendaten eintragen.
- Die Handy-App (Zeiterfassung, Bautagebuch) können Sie trotzdem ansehen: im Browser auf **http://localhost:8080/zeiterfassung/#token=de300000-0000-4000-8000-000000000002** (angemeldet als Max Mustermann). Am besten das Browserfenster schmal ziehen.
- KI-Funktionen, E-Mail-Abruf und Telefon-Anbindung sind in der Demo aus, weil sie Zugänge nach außen bräuchten.
- Die Beispiel-PDFs der Demo sind schlichte Platzhalter. Ein Angebot oder eine Rechnung, die Sie selbst im Dokumenteditor erzeugen, bekommt den richtigen Briefbogen.

## Wenn etwas nicht klappt

| Meldung oder Problem | Lösung |
| --- | --- |
| „Docker läuft nicht“ (unter Windows: „Docker laeuft nicht“) | Docker Desktop starten und warten, bis „Engine running“ erscheint. Dann noch einmal doppelklicken. |
| *macOS:* „kann nicht geöffnet werden, da es von einem nicht verifizierten Entwickler stammt“ | Einmal mit **Rechtsklick → Öffnen** starten. Bei neueren macOS-Versionen stattdessen: Systemeinstellungen → Datenschutz & Sicherheit → unten „Trotzdem öffnen“. |
| *Windows:* „Der Computer wurde durch Windows geschützt“ | „Weitere Informationen“ → „Trotzdem ausführen“. |
| *Windows:* „Sicherheitswarnung: Der Herausgeber konnte nicht verifiziert werden“ | „Ausführen“ klicken. Damit die Frage nicht bei jedem Start kommt: vor dem Entpacken Rechtsklick auf die ZIP-Datei → Eigenschaften → unten „Zulassen“ anhaken → OK, dann neu entpacken. |
| „Die Demo ist nicht rechtzeitig hochgefahren“ | Beim ersten Start braucht ein langsamer Rechner manchmal länger. Einfach noch einmal doppelklicken. |
| „Port 8080 oder 8025 schon belegt“ | Ein anderes Programm nutzt diese Adresse, oft eine zweite Demo. Andere Demo beenden oder den Rechner neu starten. |
| Docker Desktop meldet „Virtualization support not detected“ | Die Virtualisierung ist im BIOS/UEFI ausgeschaltet. Das schaltet am besten jemand mit etwas Technikerfahrung ein (Stichwort „Intel VT-x“ bzw. „AMD-V“). |
| Die Seite bleibt weiß oder lädt nicht | Ein paar Sekunden warten und neu laden. Hilft das nicht: „Demo beenden“, dann „Demo starten“. |
| Sonst etwas | „Demo zuruecksetzen“ doppelklicken. Hilft das nicht, den Text aus dem schwarzen Fenster kopieren und uns schicken. |

## Und danach?

Die Demo ist zum Anschauen. Für den echten Betrieb mit Ihren eigenen Daten, E-Mail-Postfach und Handys der Mitarbeiter läuft das ERP auf einem Rechner oder Server, der dauerhaft an ist. Wie das geht, steht in der [Installationsanleitung](https://github.com/Winfo2024Kuhn/ERP-System-fuer-Handwerksbetriebe/blob/main/docs/INSTALLATION.md).
