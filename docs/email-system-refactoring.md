# E-Mail-System – Postfächer, Import, Zuordnung, Versand

> **Stand:** Oktober 2026.
> Diese Datei war bis dahin ein Refactoring-Protokoll vom Dezember 2025 (getrennte Tabellen `ProjektEmail`/`AngebotEmail`/`LieferantEmail`, Warteschlange `EmailProcessingJob`, Admin-API `/api/admin/email-queue`). Davon ist nichts mehr im Code. Der Dateiname bleibt, der Inhalt beschreibt den heutigen Stand.

---

## 1. Überblick: Wo finde ich was?

| Ort im Programm | Wer | Wofür |
|---|---|---|
| **Kommunikation › E-Mail › E-Mail Center** (`/emails/inbox`) | alle | Mails lesen, schreiben, beantworten, zuordnen |
| **Kommunikation › E-Mail › E-Mail Vorlagen** (`/email-textvorlagen`, Seite „E-MAIL-TEXTVORLAGEN“) | alle | Texte für Angebote, Rechnungen, Mahnungen, Webseiten-Anfragen |
| **Kommunikation › E-Mail › E-Mail-Einstellungen** (`/email-einstellungen`) | alle | Reiter „Signaturen“ und „Abwesenheit“ |
| **Vorlagen & Stammdaten › Administration › Einstellungen** → Reiter **„E-Mail“** → „Postfächer“ | Admin | Postfächer anlegen, Zugangsdaten, Hauptpostfach |
| **Einstellungen** → Reiter **„Abteilungen & Rechte“** → „E-Mail-Postfächer – wer sieht welches Postfach?“ | Admin | Sichtbarkeit je Abteilung und Benutzer |
| Benutzermenü → **„Benutzer verwalten“** → Feld „Eigenes Postfach“ | Admin | Einem Benutzer sein Postfach zuordnen |
| Projekt, Anfrage, Kunde, Lieferant (Reiter „E-Mails“), Steuerberater | alle | Alle Mails zu diesem Vorgang, als Verläufe seitenweise (25 je Seite, „Mehr laden“) |

### So geht's (Kurzfassung)

- **Neue E-Mail:** E-Mail Center → **„Neue E-Mail“**. Unter **„Senden von“** das Postfach wählen. Für eine Mail an viele Empfänger den Schalter **„Einzeln verschicken – jeder sieht nur sich selbst“** setzen (höchstens 50 Empfänger, kein CC).
- **Antworten:** **„Antworten“**, **„Allen antworten“** (nur wenn mehrere beteiligt sind) oder im Menü **„Weiterleiten“**. Der Absender ist dabei fest: Geantwortet wird aus dem Postfach, in dem die Mail ankam.
- **Zuordnen:** Im Menü einer Mail **„Zuordnen“** → Fenster „E-Mail zuordnen“ → Projekt oder Anfrage wählen. Mails von Lieferanten und Steuerberatern ordnet das Programm meist selbst zu.
- **Spam:** „Als Spam markieren“ bzw. „Kein Spam“ verschiebt die Mail und merkt sich die Entscheidung (der Filter lernt dabei nicht). Zugeordnete Mails (Projekt, Anfrage, Lieferant, Steuerberater) lassen sich nicht als Spam markieren. **„Absender sperren“** setzt die Adresse auf eine Sperrliste und verschiebt seine Mails nach Spam; künftige Mails von ihr werden weiter gespeichert und landen gleich im Spam. Gelöscht wird nichts, „Kein Spam“ hebt die Sperre wieder auf. Eigene Adressen (Postfächer, Versand-Zugang) und gesendete Mails lassen sich nicht sperren.
- **Signatur:** Der Admin legt unter E-Mail-Einstellungen → „Signaturen“ einmal den Firmenstandard fest. Danach hat jeder Benutzer automatisch seine Signatur unter jeder neuen E-Mail; persönliche Angaben und Foto kann er selbst anpassen.
- **Abwesenheit:** E-Mail-Einstellungen → „Abwesenheit“ → **„Neue Abwesenheit“** → „Von“ und „Bis“ → „Speichern“. Nachricht, Betreff und Signatur sind vorbelegt. Firmenurlaub für alle Postfächer stellt ein Admin unter „Firmenurlaub“ ein.

---

## 2. Datenmodell

Jede Mail wird **einmal** gespeichert (Tabelle `email`, eindeutig über die `messageId`). Zuordnungen und Postfächer hängen als Verweise daran.

