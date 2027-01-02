# Einstellungen, Firma und Benutzer

Die Grundeinrichtung des Programms darf nur ein Admin vornehmen. Er findet sie unter **Vorlagen & Stammdaten → Einstellungen** (Reiter „E-Mail“, „Dateien“, „KI-Funktionen“, „Zeiterfassung“, „Kalender“, „Nummern & Belege“, „Telefon“, „Lieferanten-Shops“, „Abteilungen & Rechte“), unter **Vorlagen & Stammdaten → Firma** und oben rechts im Benutzermenü unter „Benutzer verwalten“. Für alle anderen Benutzer sind diese Menüpunkte ausgeblendet. Ein grünes Häkchen am Reiter heißt „Eingerichtet“.

**So ist die Seite aufgebaut:** Oben wählst du den Reiter, links das Thema, rechts steht immer genau dieses eine Thema. Unter vielen Themen steht links klein der gespeicherte Stand, z. B. „seit 01.03.2025“. Im schmalen Fenster wird aus der Liste links eine Auswahl über dem Thema. „Speichern“ sitzt unten an der Karte und gilt für dieses Thema; links daneben steht „Alles gespeichert“ oder „Ungespeicherte Änderungen“. Wechselst du mit ungespeicherten Änderungen das Thema, den Reiter oder die Seite, fragt das Programm vorher nach. Wird gerade noch gespeichert, wartet der Wechsel, bis das fertig ist; mit „Hier bleiben“ brichst du nur den Wechsel ab, nicht das Speichern. Die Adresse oben im Browser zeigt auf das offene Thema (z. B. `…/einstellungen#zeiterfassung/datev`), du kannst sie als Lesezeichen speichern.

## Ersteinrichtung

1. Auf der Anmeldeseite im Reiter „Neues Konto“ das erste Konto erstellen. Es wird automatisch Admin. Danach verschwindet der Reiter; weitere Konten entstehen nur noch über „Benutzer verwalten“.
2. Nach der Anmeldung öffnet sich die Seite „SYSTEM EINRICHTEN“. Mindestens das E-Mail-Postfach einrichten (siehe nächster Abschnitt), die KI ist freiwillig.
3. „Einrichtung abschließen“. Solange das E-Mail-Postfach unvollständig ist, kommt der Admin immer wieder auf diese Seite.

## Anmelden über ein Lesezeichen

Wer nicht angemeldet ist und eine Seite direkt öffnet (Lesezeichen, Link aus einer E-Mail, z. B. den Kalender), landet zuerst auf der Anmeldeseite. Nach dem Anmelden öffnet sich genau die Seite, die man aufrufen wollte, statt der Projektliste. Ist die Ersteinrichtung noch nicht abgeschlossen, kommt der Admin zuerst auf „SYSTEM EINRICHTEN“.

## E-Mail-Postfach einrichten

Unter **Einstellungen → E-Mail**, Karte „Postfächer“ → „Neues Postfach“:

1. „E-Mail-Adresse“ und „Passwort“ eintragen, optional „Angezeigter Name“ (den sieht der Empfänger).
2. Beim **ersten** Postfach sind die „Server-Einstellungen“ schon aufgeklappt: „Server für den Versand (SMTP)“ und „Server für den Abruf (IMAP)“ sind Pflicht (meist Ports 465 und 993). Weitere Postfächer übernehmen die Server vom Hauptpostfach.
3. Mit „Verbindung testen“ prüfen (optional mit einer Adresse für eine Test-Mail).
4. „Speichern“.

Häkchen im Postfach:
- „Hauptpostfach“: darüber geht alles raus, wofür kein anderes Postfach passt. Es gibt genau eins.
- „Für Rechnungen & Mahnungen“: Rechnungen, Mahnungen, Angebote und Auftragsbestätigungen gehen über dieses Postfach raus.
- „Eingeschaltet“: aus heißt keine Abholung und nicht als Absender wählbar.
- „Läuft aus“: E-Mails kommen noch an, neue gehen aber nicht mehr darüber raus.

Spam auf dem Mail-Server: Ist im Postfach „Spam auch auf dem Mail-Server in den Spam-Ordner verschieben“ eingeschaltet (Standard), verschiebt das Programm alle zwei Minuten, was es als Spam führt, auch auf dem Server aus dem Posteingang in den Spam-Ordner – die E-Mail verschwindet dann auch am Handy und in Outlook aus dem Posteingang. „Kein Spam“ holt sie dort zurück – auch wenn der Haken inzwischen aus ist. Gelöscht wird dabei nichts; E-Mails mit Projekt, Lieferant oder Anfrage und E-Mails in Unterordnern bleiben, wo sie sind. Den Spam-Ordner erkennt das Programm selbst; unter „Spam-Ordner auf dem Server“ lässt er sich von Hand wählen (Posteingang, Papierkorb, Gesendet und Entwürfe stehen nicht zur Wahl). Holt jemand eine E-Mail am Handy aus dem Spam-Ordner zurück, löscht das Programm sie dort nicht.

Ein Postfach, das schon E-Mails hat, lässt sich nicht löschen, nur ausschalten. Welcher Benutzer welches Postfach als eigenes hat, legt man unter „Benutzer verwalten“ fest.

## Wer sieht welches Postfach?

Unter **Einstellungen → Abteilungen & Rechte**, Thema „E-Mail-Postfächer“, für jedes Postfach „Alle im Betrieb“ oder „Nur bestimmte“ wählen und bei „Nur bestimmte“ Abteilungen und Benutzer anhaken, dann unten „Speichern“ (gilt für alle geänderten Postfächer auf einmal). Hauptpostfach und Rechnungs-Postfach sieht immer jeder; der Inhaber und Admins sehen ihr Postfach immer.

## Abteilungen anlegen, umbenennen, löschen

Unter **Einstellungen → Abteilungen & Rechte → Abteilungen**:

- **Anlegen:** Namen ins Feld „Neue Abteilung …“ tippen (z. B. „Montage“) und „Abteilung hinzufügen“. Die neue Abteilung steht sofort links unter „Rechte je Abteilung“; dort anklicken und ihre Rechte anhaken. Zwei Abteilungen mit demselben Namen gibt es nicht (Groß-/Kleinschreibung zählt nicht).
- **Umbenennen:** Stift neben der Abteilung. Nur der Name ändert sich; Mitarbeiter, Arbeitsgänge und Rechte bleiben zugeordnet.
- **Löschen:** Papierkorb. Das geht erst, wenn kein Mitarbeiter (auch kein ausgeschiedener) und kein Arbeitsgang mehr zur Abteilung gehört; sonst sagt das Programm, was noch zugeordnet ist. Mit der Abteilung verschwinden ihre Rechte und ihre Freigaben für E-Mail-Postfächer.

Welcher Mitarbeiter zu welcher Abteilung gehört, legt ein Admin beim Mitarbeiter fest. Die Arbeitsgänge einer Abteilung pflegt der Admin unter **Vorlagen & Stammdaten → Arbeitsgänge**; diese Seite sehen nur Admins, und nur Admins dürfen Arbeitsgänge und Stundensätze anlegen, ändern oder löschen. Was eine Stunde kosten muss, rechnet dort der Knopf „Was muss meine Stunde kosten?“ aus, siehe [Stundensatz ausrechnen](stundensatz-rechner.md). Die Auswahl der Arbeitsgänge beim Stempeln und in der Zeiterfassung sehen weiterhin alle.