| Entity | Wichtige Felder | Zweck |
|---|---|---|
| `Email` | `messageId`, `fromAddress`, `fromAnzeigename`, `senderDomain`, `recipient`, `cc`, `replyToAddress`, `subject`, `body`/`htmlBody`/`rawBody`, `sentAt`, `direction` (`IN`/`OUT`), `isRead`, `isStarred`, `deletedAt` (= im Papierkorb), `parentEmail`/`replies` (Verlauf) | Eine Nachricht |
| | `zuordnungTyp` (`PROJEKT`, `ANFRAGE`, `LIEFERANT`, `STEUERBERATER`, `KEINE`) + FKs `projekt`, `anfrage`, `lieferant`, `steuerberater` | Zuordnung, genau eine; ein Lieferant kann zusätzlich zu Projekt/Anfrage verknüpft sein |
| | `einordnung` (Kategorie Posteingang/Newsletter/Spam, Quelle, Belege, `eingeordnetAm`), `inquiryScore`, `isPotentialInquiry` | Spam-/Newsletter-Einordnung (nur der Einordnungs-Kern schreibt sie) und Anfrage-Erkennung |
| | `zustellStatus` (`OFFEN`/`UNZUSTELLBAR`), `zustellFehler` | Rückläufer eigener Mails |
| | `processingStatus` (`QUEUED`, `PROCESSING`, `DONE`, `ERROR`) | Verarbeitungsstand |
| `EmailPostfachZuordnung` | `email`, `postfach`, `imapOrdner`, `imapUid` | In welchem Postfach (und Ordner) eine Mail liegt – eine Mail kann in mehreren Postfächern liegen |
| `EmailAttachment` | `originalFilename`, `storedFilename`, `contentId`, `inlineAttachment`, `mimeType`, `sizeBytes`, `aiProcessed`, `lieferantDokument` | Anhänge; bei Lieferanten-Mails Verweis auf das erzeugte Lieferanten-Dokument |
| `EmailAbsender` (= **Postfach**) | `emailAdresse`, `anzeigename`, `aktiv`, `hauptpostfach`, `fuerGeschaeftsdokumente`, `laeuftAus`, `sichtbarFuerAlle`, `benutzername`, `passwortVerschluesselt`, `smtpHost`/`smtpPort`, `imapHost`/`imapPort`, `letzterAbrufAm`, `letzterAbrufFehler` | Ein Postfach mit Zugangsdaten; Freigaben über `email_absender_abteilung` und `email_absender_benutzer` |
| `EmailSignature` (+ `EmailSignatureImage`) | `name`, `html`, `besitzer`, `ausFirmenstandard`, `isSystemDefault`, `vorlageDaten` | Fertige Signaturen: je Benutzer eine aus dem Firmenstandard, eine für automatische Mails, dazu ungenutzter Altbestand |
| `SignaturFirmenstandard` | `daten` (JSON), `handyAusMitarbeiter`, `festnetzAusMitarbeiter`, `geaendertVon`, `version` | Gestaltung und Firmenangaben für alle (höchstens eine Zeile) |
| `SignaturPersonAngaben` | `profil`, `name`, `position`, `abteilung`, `telefon`, `mobil`, `email`, `fotoUrl` | Was ein Benutzer selbst festgelegt hat (`null` = automatisch) |
| `EmailTextTemplate` | `dokumentTyp`, `kategorie`, `name`, `subjectTemplate`, `htmlBody`, `aktiv` | E-Mail-Vorlagen |
| `EmailDraft` (+ `EmailDraftAttachment`) | Empfänger, Betreff, Text, Postfach, Bezug (Antwort, Projekt, Anfrage, Dokument), Anhänge als Bytes | Entwürfe |
| `EmailBlacklistEntry` | `emailAddress`, `blockedAt`, `blockedBy` | Gesperrte Absender |
| `OutOfOfficeSchedule` (+ `OooReplyLog`) | `title`, `startAt`, `endAt`, `subjectTemplate`, `bodyTemplate`, `active`, `benutzer` (persönlich) oder `allePostfaecher`/`postfaecher` (Betrieb), `signaturAnhaengen` | Abwesenheiten und wer schon eine Antwort bekam |

Der eigene Postfach-Bezug eines Benutzers steht in `FrontendUserProfile.emailAbsender`, seine Standard-Signatur in `FrontendUserProfile.defaultSignature`. Ein Kunde hat keinen eigenen Mail-Verweis; Kundenmails laufen über Projekt oder Anfrage.

---

## 3. Postfächer

| Art | Regel |
|---|---|
| **Hauptpostfach** (Haken „Hauptpostfach“) | Genau eines. Lässt sich nicht ausschalten, löschen oder auf „Läuft aus“ setzen. Das erste aktive Postfach wird automatisch Hauptpostfach. Alle sehen es; es ist der Rückfall für den Versand. |
| **Postfach für Rechnungen & Mahnungen** (Haken „Für Rechnungen & Mahnungen“) | Höchstens eines. Nur zum Versenden von Geschäftsdokumenten: unter „Senden von“ nicht wählbar, nie für Antworten genutzt, nie jemandes eigenes Postfach (außer es ist zugleich Hauptpostfach). Alle sehen es. |
| **Eigenes Postfach** | Einem Benutzer unter „Benutzer verwalten“ → „Eigenes Postfach“ zugeordnet. Ohne Zuordnung („Kein eigenes Postfach (Hauptpostfach)“) schreibt der Benutzer aus dem Hauptpostfach. |
| **Allgemeines Postfach** | Keinem Benutzer zugeordnet (z. B. eine Info-Adresse). |
| **„Läuft aus“** | Mails kommen weiter an und bleiben sichtbar; Antworten gehen über das Hauptpostfach raus; für neue Mails nicht mehr wählbar. |

**Sichtbarkeit** (`PostfachSichtbarkeitService`): Ein Benutzer sieht ein aktives Postfach, wenn es Haupt- oder Rechnungs-Postfach ist, für „Alle im Betrieb“ freigegeben ist, sein eigenes ist oder ihm bzw. seiner Abteilung freigegeben wurde („Nur bestimmte“). Administratoren sehen alle. Mails ohne Postfach-Verweis gelten als Mails des Hauptpostfachs. Mails, die einem Projekt, einer Anfrage oder einem Lieferanten zugeordnet sind, bleiben dort für alle lesbar.

**Einrichten:** Einstellungen → Reiter „E-Mail“ → „Postfächer“ → **„Neues Postfach“**: Adresse, angezeigter Name, Haken „Hauptpostfach“ / „Für Rechnungen & Mahnungen“ / „Eingeschaltet“ / „Läuft aus“, aufklappbar „Server-Einstellungen“ (IMAP und SMTP, Benutzername, Passwort), **„Verbindung testen“** (optional mit Test-Mail), Speichern. Anmeldename und Adresse müssen zur selben Domain gehören. Ein Postfach, in dem schon Mails liegen, lässt sich nicht löschen – stattdessen ausschalten.

Passwörter werden verschlüsselt gespeichert (AES-GCM, Schlüssel `mail.credentials.encryption-key`, Umgebungsvariable `MAIL_CREDENTIALS_ENCRYPTIONKEY`). Alte Einzel-Einstellungen für SMTP/IMAP übernimmt `PostfachUmzugService` beim Start automatisch in Postfächer.

---

## 4. Abruf (Import)

`EmailImportService.importNewEmails()` läuft **alle 60 Sekunden** (`@Scheduled(fixedDelay = 60_000)`), aber nur wenn `email.features.enabled=true`. In `application.properties` und `application-docker.properties` steht der Schalter auf `false`; im Betrieb wird er über die Umgebungsvariable `EMAIL_FEATURES_ENABLED='true'` eingeschaltet (siehe `deployment/docker-server/README.md`). Derselbe Schalter steuert die stündliche Abschaltung abgelaufener Abwesenheiten und die nächtliche Aufräumung.

**„E-Mails abrufen“** (`POST /api/emails/abrufen`, `PostfachAbruf`): startet denselben Lauf sofort, für jeden Angemeldeten am PC. Mehrere Klicks teilen sich einen Lauf, und nie laufen zwei Abrufe gleichzeitig: Der automatische setzt aus, solange einer läuft. Mit `email.features.enabled=false` wird kein Mail-Server gefragt. Dasselbe gilt für den Admin-Aufruf `POST /api/emails/import`; er wartet nicht, wenn schon ein Abruf läuft.

**Fehler:** Lässt sich ein vorhandener Ordner nicht lesen oder bricht die Verbindung mitten darin ab, gilt der Abruf des Postfachs als fehlgeschlagen (Fehlertext am Postfach). Die übrigen Ordner und Postfächer laufen weiter. Fehlende Ordner und einzelne kaputte Mails zählen nicht als Postfach-Fehler.

Ablauf je Lauf:

1. **Je Postfach** mit vollständigen Zugangsdaten (Hauptpostfach zuerst), jedes für sich; Fehler landen beim Postfach („letzter Abruf“, z. B. „Anmeldung fehlgeschlagen – bitte Passwort und Anmeldename prüfen.“).
2. IMAP über SSL, Ordner nur lesend: Posteingang und die üblichen Gesendet-Ordner (`INBOX.Sent`, `Sent`, `Gesendet` …).
3. **Doppelte Mails** erkennt das Programm an der Message-ID; liegt eine bekannte Mail in einem weiteren Postfach, wird nur der Postfach-Verweis ergänzt.
4. **Gesperrte Absender** werden verworfen und gar nicht gespeichert.
5. **Verlauf:** zuerst über `In-Reply-To`/`References`, sonst über Betreff und Beteiligte. Eine Antwort erbt die Zuordnung der Ursprungsmail.
6. **Newsletter** erkennt das Programm am `List-Unsubscribe`-Kopf (nicht bei Lieferanten).
7. **Nachbearbeitung** nicht zugeordneter Mails, siehe Abschnitt 5.
8. **Automatische Antwort** bei Abwesenheit auslösen (Abschnitt 8).
9. **Rückläufer** („unzustellbar“, „nicht zustellbar“ …): Nur dauerhafte Fehler zählen; die eigene Mail wird als `UNZUSTELLBAR` markiert und zeigt im Verlauf „Nicht angekommen“.