## Rechte pro Abteilung

Unter **Einstellungen → Abteilungen & Rechte** links bei „Rechte je Abteilung“ die Abteilung anklicken, rechts die Rechte anhaken und „Speichern“:

- **„Dokumente & Belege“:** je Belegart (Angebot, Auftragsbestätigung, Lieferschein, Rechnung, Gutschrift, Sonstiges, Belege für Kasse und Bank, Werkstoffzeugnis) „Sehen“ und „Scannen“. Wer eine Art scannen darf, kann sie in der Handy-App unter „Dokumente scannen“ fotografieren. Andere Arten nimmt das Programm nicht an und sagt das direkt. „Belege (Kasse, Bank)“ schließt alle Arten ein. Siehe [Dokumente scannen](dokumente-scannen.md).
- **„Eingangsrechnungen“:** „Rechnungen genehmigen“ (sieht alle, darf freigeben, Bankverbindungen bestätigen und überweisen) oder „Genehmigte Rechnungen sehen“ (sieht nur freigegebene, darf sie überweisen und als bezahlt markieren, z. B. die Buchhaltung).
- **„Zeiterfassung & Telefon“:** „Zeiterfassung im Menü sehen“ sowie „Anrufe & Anrufbeantworter“.
- **„Preise“:** „Aufschläge ändern“. Wer das Recht hat (die Abteilung angehakt oder Admin), sieht in der Artikelübersicht den Knopf „Aufschläge“. Alle anderen sehen den Knopf nicht. Der Aufschlag direkt am Artikel (Reiter „Für Angebote“) bleibt davon unberührt und kann weiterhin jeder ändern. Neue Abteilungen haben das Recht zunächst nicht.
- **„Push-Nachrichten aufs Handy“:** „Kunde hat angenommen“ und „Neue Anfrage über Webseite“.
- **„Finanzen & Controlling“:** „Darf „Finanzen & Controlling“ sehen“ und „Darf Löhne & Lohnabrechnungen sehen“ (siehe unten).

Die Rechte wirken über den Mitarbeiter, mit dem ein Benutzer verknüpft ist. Ein Benutzer ohne verknüpften Mitarbeiter bekommt diese Rechte nicht – auch ein Admin braucht für das Telefon ein solches Abteilungsrecht.

„Zeiterfassung im Menü sehen“ steuert, wer am PC den Bereich **Zeiterfassung** bekommt: Ohne Haken bleibt davon nur „Urlaubsanträge“ für die eigenen Anträge, und das Programm gibt Zeiten, Abwesenheiten, Urlaubsanträge und Monatsabschlüsse anderer Mitarbeiter an diesen Zugang nicht mehr heraus. „Monatsabschluss“, „Report Centre“, „Zeitkonten“, „Feiertage“ und „Lange Krankheit“ sehen auch mit Haken nur Administratoren, ebenso die Arbeitszeit im Mitarbeiter-Stammblatt. Im Termin-Kalender sieht er kranke Kollegen nur als „Abwesend“. Administratoren und die Geschäftsführung sehen den Bereich immer, die Geschäftsführung ohne Admin-Rolle aber ohne diese fünf Seiten. Nach dem Update ist der Haken bei allen Abteilungen aus: Zunächst sehen nur Administratoren und die Geschäftsführung die Zeiterfassung und die Krankheit anderer. Hake danach die Abteilungen an, die die Zeiterfassung brauchen (meist das Büro). Ebenfalls ohne Zugang sind Zugänge ohne verknüpften Mitarbeiter (außer Admin), Mitarbeiter ohne Abteilung und inaktive Mitarbeiter. Die Handy-App (Stempeln, Urlaub beantragen) ist davon nicht betroffen. Abteilungen legt man im selben Reiter unter „Abteilungen“ an (siehe „Abteilungen anlegen, umbenennen, löschen“) und weist sie beim Mitarbeiter zu.

„Darf „Finanzen & Controlling“ sehen“ steuert, wer den Bereich **Finanzen & Controlling** bekommt (Offene Posten, Rechnungen, Kasse, Belege, Mietabrechnung, Erfolgsanalyse, Kostenstellen): Ohne Haken verschwindet er am PC und in der Handy-Ansicht aus dem Menü, und ruft jemand eine dieser Seiten direkt auf, steht dort „Finanzen & Controlling ist für deinen Zugang ausgeblendet.“ Admins und der Geschäftsführer sehen den Bereich immer. Lohnbeträge sieht man damit noch nicht.

„Darf Löhne & Lohnabrechnungen sehen“ gibt einer Abteilung die Löhne frei: Lohnabrechnungen, Stundenlöhne und Monatslöhne in den Mitarbeiter-Stammdaten, den Stundenlohn-Verlauf und die Lohnkosten in der Erfolgsanalyse. Ändern können Löhne und Lohnabrechnungen nur Admins. Admins und der Geschäftsführer sehen Löhne immer; in der Handy-App sind Löhne nie sichtbar. Mehr dazu unter [Mitarbeiter & Lohn](mitarbeiter-lohn.md).

## Ablageort für Zeichnungen und Tabellen

Unter **Einstellungen → Dateien → Ablageort** den Ordner eintragen (das Feld heißt „Ordner auf diesem Rechner“, in Docker oder unter Linux „Ordner auf dem Server“), mit „Ordner prüfen“ testen und „Speichern“. Optional die „Netzwerk-Adresse für Kollegen“ (beginnt mit \\). Dort legt das Programm Zeichnungen (HiCAD, Tenado) und Excel-Tabellen aus den Projekten ab.

Was du als Ordner eintragen kannst, hängt vom Rechner ab, auf dem das Programm läuft. Unter Windows geht z. B. C:\Zeichnungen, ein Netzlaufwerk oder eine Netzwerk-Adresse. In Docker oder unter Linux ist es ein Ordner auf dem Server wie /app/uploads/CADdrawings; meist passt der eingetragene schon. In Docker muss er unter /app/uploads liegen. Laufwerke wie Z: gehen dort nicht.

Was unter den Feldern steht, hängt davon ab, wie das Programm bei euch läuft:

- **Programm auf einem Windows-Rechner:** „So gibst du den Ordner im Netzwerk frei“ erklärt die Freigabe Schritt für Schritt. „Oder: Ordner automatisch freigeben“ nimmt dir das ab.
- **Ordner-Freigabe des ERP läuft:** Der Kasten „Ordner-Freigabe des ERP ist eingeschaltet“ zeigt die Adresse zum Eintragen (siehe unten).
- **Programm in Docker oder unter Linux, Ordner-Freigabe läuft nicht:** Der Kasten „Ordner-Freigabe für Kollegen (optional)“ sagt, wozu sie da ist. Du brauchst sie nur, wenn ihr Zeichnungen und Tabellen direkt am PC öffnen wollt. Einschalten kann sie, wer euren Server betreut. Hochladen und Herunterladen gehen auch ohne. Ist der Ordner bei euch schon anders freigegeben, trag diese Adresse als Netzwerk-Adresse ein. Steht dort schon eine passende Adresse, musst du nichts tun.