**Nichts wird gelöscht:** Den nächtlichen Löschlauf gibt es nicht mehr (Issue #385). Papierkorb, Spam und Newsletter bleiben, auch auf dem Mailserver; der Papierkorb ist die Endstation. Damit die Ordner trotzdem übersichtlich bleiben, zeigen Spam und Newsletter nur Mails, die in den letzten 30 Tagen dort einsortiert wurden, der Papierkorb nur Mails, die in den letzten 30 Tagen gelöscht wurden (Issue #386, `FristOrdner`). Ältere Mails sind nur ausgeblendet: Die Suche findet sie weiter, Zähler und „Alle als gelesen markieren“ beachten dieselbe Frist. Spam und Newsletter melden sich nie in der Glocke. Wird ein Absender als Kunde, Lieferant, Steuerberater oder Ansprechpartner eingetragen, kommen seine Mails, die die Erkennung automatisch als Spam einsortiert hat, geschützt zurück in den Posteingang; was jemand von Hand als Spam markiert hat, bleibt Spam. Ablage und Papierkorb ändert nur der Einordnungs-Kern (`service/einordnung/EinordnungService`), siehe „Spam-Einordnung“ in `BACKEND_ARCH.md`.

**Spam auf dem Server** (`ServerSpamAbgleichService`): alle zwei Minuten je Postfach mit eingeschaltetem `spam_auf_server_verschieben`. Eingangs-Spam (Kategorie `SPAM`, nicht im Papierkorb, nicht geschützt, ohne Projekt/Anfrage/Lieferant/Steuerberater – unmittelbar vor dem Verschieben ein zweites Mal geprüft), dessen `email_postfach_zuordnung` noch auf `INBOX` steht, wandert per IMAP-MOVE (sonst Kopie + gezieltes `UID EXPUNGE`) in den Spam-Ordner: von Hand gewählt (`spam_ordner`) oder erkannt (Attribut `\Junk`, sonst übliche Namen wie „Spam“, „Junk“, „Junk-E-Mail“). Ordner und UID an der Zuordnung wandern mit (`server_spam_status = VERSCHOBEN`). Ist die Mail nicht mehr Spam (z. B. „Kein Spam“), holt der Abgleich sie zurück in den Posteingang – auch bei ausgeschaltetem Schalter (der sperrt nur neues Verschieben). Verschoben wird nur bei exakt gleicher Message-ID (bei Suche ohne UID zusätzlich gleicher Absender und Betreff, zum Löschen markierte Exemplare zählen nicht); nicht gefundene Mails bekommen `NICHT_GEFUNDEN`, dreimal vom Server abgelehnte `FEHLGESCHLAGEN` – beide werden nicht erneut versucht. Mails ohne eigene Message-ID (Ersatz-ID beim Import) werden nie verschoben. Als Spam-Ordner ausgeschlossen sind `INBOX` und Papierkorb/Gesendet/Entwürfe (Attribut oder üblicher Name, `SpamOrdnerRegeln`). Unterordner bleiben unberührt. Ergebnis und Fehlertext stehen am Postfach (`spam_ordner_erkannt`, `spam_abgleich_fehler`). Um 03:10 Uhr bekommen Posteingangs-Mails, die älter als zwei Monate sind, das stille Urteil „kein Spam“ (`spam_urteil`, `EinordnungNachlaeufe`). Einen Lernfilter gibt es nicht mehr (seit Issue #387 entfernt).

---

## 5. Automatische Zuordnung

Für eine noch nicht zugeordnete eingehende Mail prüft das Programm der Reihe nach:

1. **Steuerberater** – Absenderadresse oder Domain passt zu einem Steuerberater (`SteuerberaterEmailProcessingService`). PDFs mit BWA-ähnlichem Namen (auch „Vorjahresvergleich“) gehen zur BWA und werden dort auf dem eigenen Server gelesen (KI nur mit Zustimmung), andere PDFs werden (mit KI) eingeordnet, Lohnabrechnungs-Sammel-PDFs je Mitarbeiter aufgeteilt.
2. **Lieferant** – die Absender-Domain gehört zu einem Lieferanten (`EmailAutoAssignmentService`).
3. **Projekt oder Anfrage** – die Absenderadresse steht als Kundenadresse an einem Projekt oder einer Anfrage aus dem Zeitraum ±1 Monat. Ein Treffer wird direkt zugeordnet; bei mehreren entscheiden Stichworte aus Bauvorhaben/Kurzbeschreibung und, falls eingerichtet, die KI. Ohne Treffer im Zeitraum wird mit denselben Regeln über alle gesucht.
4. **Spamfilter** (`SpamPruefer` mit den Regeln aus `SpamFilterService`, seit Issue #387 ohne Lernfilter): gesperrter Absender, ab 85 Punkten, gefährlicher Anhang oder eine Spam-Markierung des Mail-Anbieters (`X-Spam-Flag` u. a.) → Ordner „Spam“. Passt der Absendername nicht zur Adresse (z. B. „Sparkasse“ von einer fremden Domain) oder liegen die Punkte zwischen 40 und 84, bleibt die Mail mit dem Hinweis „Vielleicht Spam“ im Posteingang. Ist die KI-Funktion „Unklare E-Mails auf Spam prüfen“ eingeschaltet, prüft sie unklare neue Mails im Hintergrund (höchstens so oft am Tag wie die Tagesgrenze, Standard 200) und sortiert nur bei sicherem Urteil um. Lieferanten- und Kunden-Mails werden nie als Spam oder Newsletter markiert.
5. Bei **Lieferanten-Mails** werden PDF- und XML-Anhänge zu Lieferanten-Dokumenten ausgelesen – siehe [LIEFERANTEN_DOKUMENTEN.md](LIEFERANTEN_DOKUMENTEN.md).

Ausgehende Mails bekommen den Lieferanten über die Empfängeradresse (`EmailLieferantVerknuepfungService`). Bleibt eine Mail ohne Treffer, steht sie im Ordner „Nicht zugeordnet“ und lässt sich von Hand zuordnen.

**KI ist optional:** Ohne Gemini-Schlüssel überspringt die KI-Klassifikation (`EmailKiClassificationService`) sich selbst; die Regeln oben arbeiten weiter.

---

## 6. Versand

**Welches Postfach sendet?** (`PostfachVersandService`)

| Fall | Absender |
|---|---|
| Neue Mail | gewähltes Postfach („Senden von“), sonst das eigene, sonst das Hauptpostfach |
| Antwort / Weiterleitung auf eine eingegangene Mail | das Postfach, an dessen Adresse die Mail ging (An, dann CC), sonst Hauptpostfach |
| Antwort auf eine eigene gesendete Mail | das Postfach, aus dem sie ging |
| Mail lag nur in einem auslaufenden Postfach | Hauptpostfach |
| Geschäftsdokument (Angebot, Rechnung, Mahnung … im Anhang) | Postfach „Für Rechnungen & Mahnungen“, sonst Hauptpostfach |
| Bestätigungscode der digitalen Freigabe | Hauptpostfach (ohne Kopie im E-Mail-Center) |

Versendet wird per SMTP über SSL. Ein Postfach ohne eigene Zugangsdaten sendet über das Konto des Hauptpostfachs mit seiner eigenen Adresse. Die gesendete Mail wird im Programm gespeichert (`AusgangsmailService`, mit Zuordnung, Postfach und Anhängen) und per IMAP in den „Gesendet“-Ordner des Anbieters kopiert (`SentMailArchiver`, Systemeinstellung `mail.sent-kopie.aktiv`, Standard an).

**Aufbau jeder verschickten Mail** (`org.example.email.MailAufbau`, für alle Versandwege gleich): `multipart/mixed` > `multipart/alternative` > [`text/plain`, `multipart/related` > (`text/html`, Inline-Bilder)], Anhänge an `mixed`. Die Textfassung baut `MailTextfassung` aus dem HTML: Absätze, Listen und Tabellenzeilen in eigenen Zeilen, Links als „Linktext: Ziel“ (Webadresse, E-Mail-Adresse oder Telefonnummer, `MailLinkziel`), ohne Stile, Verstecktes (`display:none`) und Bildquellen; von Bildern bleibt nur die Bildbeschreibung. Besteht die Mail nur aus Bildern, steht dort ein kurzer Hinweis. Neue Versandwege nutzen diesen Baustein.

**Absendername:** Der beim Versand verwendete Name wird mitgespeichert (`Email.fromAnzeigename`, bereinigt über `AbsenderAnzeigename`) und im Verlauf bei gesendeten Mails geliefert – E-Mail-Center, automatische Mails zu Anfragen, Mahnungen, Auftragsbestätigung. Mails aus dem Lieferanten-Reiter gehen ohne Namen raus, dort bleibt das Feld leer. Bei eingehenden Mails liefert der Verlauf den Namen nicht: Er ist fremde Eingabe und könnte täuschen. Ältere Mails wurden nicht nachgetragen.

Grenzen: Anhänge höchstens 15 MB je Datei und 25 MB zusammen. Entwürfe speichert das Programm automatisch und löscht sie beim Senden.

Weitere Versandwege mit derselben Logik: Bestellung an Lieferanten ([BESTELLWESEN.md](BESTELLWESEN.md)), automatische Mahnungen, automatische Auftragsbestätigung nach digitaler Annahme, Bestätigungsmail für Webseiten-Anfragen ([ANFRAGE_FUNNEL_SETUP.md](ANFRAGE_FUNNEL_SETUP.md)).

---

## 7. Signaturen

Ort: **Kommunikation › E-Mail › E-Mail-Einstellungen** → Reiter **„Signaturen“** (Überschrift „E-Mail-Signaturen“).

- **Firmenstandard** (nur Admin): Aufbau, Farben, Logo und Firmenangaben für alle. Beim Speichern bekommen alle aktiven Benutzer sofort die neue Signatur, auch wer sich vorher selbst eine gestaltet hat. Position, Foto und eigene Kontaktdaten daraus übernimmt das Programm beim ersten Mal; die alten Signaturen bleiben in der Datenbank, werden aber nicht mehr benutzt.
- **Automatisch:** Name und Abteilung kommen vom zugewiesenen Mitarbeiter, die E-Mail vom eigenen Postfach, sonst die Firmenadresse. Telefonnummern aus dem Mitarbeiter nur, wenn der Admin das einschaltet. Ändert sich daran etwas, erneuert das Programm die Signatur von selbst; schon verschickte Mails bleiben gleich.
- **Persönliche Angaben:** Jeder Benutzer ändert nur seine eigenen, der Admin die aller Benutzer. Gestaltung und Firmenangaben kommen immer aus dem Firmenstandard.
- **Eigenes HTML** (nur Admin): statt der fünf Aufbauten, mit Platzhaltern wie `{{NAME}}`. **Mit KI gestalten** ist anfangs aus und wird unter Einstellungen → KI-Funktionen eingeschaltet; an die KI gehen dabei der Wunsch und das HTML. Firmenangaben, Nummern und Adressen darin ersetzt das Programm vorher, soweit es sie erkennt; ein fest eingetippter Name und anderer freier Text gehen mit. Logo, Foto und Banner gehen nie mit, Musterbilder nur, wenn der Admin sie mitgibt.
- **Signatur für automatische E-Mails** (nur Admin): steht unter Mails wie Mahnungen oder Anfrage-Bestätigungen und ist unabhängig vom Firmenstandard.

---

## 8. Abwesenheit und Firmenurlaub

Ort: **E-Mail-Einstellungen** → Reiter **„Abwesenheit“** (`?reiter=abwesenheit`, mit `&von=&bis=` vorbefüllt). Bedienung: [benutzer/email-center.md](benutzer/email-center.md).

- **Persönlich:** Jeder Benutzer stellt seine eigene Abwesenheit ein, ein Admin auch die der anderen. Sie gilt immer für das Postfach, das dem Benutzer gerade zugeordnet ist, und nur, solange er aktiv ist.
- **Betrieb:** Firmenurlaub für alle Postfächer (nur Admins, auch später angelegte Postfächer zählen dazu) oder für gewählte allgemeine Postfächer. Wer kein Admin ist, wählt nur allgemeine Postfächer, die er sieht.
- **Welche gilt, wenn mehrere passen:** persönliche > Betrieb für genau dieses Postfach > alle Postfächer > Altbestand ohne Postfach (Standard-Konto). Innerhalb einer Stufe die zuletzt beginnende. Es antwortet nur diese eine.
- **Antwort:** aus dem Postfach, in dem die Mail ankam – **einmal je Absender und Abwesenheit**. Bekommt eine Abwesenheit einen ganz neuen Zeitraum, zählt das neu; beim Verlängern oder Verkürzen nicht.
- **Keine Antwort** auf automatische Mails, System- und eigene Adressen, Spam und Newsletter, und nie aus auslaufenden Postfächern oder dem reinen Rechnungs-Postfach.
- **Signatur:** kommt beim Senden frisch dazu, wenn „Signatur anhängen“ an ist: persönlich die eigene, beim Betrieb die für automatische E-Mails.
- **Platzhalter:** `{{subject}}`, `{{start}}`, `{{ende}}`; Betreff-Vorschlag „Automatische Antwort: {{subject}}“. Der interne Titel geht nie raus; `{{title}}` verschwindet beim Speichern; in alten Notizen, die noch niemand gespeichert hat, wird daraus immer „Abwesenheit“.
- Abgelaufene schaltet das Programm stündlich aus. Zu genehmigtem Urlaub schlägt die Glocke die Abwesenheit vor (`AbwesenheitVorschlag`), eingestellt wird sie immer von Hand.

---

## 9. E-Mail-Vorlagen

Ort: **Kommunikation › E-Mail › E-Mail Vorlagen**. Je Dokumenttyp eine Vorlage, gruppiert nach den Kategorien „Dokumente“, „Mahnwesen“, „Webseite & Anfragen“ und „System“.

- **Platzhalter:** u. a. `{{ANREDE}}`, `{{KUNDENNAME}}`, `{{ANSPRECHPARTNER}}`, `{{BAUVORHABEN}}`, `{{PROJEKTNUMMER}}`, `{{DOKUMENTNUMMER}}`, `{{RECHNUNGSDATUM}}`, `{{FAELLIGKEITSDATUM}}`, `{{BETRAG}}`, `{{BENUTZER}}`, `{{BANK}}`, `{{IBAN}}`, `{{BIC}}`, `{{REVIEW_LINK}}`, für Webseiten-Anfragen `{{NACHRICHT}}`, `{{ANFRAGE_DATUM}}`, `{{ANFRAGENUMMER}}`. Eingaben werden beim Einsetzen maskiert.
- **Briefanrede:** Steht `{{ANREDE}}` direkt (nur Leerzeichen oder `&nbsp;` dazwischen) vor `{{KUNDENNAME}}` oder `{{ANSPRECHPARTNER}}`, setzt das Programm beides als Briefanrede ein: bei Herr, Frau oder Familie mit Namen „Sehr geehrter Herr Max Mustermann“, bei Firmen, „Damen und Herren“, ohne Anrede oder ohne Namen „Sehr geehrte Damen und Herren“. `{{ANREDE}}` allein ergibt nur den Anfang („Sehr geehrter Herr“). Gilt für Dokument-Mails, Auto-Auftragsbestätigung und Auto-Mahnung (Mail und PDF-Textbausteine); die Webseiten-Anfragebestätigung setzt ihr eigenes „Hallo …“. Umsetzung: `util/Briefanrede`.
- **Knöpfe mit Link** („Button einfügen“): Ziel „Google-Bewertung“ (`{{REVIEW_URL}}`) oder eine eigene Adresse (nur `http(s)`, `mailto`, `tel`).
- Bei Angeboten und Nachtragsangeboten setzt das Programm beim Versand den Link zur digitalen Annahme ein, wenn die Freigabe-Adresse eingerichtet ist (siehe [freigabe/FREIGABE_FEATURE_PROMPT.md](freigabe/FREIGABE_FEATURE_PROMPT.md)).

---

## 10. E-Mail Center (Oberfläche)

- **Ordner** (linke Leiste „E-Mail Center“): „Posteingang“, „Gesendet“, „Entwürfe“, „Markiert“, „Newsletter“, „Spam“, „Papierkorb“ und aufklappbar „Zugeordnet“ mit „Nicht zugeordnet“, „Projekte“, „Anfragen“, „Lieferanten“, „Steuerberater“.
- **Aktionen an einer Mail:** „Antworten“, „Allen antworten“, Stern (markieren), Menü mit „Weiterleiten“, „Zuordnen“, „Alle Anhänge herunterladen“, „Verschieben nach“, „Wiederherstellen“, „Kein Spam“ / „Als Spam markieren“, „Kein Newsletter“ / „Newsletter bestätigen“, „Absender sperren“, „In Papierkorb“ / „Endgültig löschen“.
- **Ziehen und Ablegen** auf „Posteingang“, „Newsletter“, „Spam“ und „Papierkorb“.
- Jede Mail zeigt, in welchem Postfach sie liegt. Verläufe werden zusammengefasst angezeigt, Zitate eingeklappt.
- Eingebettete Bilder (Inline-Anhänge, `<img src="cid:…">`) erscheinen nicht im Mailtext, sondern wie jeder andere Anhang unter der Mail. Einzelmail und Verlauf entfernen sie beim Ausliefern aus `htmlBody` (`util/EingebetteteBilderEntfernen`); gespeichert bleibt die Mail unverändert. Anlass: Handy-Mails schicken Fotos als `inline`, ohne sie im Text zu verwenden – die Ansicht zeigte sonst nichts.
- In Projekt, Anfrage, Kunde und Lieferant zeigt der E-Mail-Reiter alle zugeordneten Mails – unabhängig von der Postfach-Sichtbarkeit (zugeordnete Mails darf jeder öffnen). Eine Zeile ist ein Verlauf; geladen wird seitenweise über `GET /api/emails/reiter/{bezug}/{id}`, Suche und Filter Eingang/Ausgang laufen beim Server. Die neueste Mail bestimmt die Reihenfolge – eine neue Antwort holt einen alten Verlauf nach oben. Mitgezählt werden im Verlauf nur Mails, die der Benutzer öffnen darf. Die Detailseiten liefern nur die Zahl `emailAnzahl` für die Beschriftung „E-Mails (140)“.

---

## 11. REST-API (Auswahl)

| Basis | Wichtige Endpunkte |
|---|---|
| `/api/emails` | Ordner: `GET /inbox`, `/sent`, `/projects`, `/offers` (Anfragen), `/suppliers`, `/tax-advisors`, `/unassigned`, `/starred`, `/stats`; Spam, Newsletter und Papierkorb mit 30-Tage-Frist `GET /newsletter`, `/spam`, `/trash` (`EmailFristOrdnerController`); Suche `GET /suche` (`q`, `ordner`, `page`, `size`; `EmailSucheController`); je Vorgang `GET /reiter/{bezug}/{id}` (`projekt`, `anfrage`, `kunde`, `lieferant`; `page`, `size`, `q`, `richtung`; `EmailReiterController`); Einzelmail `GET /{id}`, `/{id}/thread`, `/{id}/attachments/{aid}`; `GET /absender-postfaecher`; Senden `POST /send`, `/{id}/reply` (multipart); Zuordnen `POST /{id}/assign/projekt/{x}`, `/assign/anfrage/{x}`, `/assign/lieferant/{x}`, `/{id}/unassign`; Einordnung `POST /{id}/mark-spam`, `/mark-not-spam`, `/mark-not-newsletter`, `/confirm-newsletter`, `/{id}/block-sender`, `/bulk/move-to-folder` (`EmailEinordnungController`); `POST /{id}/mark-read`, `/{id}/toggle-star`, `/mark-all-read`; Papierkorb mit Rückgängig `POST /papierkorb`, `/papierkorb/zurueckholen` (`EmailPapierkorbController`); Wartung `POST /import`, `/scan-*`, `/admin/rebuild-threads` (nur Admin) |
| `/api/emails/drafts` | Entwürfe anlegen, ändern, löschen, `/count`, Anhänge (geprüft nach Endung und Inhalt, nie nach dem Browser-Dateityp; Details in [API_REFERENZ.md](API_REFERENZ.md#emaildraftcontroller)) |
| `/api/email` | `GET /from-addresses`, `/dokument-absender`; `POST /beautify` (Text verbessern), `/ki-antworten` (Antworten vorschlagen; beide `EmailKiController`) |
| `/api/email/template` | Vorlage für einen Dokumenttyp rendern (`anrede` = Anrede-Art als Rohwert, z. B. `HERR`) |
| `/api/email/signatures` | `/firmenstandard`, `/benutzer/**`, `/automatische-mails`, `/eigenes-html/**`, `/ki/**` (Admin), `/meine`, `/vorschau`, `/layouts`, `/default`, Bilder alter Signaturen |
| `/api/email-textvorlagen` | Vorlagen-CRUD, `/dokumenttypen`, `/placeholders` |
| `/api/email/abwesenheit` | `/meine` (jeder für sich), `/benutzer/**` (Admin), `/betrieb` (Firmenurlaub und allgemeine Postfächer) |
| `/api/email-ki` | `GET /status`, `POST /classify/{id}`, `/classify-and-assign/{id}` |
| `/api/postfaecher` (nur Admin) | Postfächer anlegen, ändern, löschen, `/{id}/sichtbarkeit`, `/test` |

---

## 12. Konfiguration

| Schlüssel | Bedeutung |
|---|---|
| `email.features.enabled` / `EMAIL_FEATURES_ENABLED` | Abruf, Aufräumen und Abwesenheits-Job an/aus (in den Properties `false`, im Betrieb `true`) |
| `mail.credentials.encryption-key` / `MAIL_CREDENTIALS_ENCRYPTIONKEY` | Schlüssel für die Postfach-Passwörter (16, 24 oder 32 Byte) |
| `email.threading.subject-fallback-lookback` | Wie viele Mails die Verlaufs-Erkennung über den Betreff zurückschaut (Standard 500) |
| `file.mail-attachment-dir`, `file.supplier-mail-attachment-dir` | Ablage der Anhänge |
| `ai.email.enabled` (Standard `true`; nur interner Notschalter der Prod-Kopie, bei `false` melden `/beautify` und `/ki-antworten` 503), `ai.gemini.model.email-classification` (Stufe „Schnell“) | KI für E-Mails; „Text verbessern“ und „Antwort schreiben“ sind ab Werk aus. Einschalten, Anbieter und Modell unter Einstellungen → KI-Funktionen |
| Systemeinstellung `mail.sent-kopie.aktiv` | Kopie gesendeter Mails in den „Gesendet“-Ordner des Anbieters |

Server, Benutzernamen und Passwörter der Postfächer werden in der Oberfläche gepflegt, nicht in den Properties. Secrets gehören nur in `application-local.properties` bzw. die Umgebung.

---

## 13. Wichtige Klassen

| Klasse | Aufgabe |
|---|---|
| `EmailImportService` | Abruf je Postfach, Nachbearbeitung, Abwesenheits-Job |
| `EmailThreadZuordnung`, `EmailNachrichtLeser`, `EmailAnhangSpeicher`, `ImapAbrufFehler` | Verlauf (Original-Mail über Kopfzeilen/Betreff), Text und Kopfzeilen lesen, Anhänge ablegen, Abruf-Fehler einordnen |
| `EmailAusNachricht`, `EmailPostfachErgaenzung` | Neue Mail aus der Nachricht bauen (Absender, Empfänger, Antwort-an, Prüfergebnisse, Datum) und melden, ob sie eine Abmelde-Kopfzeile hat; Sperrliste und Newsletter entscheidet danach der Einordnungs-Kern; bekannte Mail in einem weiteren Postfach ergänzen samt automatischer Antwort bei Abwesenheit – beide ohne eigene Transaktion, innerhalb von `importMessage` |
| `EmailNachlaeufe` | Nachläufe über alte Mails: Thread-Backfill und -Bereinigung, Steuerberater-Scan (ohne KI), Anhang-Namen |
| `EmailWiedererkennung` | Bekannte Message-ID nur mit gleichem Absender und Betreff zuordnen |
| `EmailAutoAssignmentService`, `SteuerberaterEmailProcessingService` | Automatische Zuordnung |
| `SpamFilterService`, `EmailKiClassificationService` | Spam- und KI-Klassifikation |
| `EmailAttachmentProcessingService` | Lieferanten-Anhänge → Lieferanten-Dokumente |
| `EmailAiService`, `emailki/EmailAntwortService` | „Text verbessern“ und „Antwort schreiben“; `emailki/EmailKiPruefung` prüft, dass nichts fehlt, `emailki/pseudonym/` tauscht erkannte Namen und Daten vor der KI gegen Beispielwerte |
| `BounceErkennungService` | Rückläufer erkennen |
| `einordnung/EinordnungService` | Einordnungs-Kern: Ablage, Papierkorb, Spam-Urteil, Absender sperren (nie eigene Adressen, siehe `mail/EigeneAdressen`); `EinordnungNachlaeufe` ordnet offene Mails nach und urteilt still nach zwei Monaten |
| `mail/liste/FristOrdner`, `FristOrdnerAbfragen`, `EmailFristOrdnerController` | Spam, Newsletter, Papierkorb: nur die letzten 30 Tage zeigen, zählen und als gelesen markieren – in der Datenbank; ältere bleiben gespeichert und auffindbar |
| `einordnung/KontaktSchutz` | Neuer Kontakt (Kunde, Lieferant, Steuerberater, Ansprechpartner) holt automatischen Spam seiner Adressen in den Posteingang |
| `PostfachService`, `PostfachSichtbarkeitService`, `PostfachVersandService`, `PostfachUmzugService` | Postfächer, Sichtbarkeit, Absenderwahl, Übernahme alter Einstellungen |
| `AusgangsmailService`, `SentMailArchiver` | Gesendete Mails speichern und in „Gesendet“ ablegen |
| `service/signatur/` (`FirmenstandardService`, `SignaturAbgleich`, `PersonSignaturService`, `AutomatischeMailSignaturService`, `SignaturKiService`) | Signaturen festlegen und je Benutzer erzeugen |
| `EmailSignaturVerwaltungService`, `EmailSignatureService` | Wer sieht welche Signatur; Signatur an Mails anhängen |
| `service/abwesenheit/`, `OutOfOfficeResponder` | Abwesenheiten pflegen (`PersoenlicheAbwesenheitService`, `BetriebsAbwesenheitService`), die passende je Mail finden (`AbwesenheitAuswahl`), antworten |
| `EmailTextTemplateService` | E-Mail-Vorlagen |
| `EmailReiterService`, `EmailReiterEintraege`, `EmailReiterRepository` | E-Mail-Reiter der Detailseiten: Verläufe, Suche, Seiten, Zähler |
| `UnifiedEmailController`, `EmailController` (Absender-Adressen), `EmailKiController` (KI-Hilfen), `EmailDraftController`, `PostfachController` | REST-API |