Läuft auf dem Server die **Ordner-Freigabe des ERP** (eingerichtet vom Admin, siehe `deployment/docker-server/README.md`), zeigt die Karte den Kasten „Ordner-Freigabe des ERP ist eingeschaltet“ mit der Adresse (z. B. `\\erp-dateien.….ts.net\CADdrawings`). „Diese Adresse eintragen“ klicken und speichern – eine Windows-Freigabe braucht es dann nicht. Der Ordner ist nur über Tailscale erreichbar, im Büro wie unterwegs; die tägliche Sicherung nimmt ihn mit. Sicherheits-Updates für die Freigabe spielt der Server jede Nacht um 4:30 Uhr selbst ein; gibt es etwas Neues, ist der Ordner dann ein bis zwei Minuten nicht erreichbar.

## Dateien direkt am PC öffnen (Excel, HiCAD, Tenado)

Damit eine Excel-Tabelle oder Zeichnung aus einem Projekt oder einer Anfrage direkt im passenden Programm aufgeht statt im Download-Ordner zu landen, braucht jeder PC einmal ein kleines Hilfsprogramm. Unter **Einstellungen → Dateien → Dateien am PC öffnen** gibt es dafür „Für Windows herunterladen“ und „Befehl für Mac erstellen“ (geht erst, wenn unter „Ablageort“ die Netzwerk-Adresse eingetragen und gespeichert ist).

- **Windows:** Die heruntergeladene Datei doppelt anklicken. Warnt Windows („Der Computer wurde durch Windows geschützt“), auf „Weitere Informationen“ und „Trotzdem ausführen“ klicken. Administrator-Rechte braucht es nicht.
- **Mac:** „Befehl für Mac erstellen“ und „Kopieren“ klicken. Am Mac das Programm „Terminal“ öffnen (⌘ + Leertaste, „Terminal“ tippen, Enter), den Befehl einfügen (⌘ + V) und Enter drücken. Fertig ist es, wenn „Fertig!“ erscheint. Der Befehl gilt 10 Minuten und nur einmal; danach (oder wenn das Terminal „error: 404“ meldet) einfach einen neuen erstellen. Den Befehl gibt es nur, wenn das Programm über die https-Adresse geöffnet ist (z. B. die Tailscale-Adresse). Eine heruntergeladene Einrichtungs-Datei würde macOS sperren („Apple konnte nicht überprüfen …“), über das Terminal gibt es diese Sperre nicht. Administrator-Rechte braucht es nicht.

Beim ersten Klick auf eine Datei fragt der Browser, ob er den Link öffnen darf – erlauben. Mit der Ordner-Freigabe des ERP bringt die Einrichtung Benutzer und Passwort des Ordners gleich mit, am PC muss niemand etwas eintippen. Bei einer Windows-Freigabe fragt der PC beim ersten Verbinden einmal danach. Das Hilfsprogramm hält sich selbst aktuell, wenn das Programm über https geöffnet wird (z. B. über die Tailscale-Adresse); eine neue Ordner-Adresse holt es sich beim ersten Klick. Wurde die Adresse auf die Ordner-Freigabe des ERP umgestellt, das Hilfsprogramm an jedem PC einmal neu einrichten, damit der Zugang dazukommt.

**Von unterwegs** klappt es über Tailscale: mit der Ordner-Freigabe des ERP von selbst, bei einer Windows-Freigabe, wenn auf dem Rechner mit dem Ordner einmal `deployment/openfile-launcher/Freigabe-Tailscale.ps1` als Administrator ausgeführt wurde.

## KI-Funktionen einschalten

Unter **Einstellungen → KI-Funktionen → Anbieter** den Anbieter wählen, seinen Schlüssel eintragen, mit „Verbindung testen“ prüfen und „Schlüssel speichern“. Was über welchen Anbieter läuft, steht unter „Funktionen“. Die KI ist freiwillig. Ohne Schlüssel fehlen die KI-Hilfe in der Menüleiste, die Text-Verbesserung beim E-Mail-Schreiben, das automatische Auslesen von Belegen (E-Rechnungen liest das Programm trotzdem), der Vorschlag beim Nachtragen einer Lohnabrechnung („Lohnabrechnungen auslesen“) und die Spracheingabe in der Handy-App. Mit Schlüssel gehen Belege, Texte und Sprachaufnahmen zur Verarbeitung an Google; beim Lohn-Vorschlag die ganze PDF und (beim Nachtragen und Korrigieren) der Name der gesuchten Person. Das passiert sofort, wenn man in den Fenstern „Lohnabrechnung nachtragen“, „Lohnabrechnung bearbeiten“ oder „Sammel-PDF zuordnen“ eine PDF ablegt, nicht erst auf Knopfdruck. Eine Sammel-PDF enthält die Lohnabrechnungen aller darin genannten Mitarbeiter, also gehen deren Namen und Lohndaten mit. PDFs ab 14 MB gehen nicht an die KI. Gespeichert wird beim Auslesen nichts. Der Papierkorb neben „Schlüssel speichern“ löscht den gespeicherten Schlüssel; ist kein anderer hinterlegt, danach sind alle KI-Funktionen aus, schon ausgelesene Daten bleiben erhalten.

Fünf KI-Funktionen (**KI-Funktionen → Funktionen**) bleiben auch mit Schlüssel aus, bis man ihren Schalter „Einschalten“ umlegt (mit Rückfrage). Die Zustimmung gilt nur für den gewählten Anbieter; wechselt man ihn, ist der Schalter wieder aus. Die Meldung nach dem Wechsel sagt, wie viele Funktionen das betrifft. Unter „Funktionen“ schaltet man sie für den neuen Anbieter wieder ein. Ein Ersatz-Anbieter springt für diese fünf nie ein.

Der Kasten oben sagt, ob alles läuft. **Grün** heißt: Alles, was eingeschaltet ist, läuft. Funktionen, die du nicht eingeschaltet hast, zählt er nur mit. **Gelb** heißt: Eine Funktion sollte laufen, tut es aber nicht, meist weil der Schlüssel ihres Anbieters fehlt und kein Ersatz einspringt. Beispiel: Du hast einen Schlüssel für Google Gemini und schaltest von den fünf Funktionen nur „E-Mail-Texte verbessern“ ein. Der Kasten bleibt grün und sagt „4 sind nicht eingeschaltet“. Trägst du einen Schlüssel für Mistral ein und stellst darauf um, bleibt er ebenfalls grün, aber „E-Mail-Texte verbessern“ ist aus, bis du die Funktion für Mistral neu einschaltest. Löschst du danach den Schlüssel für Mistral und Ersatz-Anbieter sind erlaubt, wird er gelb: „E-Mail-Texte verbessern“ läuft nicht mehr, für die übrigen Funktionen springt Google Gemini ein. Sind Ersatz-Anbieter nicht erlaubt, wird er grau. **Grau** heißt: Es läuft keine KI-Funktion.

- „Steuerberater-Auswertungen (BWA) auslesen“: Erst dann geht eine BWA, die der eigene Server nicht lesen konnte, als ganze PDF an den KI-Anbieter, auch mit Lohnkonten. Details: [Stundensatz ausrechnen](stundensatz-rechner.md#bwa-vom-steuerberater).
- „Unklare E-Mails auf Spam prüfen“: Klare Fälle entscheidet das Programm selbst. Nur bei unklaren E-Mails gehen Absender, Betreff und die ersten rund 1.000 Zeichen Text an den KI-Anbieter, keine Anhänge. E-Mails von bekannten Kunden und Lieferanten gehen nie an die KI. Passt der Absendername nicht zur Adresse, fragt das Programm die KI nicht: Eine neue E-Mail bleibt dann mit „Vielleicht Spam“ im Posteingang. E-Mails, die älter als 3 Tage sind (z. B. beim ersten Abruf eines neuen Postfachs), gehen nie an die KI. Ist sich die KI sicher, sortiert sie die E-Mail in Spam, Newsletter oder Posteingang; wirkt eine E-Mail nach den Regeln schon ziemlich verdächtig, behält sie den Hinweis „Vielleicht Spam“ aber auch dann, wenn die KI sie für echt hält. Sonst bleibt sie mit „Vielleicht Spam“ im Posteingang (siehe [E-Mail-Center](email-center.md#vielleicht-spam)). Unter dem Schalter steht die Tagesgrenze: „Höchstens … Prüfungen pro Tag“, erlaubt sind 0 bis 5.000, gespeichert wird mit „Grenze speichern“. Darunter steht „Heute geprüft: 12 von 200“. Ist die Grenze erreicht, geht bis zum nächsten Tag keine E-Mail mehr an die KI; mit 0 wird die KI nie gefragt. Admins sehen dort außerdem „Erkennung in den letzten 30 Tagen“: wie oft jemand im Betrieb von Hand „Ist Spam“ oder „Kein Spam“ geklickt hat (auch am Hinweis „Vielleicht Spam“), wie viel automatisch aussortiert und von der KI geprüft wurde und wie viele „Vielleicht Spam“ noch offen sind („ansehen“ öffnet den gefilterten Posteingang). Je kleiner diese Zahlen, desto besser trifft die Erkennung; viele Klicks auf „Ist Spam“ heißen, es rutscht zu viel durch.
- „E-Mail-Signaturen gestalten“: Erst dann kann ein Admin Signaturen mit der KI gestalten. An den KI-Anbieter gehen der Wunsch, der Aufbau der Signatur mit Platzhaltern und die Musterbilder, die er hinzufügt, vollständig mit allem, was darauf zu sehen ist. Firmenangaben, Nummern, Adressen und Bilder ersetzt das Programm vorher, soweit es sie erkennt. Namen und anderer fest eingetippter Text gehen mit. Ausgeschaltet bleiben bestehende Signaturen gleich, fertige Aufbauten und eigenes HTML gehen weiter. Details: [E-Mail-Center](email-center.md#eigenes-html-und-ki-nur-admin).
- „E-Mail-Texte verbessern“: Erst dann geht der Knopf „Text verbessern“ beim E-Mail-Schreiben. An den KI-Anbieter gehen der eigene Text und beim Antworten die zitierte Mail. Text aus der Vorlage und Tabellen gehen nicht mit; nur beim Senden einer Bestellung geht der ganze Text im Nachrichtenfeld mit. Bekannte Namen, Adressen, Telefonnummern und Belegnummern tauscht das Programm auch hier vorher aus, wie bei den Antworten im nächsten Punkt beschrieben. Die KI ändert nur etwas, wenn man auf den Knopf klickt, und „Rückgängig“ holt den alten Text zurück. Ausgeschaltet ist der Knopf für alle gesperrt und sagt, wo man ihn einschaltet. Details: [E-Mail-Center](email-center.md#texte-mit-der-ki-schreiben).
- „E-Mail-Antworten vorschlagen“: Erst dann geht der Knopf „Antwort schreiben“ beim Antworten. An den KI-Anbieter gehen die Mail, auf die geantwortet wird, der Betreff und die Stichworte. Bekannte Namen, Adressen, Telefonnummern und Belegnummern tauscht das Programm vorher gegen Beispiele wie Max Mustermann aus und setzt danach die echten wieder ein. Einen Namen, den das Programm nicht kennt, kann es übersehen. Details: [E-Mail-Center](email-center.md#texte-mit-der-ki-schreiben).

Unter **KI-Funktionen → Webseiten-Anfragen** schaltest du „Spaß-Anfragen automatisch prüfen“ ein. Das Programm achtet dann auf offensichtlichen Unsinn aus dem Anfrageformular der Webseite; abgewiesen oder in der Anfragenliste markiert wird dabei noch nichts.

## Zeiterfassung einrichten

Unter **Einstellungen → Zeiterfassung**:
- „Start der Zeiterfassung“: siehe [Monatsabschluss](monatsabschluss.md).
- „Resturlaub“ und „Urlaub im Eintrittsjahr“: siehe [Arbeitszeit, Urlaub und Feiertage](arbeitszeit-urlaub-feiertage.md).
- „Zeiten nachträglich ändern“: Dürfen Mitarbeiter ohne Admin-Recht am PC auch Zeiten ändern, die nicht von heute sind? „Nur am selben Tag“ ist voreingestellt, „Auch nachträglich“ erlaubt es. Admins dürfen immer. Siehe [Zeiterfassung](zeiterfassung.md#wer-darf-zeiten-ändern).
- „Stunden für den Steuerberater“: Iststunden oder Sollstunden im monatlichen Versand aus dem Report Centre.
- „DATEV“: siehe [DATEV-Export](datev-lodas-export.md). Oben rechts in der Karte schaltest du zwischen „Zugang & Stunden“, „Lohnarten“ und „Mitarbeiter“ um; ein „Speichern“ gilt für alle drei.
- „Link und QR-Codes“: die Adresse der Handy-App zum Kopieren und der Weg zum Mitarbeiter, dort „QR-Code“.
- „Zugang von unterwegs“: wie die Handys die App außerhalb des Büros erreichen. Empfohlen ist die Tailscale-App auf jedem Handy. Ohne App geht es mit „Über Tailscale Funnel freigeben“: Dann ist nur die Zeiterfassung aus dem Internet erreichbar, der Rest des ERP bleibt gesperrt. Die Schritte für beide Wege stehen in der Karte, Einzelheiten in der [Installationsanleitung](../INSTALLATION.md#variante-1b-tailscale-funnel--handys-ohne-tailscale-app).
- „Wareneingang“: „Nur Lieferschein scannen“ ist voreingestellt. Mit „Erweiterte Wareneingangskontrolle“ prüfen deine Leute am Handy, ob die gelieferte Ware zur Bestellung passt. Mängel kommen als Reklamation ins Büro, und die Rechnung wird zurückgestellt, bis alles geklärt ist. Siehe [Ware angekommen](wareneingang.md).

## Kalender: Website-Anfragen und wer was sieht

Unter **Einstellungen → Kalender** (nur Admins):

**Website-Anfragen**
- „Rückmelde-Termin automatisch anlegen“: Zu jeder Anfrage über die Website legt das Programm einen ganztägigen, pinken Termin „Rückmeldung: …“ an. Er steht am letzten Tag der Frist und verlinkt die Anfrage.
- „Antwort innerhalb von [3] bis [4] Werktagen“: Werktage sind Montag bis Freitag ohne Feiertage. Darunter steht ein Beispiel, z. B. „Kommt heute eine Anfrage, steht der Termin am Freitag, 18.12.“. Erlaubt sind 1 bis 30 Werktage, „Von“ nicht größer als „Bis“.
- Den Termin bekommen alle, deren Abteilung das Recht „Webseiten-Anfragen“ hat; gibt es niemanden, sieht ihn die ganze Firma. Eine geänderte Frist gilt nur für neue Anfragen.
- Damit die Frist auch in der Bestätigungsmail an den Kunden steht, trägst du im Mailtext `{{ANTWORTFRIST}}` ein (z. B. „3–4 Werktage“); `{{ANTWORTFRIST_DATUM}}` liefert das Datum. „Kopieren“ legt den Platzhalter in die Zwischenablage, „Mailtexte für Dokumente öffnen“ führt zu den Vorlagen.
- „Speichern“.

**Wer sieht was** (eigenes Thema links)
- Je eine Zeile für Urlaub, Krankheit, Fortbildung und Zeitausgleich, Geburtstage der Mitarbeiter sowie Geburtstage von Kunden und Lieferanten samt ihren Ansprechpartnern.
- „Alle“ oder „Nur Abteilungen“; bei „Nur Abteilungen“ die Abteilungen anklicken, die es sehen sollen. Ist keine gewählt, sehen es nur Admin, Geschäftsführung und die Person selbst.
- Admin und Geschäftsführung sehen immer alles, jeder sieht seine eigenen Einträge. Wer Krankheit nicht sehen darf, sieht nur „Abwesend“ ohne Grund und Notiz; bei den anderen Arten fehlt der Eintrag ganz. Das gilt am PC und in der Handy-App gleich.
- „Speichern“.

Die Info-Knöpfe neben „Website-Anfragen“ und „Wer sieht was im Kalender“ erklären, was im Hintergrund passiert.

## Nummern für Belege festlegen

Unter **Einstellungen → Nummern & Belege** (nur Admin) legst du fest, wie neue Nummern aussehen und wie sie hochzählen. Aufträge, Dokumente (Angebote, Rechnungen usw.) und Anfragen stellst du getrennt ein. Wer nichts ändert, bekommt weiter dieselben Nummern wie bisher.

1. Links „Aufträge“, „Dokumente“ oder „Anfragen“ wählen.
2. Bei „Format“ ein fertiges Format wählen:

| Format | Beispiel | Zählt neu |
| --- | --- | --- |
| „Wie bisher“ (nur Aufträge) | 2026/11/09600 | jedes Jahr, für jeden Kunden |
| „Keine eigene Nummer (wie bisher)“ (nur Anfragen) | – | – |
| „Bisheriges Format“ (nur Dokumente) | 2026/11/00042 | jeden Monat |
| „Einfach hochzählen“ | 42 | nie |
| „Mit Jahr“ | 2026-0042 | jedes Jahr |
| „Mit Jahr und Monat“ | 2026-11-0042 | jeden Monat |
| „Mit Kundennummer“ | 2026-10023-1 | jedes Jahr, für jeden Kunden |
| „Kunde im Jahr + laufende Zahl“ | 2026/11/09600 | jedes Jahr, für jeden Kunden |

3. Nach Wunsch einen „Text davor“ (z. B. `A-`) und einen „Text dahinter“ eintragen. Bei Dokumenten hat jede Dokumentart ihren eigenen Text davor, z. B. `RE-` für die Rechnung. Alle diese Felder dürfen leer bleiben.
4. Rechts zeigt „So sieht es aus“ Beispiele. Geht ein Muster nicht, steht dort der Grund, und „Speichern“ bleibt gesperrt.
5. „Speichern“ und die Rückfrage bestätigen. Das gilt nur für neue Belege, bestehende Nummern ändern sich nicht.

**Eigenes Muster:** „Als eigenes Muster anpassen“ übernimmt das gewählte Format in das Feld „Muster“. Die Bausteine darunter (Jahr, Monat, Kundennummer, Kunde im Jahr, Laufende Zahl, Trennzeichen) landen per Klick dort, wo der Cursor steht. Die laufende Zahl muss genau einmal vorkommen. Dazu stellst du ein, wann die Zahl neu beginnt („Zählt neu“), ob sie für den ganzen Betrieb oder für jeden Kunden zählt („Zählt getrennt“) und ob sie bei 0 oder 1 anfängt.

**Kunde im Jahr:** Der erste Kunde im Jahr bekommt 001, der nächste neue Kunde 002. Diese Zahl behält er das ganze Jahr.

**Nächste Nummer:** Kommst du von einem anderen Programm, trag hier ein, bei welcher Zahl es weitergeht. Kleiner als eine schon vergebene Nummer geht nicht. Zählt das Programm für jeden Kunden getrennt, gibt es das Feld nicht.

**Folgedokumente übernehmen die Nummer** (nur Dokumente): Angebot, Auftragsbestätigung und Rechnung, die auseinander entstehen, bekommen dieselbe Zahl und nur einen anderen Text davor. Gibt es die Nummer schon, etwa bei der zweiten Teilrechnung, kommt hinten `-2` dran.

Jede Nummer wird nur einmal vergeben, auch wenn du einen Entwurf löschst. Lücken sind erlaubt, wenn du sie erklären kannst. Links unter „Protokoll der Änderungen“ steht, wer wann was umgestellt hat. Dieses Protokoll lässt sich nicht ändern oder löschen und gehört zum Prüfpaket für das Finanzamt.

## Skonto für Kunden einstellen

Unter **Einstellungen → Nummern & Belege → Skonto** (nur Admin) legst du fest, ob Kunden weniger zahlen dürfen, wenn sie schnell zahlen. Ab Werk ist Skonto ausgeschaltet.

| Auswahl | Was gilt |
| --- | --- |
| „Kein Skonto“ | Im ganzen Betrieb gibt es kein Skonto. Beim Kunden, auf neuen Angeboten und Rechnungen steht dazu nichts. |
| „Für alle Kunden gleich“ | Jedes neue Angebot bekommt dasselbe Skonto, eine Rechnung ohne Angebot auch. Prozent und Tage trägst du hier ein. Beim Kunden steht der Wert, er lässt sich dort aber nicht ändern. |
| „Je Kunde einstellbar“ | Beim Kunden legst du eigenes Skonto oder kein Skonto fest (siehe [Skonto beim Kunden](kunden.md#skonto-beim-kunden)). Mit „Skonto für alle, die nichts Eigenes haben“ gibst du einen Wert für alle übrigen vor. |

Erlaubt sind mehr als 0 bis 20 % und 1 bis 365 Tage. Links am Thema steht, was gerade gilt, zum Beispiel „Für alle: 2 % in 10 Tagen“.

Der Wert ist nur die Vorgabe für neue Angebote und für Rechnungen ohne Angebot. Entsteht ein Dokument aus einem anderen, übernimmt es, was dort steht, auch „kein Skonto“. Auf dem einzelnen Dokument lässt er sich [ändern oder abschalten](rechnungen.md#skonto-auf-der-rechnung). Bestehende Dokumente bleiben, wie sie sind, auch wenn du Skonto wieder ausschaltest. Ein Entwurf, der schon Skonto hat, behält es, bis du es dort abschaltest. Was im Angebot [zugesagt](rechnungen.md#was-im-angebot-zugesagt-ist) ist, kommt auch danach noch in die Rechnung. Was bei den Kunden eingetragen ist, bleibt gespeichert und gilt wieder, sobald du auf „Je Kunde einstellbar“ stellst.

## Mahnungen einstellen

Unter **Einstellungen → Nummern & Belege → Mahnungen** (nur Admin) schaltest du die automatischen Mahnungen ein und legst je Schritt eine Zahl fest: wie viele Tage das Programm nach der Fälligkeit wartet und wie viele Tage der Kunde nach jedem Schreiben Zeit zum Zahlen hat. Links am Thema steht „eingeschaltet“ oder „ausgeschaltet“. Der Ablauf mit Beispiel steht unter [Offene Posten und Mahnungen](offene-posten-und-mahnungen.md#automatisches-mahnen-einschalten-und-einstellen).

## Telefon (FRITZ!Box) anbinden

Unter **Einstellungen → Telefon → FRITZ!Box**:
1. In der FRITZ!Box einen Benutzer anlegen und den Zugriff für Anwendungen zulassen. „So richtest du die FRITZ!Box ein“ aufklappen, dort stehen die Schritte.
2. „Telefon-Anbindung aktiv“ anhaken, „Adresse der FRITZ!Box“, „Benutzer“ und „Passwort“ eintragen.
3. „Verbindung testen“. Danach die „Geschäftsnummern“ und „Anrufbeantworter“ anhaken, die das Programm abrufen soll.
4. „Speichern“.

**Keine FRITZ!Box als Router?** Du kannst eine FRITZ!Box hinter deinen Router hängen und nur zum Telefonieren nutzen. Dafür brauchst du die Telefonie-Zugangsdaten von deinem Anbieter. Stell die Box so ein, dass sie den Internetzugang deines Routers mitbenutzt (Betriebsart „IP-Client“), und gib ihr eine feste IP-Adresse. Sonst hat sie ein eigenes Netz und das ERP erreicht sie nicht. Diese Adresse trägst du als „Adresse der FRITZ!Box“ ein. Im Docker-Paket muss sie auch in der `.env` im ERP-Ordner bei `NETZSPERRE_AUSNAHMEN` stehen (Ports 49000 und 1012). Weitere Ausnahmen, die dort schon stehen, mit Komma getrennt behalten. Danach im selben Ordner `docker compose up -d netzsperre`. Ohne FRITZ!Box bleibt nur die Telefon-Anbindung aus, alles andere funktioniert normal.

Links gibt es drei weitere Themen. „Ältere Anrufe abrufen“ holt einmalig frühere Anrufe, „FRITZ!Box-Telefonbuch“ überträgt die Kontakte auf die Telefone. Unter „Telefon an diesem Rechner“ wählt man, welches Telefon bei „Zurückrufen“ klingelt. Wer die Anrufe sieht, regelt das Abteilungsrecht „Anrufe & Anrufbeantworter“.

Die Anrufe stehen unter **Kommunikation → Anrufe** (50 auf einmal), die Nachrichten unter **Kommunikation → Anrufbeantworter** (25 auf einmal), „Mehr laden“ holt jeweils die nächsten. Ein Klick auf einen verpassten Anruf oder eine Nachricht in der [Glocke](benachrichtigungen.md) öffnet die Liste und hinterlegt den Eintrag rosa. Ist er älter und steht nicht unter den ersten, holt das Programm ihn dazu und zeigt ihn ganz oben. Wechselt man danach den Filter oder Tag, verschwindet die Hervorhebung und die Liste zeigt wieder nur, was zum Filter passt. Ist der Eintrag inzwischen gelöscht, meldet das Programm „Der Anruf wurde nicht gefunden.“ bzw. „Die Nachricht wurde nicht gefunden.“

## Lieferanten-Shops (IDS) anbinden

IDS ist ein Standard der Großhändler (z. B. Würth, Berner, Sonepar). Damit holt man im Dokument-Editor Artikel samt Einkaufspreis direkt aus dem Online-Shop des Lieferanten (siehe [Rechnungen](rechnungen.md#material-aus-dem-lieferanten-shop-einfügen)). Einrichten darf das nur ein Admin, unter **Einstellungen → Lieferanten-Shops**:

1. „Shop-Anbindung nutzen“ einschalten. Ist der Schalter aus, ist der Knopf im Dokument-Editor für alle ausgeblendet; gespeicherte Zugänge bleiben erhalten.
2. „Shop-Zugang hinzufügen“, den Lieferanten wählen und eintragen: **Shop-Adresse** (die Einstiegsadresse für IDS, die der Lieferant mitteilt – nicht die normale Shop-Startseite, beginnt mit `https://`), **Kundennummer**, **Benutzername**, **Passwort**. Die Zugangsdaten bekommt man vom Lieferanten (bei Würth unter „Mein Würth → Kundeneinstellungen → IDS“ oder über den Außendienst).
3. „Eingeschaltet“ anhaken und speichern.
4. **Feld-Format:** „IDS-Connect 2.5 (Standard)“ passt für die meisten Shops. Steht im Zugangsblatt des Lieferanten nur `kndnr`, `name_kunde`, `pw_kunde` und `hookurl` (so bei Würth), oder meldet der Shop „Parameter ungültig“, „Nur Zugangsfelder“ wählen. Die Rücksprung-Adresse (`hookurl`) setzt das Programm selbst.

**Würth:** Das IDS-Zugangsblatt von Würth nennt Shop-Adresse (`…/ViewIDSCatalogService-IDSInBound`), `kndnr`, `name_kunde` und `pw_kunde`. Würth funktioniert mit „IDS-Connect 2.5 (Standard)“. Meldet der Würth-Tab „Error.Login.failed“, stimmt meist das Passwort nicht: Es endet oft mit einem **Punkt**, der beim Abtippen leicht verloren geht – mit dem Auge am Passwortfeld prüfen. In Würths eigenen Einstellungen sollte „Bestellauslösung im Warenkorb“ aus sein, dann wird im Shop nichts bestellt.

Was im Hintergrund passiert: Das Passwort wird verschlüsselt gespeichert (mit demselben Schlüssel wie die E-Mail-Postfächer) und nie wieder angezeigt; ein leeres Passwortfeld lässt das bisherige stehen. Beim Öffnen des Shops schickt der Browser die Zugangsdaten an den Shop. Den Warenkorb schickt der Shop über den Browser zurück an das Programm – im Shop wird nichts bestellt. Ist der Verschlüsselungsschlüssel nicht eingerichtet, lassen sich keine Passwörter speichern; die Seite weist darauf hin. Weil der Browser das Passwort an den Shop schickt, kann jeder, der am PC mit dem Programm arbeitet, es technisch einsehen – beim Lieferanten deshalb am besten einen eigenen IDS-Zugang ohne Bestellrechte anlegen lassen.

## Firmendaten pflegen

Unter **Vorlagen & Stammdaten → Firma** stehen oben sechs Reiter: „Firmendaten“, „Lohn-Stammdaten“, „Unfallversicherung“, „Steuerberater“, „Steuerprüfung“ und „Organigramm“ (siehe [Organigramm und Positionen](organigramm.md)). Links steht das Verzeichnis mit den Themen des Reiters, rechts immer genau das Thema, das du gerade bearbeitest. Unter vielen Themen steht klein, was gerade eingetragen ist. In einem schmalen Fenster wird das Verzeichnis zu einer Auswahlliste über dem Inhalt.

Der Reiter „Firmendaten“ hat fünf Themen:
- **Name und Anschrift:** Firmenname, Geschäftsführer oder Inhaber, Adresse und das Bundesland, nach dem sich die Feiertage richten (siehe [Feiertage](arbeitszeit-urlaub-feiertage.md)).
- **Kontakt:** Telefon, Fax, E-Mail, Website und „Bewertungs-Link (Google)“.
- **Logo und Firmenfarbe:** Das Logo erscheint auf allen PDFs. Hochladen und Löschen wirken sofort, ohne „Speichern“.
- **Steuer:** Steuernummer, USt-IdNr., Handelsregister und der Schalter „Kleinunternehmer (§ 19 UStG)“. Ohne Steuernummer oder USt-IdNr. lassen sich keine E-Rechnungen erstellen.
- **Bankverbindung:** IBAN, Bank und BIC.

Die automatischen Mahnungen stellst du unter **Einstellungen → Nummern & Belege → Mahnungen** ein (siehe [Mahnungen einstellen](#mahnungen-einstellen)).

Unten in der Karte steht „Alles gespeichert“ oder „Ungespeicherte Änderungen“. Wechselst du mit ungespeicherten Änderungen das Thema, den Reiter oder die Seite, fragt das Programm nach: „Verwerfen“ setzt alles auf den gespeicherten Stand zurück, „Abbrechen“ lässt dich weiter bearbeiten. Solange gespeichert wird, sind die Felder gesperrt, und ein Wechsel wartet, bis das Speichern fertig ist. Fehlt beim Speichern etwas in einem anderen Thema, öffnet das Programm dieses Thema.

**Kleinunternehmer (§ 19 UStG):** Der Schalter steht im Thema „Steuer“ und ist aus, solange du nichts änderst. Nach dem Umschalten fragt „Speichern“ noch einmal nach. Ist er an:
- Neue Angebote, Auftragsbestätigungen und Rechnungen entstehen ohne Umsatzsteuer. Darauf steht nur ein Gesamtbetrag und der Satz „Steuerfrei als Kleinunternehmer nach § 19 UStG.“
- Bestehende Dokumente bleiben, wie sie sind. Entwürfe lassen sich im Editor mit „Umsatzsteuer umstellen“ umstellen, siehe [Rechnungen](rechnungen.md#umsatzsteuer-und-kleinunternehmer).
- Storno und Gutschrift behalten die Umsatzsteuer der Rechnung, zu der sie gehören.
- Gibt es im Auftrag schon eine Rechnung mit Umsatzsteuer, bekommt die nächste sie auch. Eine „Neue Rechnung aus Storno“ übernimmt sie zuerst, lässt sich aber umstellen.
- Nimmt ein Kunde ein altes Angebot mit 19 % online an, geht die Auftragsbestätigung mit 19 % raus.
- In der Erfolgsanalyse zählen Eingangsrechnungen, Kassenbons und Barausgaben mit Umsatzsteuer, weil du sie nicht vom Finanzamt zurückbekommst. Das gilt dort für alle Jahre.

Schalt das nur ein, wenn du beim Finanzamt als Kleinunternehmer geführt wirst.

Die „Firmenfarbe“ färbt auf Rechnungen den Fortschrittsbalken im Abrechnungsstand und die kleinen Nettobeträge. In den PDF-Berichten erscheinen Überschriften, Tabellenköpfe und hervorgehobene Werte in dieser Farbe: Report Centre, Belege, Kassenbuch, Bestellungen, Projekt-Auswertung, Projektliste und Stückliste. Ohne eingetragene Farbe bleibt es beim bisherigen Rot.

Die weiteren Reiter:
- **Lohn-Stammdaten:** Krankenkassen, SV-Sätze, Minijob-Grenze (siehe [Lohn beim Mitarbeiter](mitarbeiter-lohn.md#minijob-grenze-pflegen)) und Gewerke.
- **Unfallversicherung** und **Steuerberater:** siehe unten.
- **Steuerprüfung:** „Prüfpaket“ lädt die Daten für das Finanzamt herunter. „Auf Manipulation prüfen“ rechnet nach, ob jemand das Protokoll oder die Buchungen nachträglich verändert hat. Zeitraum und Prüfbericht bleiben stehen, wenn du zwischen beiden Themen wechselst.

Im Prüfpaket liegt auch `nummern_protokoll.csv` mit allen Änderungen an den Nummern für Belege, dazu die Regel, die beim Export gilt.

### Unfallversicherung (BG-Beitrag)

Der Reiter „Unfallversicherung“ hat zwei Themen: „Gewerk und Satz“ und „Beiträge je Jahr“. Unter „Gewerk und Satz“ wählst du das **Gewerk**. Es bestimmt die Berufsgenossenschaft (BG) und einen Standard-Satz, z. B. für Metallbau die BGHM. Gewerk und eigener Satz sichert „Speichern“ unten in der Karte.

**Satz für die Kalkulation:** Der Kasten zeigt groß den Satz, mit dem das Programm den BG-Beitrag hochrechnet, im Stundensatz-Rechner und in der Erfolgsanalyse für alle Jahre ohne eigenen Bescheid. Darunter steht, woher er kommt: „aus deinem Bescheid für 2025“, „Standard für Metallbau, noch kein Bescheid eingetragen“ oder „von dir eingetragen“. Solange noch kein Bescheid eingetragen ist, gibt es daneben das Feld „Eigener Satz, solange kein Bescheid vorliegt“; leer gilt der Standard des Gewerks. Sobald ein Bescheid eingetragen ist, verschwindet das Feld: Für ein Jahr ohne eigenen Bescheid gilt dann der Satz aus dem letzten Bescheid davor; gibt es davor keinen, der aus dem nächsten danach.

**Beiträge je Jahr:** Die Tabelle in diesem Thema zeigt je Jahr (zehn Jahre je Seite, „Weiter“ blättert):
- „Löhne laut Lohnabrechnungen“: die Bruttolöhne aller Lohnabrechnungen des Jahres.
- „Hochgerechnet“: Löhne mal Satz, so wie ohne Bescheid gerechnet würde; der Satz steht klein darunter.
- „Laut Bescheid“: der Beitrag aus dem Bescheid, sonst „noch offen“.
- „Satz laut Bescheid“: Beitrag geteilt durch die Lohnsumme laut Bescheid.
- „Bescheid“: „Eintragen“ für Jahre ohne Bescheid; mit Bescheid „PDF“ (Vorschau), der Stift zum Korrigieren und, falls es welche gibt, „n frühere Fassungen“.

**Bescheid eintragen:** Den Beitragsbescheid schickt die BG einmal im Jahr, meist im Frühjahr für das Vorjahr. „Bescheid eintragen“ (oder „Eintragen“ in der Zeile) öffnet ein Fenster: rechts die PDF ablegen (Pflicht, bis 20 MB), links Jahr (vorbelegt mit dem Vorjahr bzw. dem Jahr der Zeile), „Beitrag laut Bescheid“ und „Lohnsumme laut Bescheid“. Die Lohnsumme ist mit den Löhnen aus den Lohnabrechnungen des gewählten Jahres vorausgefüllt und passt sich beim Wechsel des Jahres an, solange du sie nicht selbst geändert hast; auf dem Bescheid steht oft eine kleinere Summe, weil die BG je Person nur bis zu einer Obergrenze zählt. Mit der Summe vom Bescheid stimmt der Satz am genauesten. Darunter steht live „Daraus ergibt sich ein Satz von …“. Hat das Jahr schon einen Bescheid, weist ein gelber Hinweis darauf hin: Der bisherige bleibt als frühere Fassung erhalten (z. B. bei einem Korrekturbescheid).

**KI nur auf Wunsch:** Ist eine PDF abgelegt und eine KI für „Lohnabrechnungen auslesen“ eingerichtet, gibt es den Knopf „Mit KI auslesen“. Erst dann geht die PDF an den KI-Anbieter aus den Einstellungen; beim bloßen Ablegen passiert nichts. Die KI füllt Jahr, Beitrag und Lohnsumme, „Von der KI gelesen. Bitte prüfen.“ steht darüber. Selbst geänderte Felder ersetzt sie nur nach Rückfrage. Gespeichert wird erst mit „Bescheid speichern“. Ohne KI fehlt der Knopf, die Felder füllt man von Hand.

**Korrigieren und frühere Fassungen:** Der Stift öffnet den Bescheid mit den gespeicherten Werten. Eine neue PDF ist freiwillig („PDF ersetzen“, „Bisherige PDF behalten“). Ein Jahr, für das schon ein anderer Bescheid eingetragen ist, lässt sich hier nicht wählen; dann den Bescheid dieses Jahres korrigieren. Beim Speichern bleibt der bisherige Stand samt PDF als frühere Fassung erhalten, gelöscht wird nichts. „n frühere Fassungen“ in der Zeile zeigt sie mit Beitrag, Lohnsumme, Satz, Datum, wer korrigiert hat, und PDF.

Was das bewirkt: Für ein Jahr mit Bescheid zählt die Erfolgsanalyse genau den Beitrag laut Bescheid, verteilt nach den Löhnen der Monate. Der Stundensatz-Rechner nimmt den Satz aus dem Bescheid, auch für die folgenden Jahre ohne eigenen Bescheid. Beides rechnet sofort mit neuen oder korrigierten Werten.

### Steuerberater

Im Reiter „Steuerberater“ legt unter „Kontakte“ der Knopf „Neuer Steuerberater“ eine Kanzlei an (Name, Telefon, Haupt-E-Mail, weitere Adressen, Ansprechpartner, „Gültig ab“/„Gültig bis“). Pflicht sind Name und Haupt-E-Mail. Die Themen „Lohnabrechnungen im System“ und „BWA / Auswertungen“ zeigen, was schon abgelegt ist, gefiltert nach Jahr bzw. Steuerberater. Lohnabrechnungen lassen sich zusätzlich nach Monat filtern, sie stehen zu 25 je Seite (neuester Monat zuerst), das Auge-Symbol öffnet die PDF als Vorschau im Browser, und der Stift korrigiert Bruttolohn oder PDF direkt in der Liste, siehe [Lohnabrechnung korrigieren](mitarbeiter-lohn.md#lohnabrechnung-korrigieren). Unter „Lohnabrechnungen im System“ legt „Sammel-PDF zuordnen“ eine PDF mit den Abrechnungen aller Mitarbeiter auf einmal ab, mehr dazu unter [Sammel-PDF zuordnen](mitarbeiter-lohn.md#sammel-pdf-zuordnen-alle-mitarbeiter-auf-einmal). Unter „BWA / Auswertungen“ zeigt jede Karte Monat und Jahr, ob die Datei für den Stundensatz zählt (Summen- und Saldenliste) oder nur abgelegt ist (Auswertung), wer sie gelesen hat, die Zahl der Kostenzeilen und ihre Summe. Ein Klick öffnet die Zeilen zum Prüfen und Ändern, „BWA hochladen“ legt eine PDF von Hand ab. Mehr dazu unter [Stundensatz ausrechnen](stundensatz-rechner.md#bwa-vom-steuerberater).

Was im Hintergrund passiert: Kommt eine E-Mail von der Haupt-E-Mail oder einer der eingetragenen weiteren Adressen eines Steuerberaters, liest das Programm die PDF-Anhänge und legt BWA und Lohnabrechnungen dort ab. Ist der Schalter „Auch andere E-Mail-Adressen der Kanzlei erkennen“ an, gilt das auch für andere Absender derselben Kanzlei (gleicher Teil nach dem @); auf der Karte steht dann „Ganze Kanzlei wird erkannt“. Ausgeschaltet zählen nur die Haupt-E-Mail und die weiteren Adressen. Liegt die Kanzlei bei einem allgemeinen Anbieter wie gmx.de, web.de, t-online.de oder gmail.com, erkennt das Programm auch bei eingeschaltetem Schalter nur die Haupt-E-Mail und die eingetragenen weiteren Adressen, nicht alle Absender dieses Anbieters – sonst würde jede fremde Mail von dort als Post vom Steuerberater gelten.

Löschen fragt nach und nennt den Namen. Der Steuerberater verschwindet aus der Liste, bereits abgelegte Lohnabrechnungen und BWA bleiben erhalten. Neue E-Mails dieser Kanzlei werden danach nicht mehr ausgewertet.

## Benutzer verwalten

Oben rechts auf den eigenen Namen klicken → „Benutzer verwalten“ (nur Admins). Links stehen die Benutzer; das Plus legt einen neuen an. Felder:
- „Anzeigename“, „Benutzername“ und „Passwort“ (mindestens 8 Zeichen),
- „Rolle“: „User“ oder „Admin“,
- „Aktiv“,
- „Mitarbeiter zuordnen“: nötig, damit der Benutzer Zeiten, Korrekturen und Tagebuch-Einträge speichern kann und die Rechte seiner Abteilung bekommt,
- „Eigenes Postfach“: steht beim Schreiben neuer E-Mails unter „Senden von“ vorne.

„Speichern“. Löschen über den Papierkorb beim Drüberfahren. Mindestens ein aktiver Admin muss bleiben.
