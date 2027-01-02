# Rechnungswesen – Kompletter Rechnungsprozess

## Übersicht

Dieses Dokument beschreibt den vollständigen Rechnungsprozess im Kalkulationsprogramm – von der Erstellung über die Nummerierung und PDF-Generierung bis zum Versand, zur Buchung und zu den Offenen Posten.

**Kurz für die Praxis:**
- Rechnungen schreibst du im **Projekt** → Reiter **„Geschäftsdokumente“** → Angebot bzw. Auftragsbestätigung anklicken → **„Rechnung erstellen“** (oder „Neues Dokument“ → „Rechnung“, wenn es noch kein anderes Dokument gibt).
- Eine Rechnung wird beim **Drucken („Drucken & Buchen“)**, beim **PDF-Export** oder beim **E-Mail-Versand** automatisch **gebucht und gesperrt**. Danach kann sie nur noch storniert werden.
- Alle versendeten Rechnungen findest du unter Finanzen & Controlling → Buchhaltung → **„Rechnungen“**, unbezahlte unter **„Offene Posten“**.

---

## 1. Dokumenttypen (`AusgangsGeschaeftsDokumentTyp`)

Alle ausgehenden Geschäftsdokumente werden in der Entity `AusgangsGeschaeftsDokument` verwaltet. Der Typ wird über das Enum `AusgangsGeschaeftsDokumentTyp` gesteuert:

| Typ | In der Oberfläche | Kürzel | Wird gebucht? | Gesperrt durch |
|---|---|---|---|---|
| `ANGEBOT` | Angebot | `AG` | Nein, nie | Digitale Annahme durch den Kunden |
| `NACHTRAGSANGEBOT` | Nachtragsangebot | `NA` | Nein, nie | Digitale Annahme durch den Kunden |
| `AUFTRAGSBESTAETIGUNG` | Auftragsbestätigung | `AB` | Nein, nie | Digitale Annahme (automatisch erzeugte AB) |
| `RECHNUNG` | Rechnung („Einfache Rechnung“) | `RE` | Ja | Buchung (GoBD) |
| `TEILRECHNUNG` | Teilrechnung | `TR` | Ja | Buchung (GoBD) |
| `ABSCHLAGSRECHNUNG` | Abschlagsrechnung (#1, #2, …) | `AR` | Ja | Buchung (GoBD) |
| `SCHLUSSRECHNUNG` | Schlussrechnung | `SR` | Ja | Buchung (GoBD) |
| `GUTSCHRIFT` | Gutschrift | `GU` | Ja | Buchung (GoBD) |
| `STORNO` | Stornorechnung | `ST` | Sofort bei Erstellung | Immer gesperrt |
| `ZAHLUNGSERINNERUNG`, `ERSTE_MAHNUNG`, `ZWEITE_MAHNUNG` | Zahlungserinnerung, 1. Mahnung, 2. Mahnung | – | – | **Nur virtuell**: Mahnungen werden als `ProjektGeschaeftsdokument` gespeichert und nur zur Anzeige unter der Rechnung eingeblendet |

Stornierte Dokumente sind immer gesperrt.

**Gutschriften** entstehen nur als Folgedokument einer gebuchten, nicht stornierten Rechnung (`RECHNUNG`, `TEILRECHNUNG`, `ABSCHLAGSRECHNUNG`, `SCHLUSSRECHNUNG`). Der Dialog „Neues Dokument“ bietet sie bewusst nicht an; der Weg führt über das Aktionsmenü der Rechnung → „Gutschrift erstellen“ (Projekt-Dokumentliste und Dokumentbaum). Der Dialog lädt `GET /api/ausgangs-dokumente/{rechnungId}/gutschrift-rahmen` (Rechnungsbetrag, bereits gutgeschrieben, höchstens noch möglich) und legt per `POST /api/ausgangs-dokumente` mit `typ: GUTSCHRIFT` und `vorgaengerId` an:

- **Ganze Rechnung:** ohne `positionenJson` – der Server übernimmt Positionen und Text der Rechnung, im Editor anpassbar.
- **Teilbetrag:** das Frontend schickt `positionenJson` mit genau einer Leistungsposition „Gutschrift zu Rechnung RE-…: Grund“ (Menge 1, Einheit `psch`, Einzelpreis = Netto-Betrag, positiv).

Positionen werden positiv erfasst; der Server speichert `betragNetto`/`betragBrutto` der Gutschrift negativ (wie beim Storno), Listen zeigen sie deshalb mit Minus. Mehr als der noch offene Rechnungsbetrag lässt sich nicht gutschreiben (Prüfung beim Anlegen, Speichern und Buchen). Die gebuchte Gutschrift ist wie eine Rechnung gesperrt und lässt sich stornieren. Sie mindert den Offenen Posten der Rechnung (`gutgeschrieben`, `offenerBetrag`); Mahnungen fordern nur den Rest, eine Gutschrift über den vollen Betrag erledigt den Posten. Die E-Rechnung wird als Gutschrift (Typ 381) mit Bezug auf die Rechnung erzeugt. Der Auftragswert des Projekts bleibt unverändert.

---

## 2. Automatische Nummernvergabe

### 2.1 Format

```
{KÜRZEL}-JJJJ/MM/NNNNN
```

Beispiele: `AG-2026/10/00001`, `AB-2026/10/00002`, `RE-2026/10/00042`, `ST-2026/10/00043`, `GU-2026/10/00044` (Gutschrift)

Die Nummer wird beim ersten Speichern vergeben. Das ist das **mitgelieferte Muster**. Unter Einstellungen → „Nummern & Belege“ legt der Betrieb Muster, Kürzel, Text dahinter und Zählweise selbst fest (nur Admins).

### 2.2 Vergabe

Zuständig ist das Paket `service/nummern/`, für Dokumente `DokumentNummern.vergib(dokument)`:

1. Geltende Regel laden (`NummernRegeln`, Tabelle `nummern_regel`).
2. Übernehmen Folgedokumente die Zahl und hat ein Vorgänger eine (`nummer_basis`), wird sie übernommen; bei Bedarf mit Endung `-2`, `-3` …
3. Sonst den Zähler des Zeitraums (`nummern_zaehler`) mit **Zeilensperre** holen. Fehlt er, wird er angelegt, auch bei zwei gleichzeitigen Aufrufen.
4. Zahl in das Muster einsetzen. Ist sie im Bestand oder im Prüfprotokoll schon vergeben, kommt die nächste.
5. Kürzel des Typs davor, Text dahinter.

Alles läuft in der Transaktion, die das Dokument speichert: Scheitert das Speichern, ist keine Nummer verbraucht.

**Wichtig:** Mitgeliefert gibt es **einen gemeinsamen Zähler pro Monat für alle Dokumenttypen**. Rechnungsnummern allein sind deshalb nicht lückenlos aufeinanderfolgend.

**Vergleich mit den Offenen Posten (`util.Rechnungsnummern`, Issue #503):** Nur im mitgelieferten Format `JJJJ/MM/NNNNN` ist „2025/03/00012“ ohne Kürzel dasselbe Dokument wie „RE-2025/03/00012“. Mit eigenem Muster können `RE-2026-7` und `TR-2026-7` zwei echte Rechnungen sein, deshalb zählt dort nur dieselbe Nummer. Beim Buchen (`ProjektDokumentRepository.istEigeneRechnungSchonErfasst`) gilt der Posten als vorhanden, wenn er exakt gleich heißt. Eine andere Schreibweise (Groß-/Kleinschreibung, ohne Kürzel) zählt nur, wenn dahinter kein anderes eigenes Dokument steht, die Zahl ohne Kürzel außerdem nur, wenn keine andere eigene Rechnung sie trägt. Kürzel, die sich nur in Groß-/Kleinschreibung unterscheiden, lehnen die Einstellungen ab. Ältere Doppel bleiben stehen; Migration V464 hat ihnen den Bezahlt-Haken des bezahlten Zwillings im selben Projekt gegeben.

Mehr dazu, auch zu Lücken und Protokoll: `GOBD_COMPLIANCE.md`, Abschnitt 7.

---

## 3. Dokumentenkette

### 3.1 Standard-Ablauf

```
Angebot (AG)                       Nachtragsangebot (NA)   ← nur im Projekt, beliebig viele
   └→ Auftragsbestätigung (AB)        └→ Auftragsbestätigung (AB)
       ├→ Abschlagsrechnung #1 (AR)       └→ Rechnung(en) …
       ├→ Abschlagsrechnung #2 (AR)
       ├→ Teilrechnung (TR)
       └→ Schlussrechnung (SR)  (verrechnet alle vorherigen Rechnungen)
```

Jedes Angebot und jedes Nachtragsangebot bildet einen eigenen Vorgang mit eigenem Abrechnungsverlauf.

### 3.2 Regeln

- **Erstes Dokument (Basisdokument):** höchstens ein Angebot pro Projekt/Anfrage. Weitere Basisdokumente nur als Nachtragsangebot. Eine eigenständige Auftragsbestätigung oder Rechnung ohne Angebot ist nur möglich, solange es noch gar kein Basisdokument gibt.
- **Eine AB pro Angebot:** Zu einem Angebot/Nachtragsangebot gibt es höchstens eine nicht stornierte Auftragsbestätigung.
- **Rechnungen am untersten Dokument:** Hat ein Angebot eine Auftragsbestätigung, wird an der AB abgerechnet („Rechnung bitte an der Auftragsbestätigung anlegen“). Ausnahme: Wurde schon vorher am Angebot abgerechnet, bleibt die Abrechnung dort.
- **Restbetrag:** Eine neue Rechnung darf den verbleibenden Restbetrag des Basisdokuments nicht übersteigen (Toleranz 1 Cent).

### 3.3 Verknüpfungen

Jedes Dokument kann folgende Beziehungen haben:

| Beziehung | FK-Feld | Beschreibung |
|---|---|---|
| Vorgänger | `vorgaenger_id` | Verweis auf das vorhergehende Dokument |
| Nachfolger | `@OneToMany(mappedBy = "vorgaenger")` | Alle aus diesem Dokument erstellten Dokumente |
| Projekt | `projekt_id` | Zugehöriges Projekt |
| Anfrage | `anfrage_id` | Zugehörige Anfrage (solange noch kein Projekt existiert) |
| Kunde | `kunde_id` | Kunde für Rechnungsadresse |
| Ersteller | `erstellt_von_id` | Benutzer, der das Dokument erstellt hat |

Kunde, Anfrage und Projekt werden – falls nicht angegeben – vom Vorgänger bzw. von Anfrage/Projekt übernommen.

### 3.4 Abschlagsnummer-Logik

Die `abschlagsNummer` wird automatisch hochgezählt. Beim Erstellen einer neuen Abschlagsrechnung wird über `countByVorgaengerIdAndTyp()` die Anzahl bestehender Abschlagsrechnungen am selben Vorgänger ermittelt und die nächste Nummer vergeben. In der Oberfläche erscheint sie als „Abschlagsrechnung #2“.

---

## 4. Rechnung erstellen und Umwandlung zwischen Dokumenttypen

### 4.1 Erlaubte Umwandlungen

```
ANGEBOT / NACHTRAGSANGEBOT  →  AUFTRAGSBESTAETIGUNG   (nur im Projekt oder automatisch bei digitaler Annahme)
ANGEBOT / NACHTRAGSANGEBOT / AUFTRAGSBESTAETIGUNG
                            →  RECHNUNG, TEILRECHNUNG, ABSCHLAGSRECHNUNG, SCHLUSSRECHNUNG   (nur im Projekt)
RECHNUNG / TEILRECHNUNG / ABSCHLAGSRECHNUNG / SCHLUSSRECHNUNG
                            →  STORNO   (über „Stornieren“, nur gebuchte Rechnungen)
stornierte RECHNUNG / TEILRECHNUNG / ABSCHLAGSRECHNUNG / SCHLUSSRECHNUNG
                            →  neuer Entwurf desselben Typs   („Neue Rechnung aus Storno“, Abschnitt 4.5)
```

### 4.2 Dialog „Rechnung erstellen“

Projekt → Geschäftsdokumente → Basisdokument anklicken → **„Rechnung erstellen“**. Der Dialog zeigt Basisdokument, Netto-Auftragssumme, bisherige Abrechnungen und den verfügbaren Restbetrag. Zur Wahl stehen:

| Rechnungstyp | Beschreibung im Dialog | Voraussetzung |
|---|---|---|
| **Teilrechnung** | Einzelne Leistungspositionen nach Fertigstellung abrechnen | Mindestens 2 Leistungspositionen; bereits abgerechnete Positionen sind nicht vorausgewählt |
| **Abschlagsrechnung** | Pauschaler Abschlag auf den Gesamtbetrag – Eingabe „Netto absolut“, „Brutto absolut“ oder „Prozentual“ | Betrag ≤ Restbetrag |
| **Schlussrechnung** | Verbleibenden Restbetrag abrechnen | Erst nach einer Teil- oder Abschlagsrechnung |
| **Einfache Rechnung** | Gesamtbetrag in einer Rechnung abrechnen | Nur solange es keine (nicht stornierte) Rechnung zu diesem Vorgang gibt |

### 4.3 Content-Vererbung bei Umwandlung

Bei der Umwandlung werden folgende Felder vom Vorgänger übernommen (falls nicht explizit mitgeschickt):
- `htmlInhalt` – HTML-Inhalt aus dem Dokument-Editor
- `positionenJson` – Leistungspositionen (bei Typwechsel ohne die Standard-Vor-/Nachtexte; der Editor lädt beim ersten Öffnen die Standardtexte des neuen Typs)
- `projekt`, `anfrage`, `kunde` – Verknüpfungen
- `rechnungsadresseOverride` – zuletzt bearbeitete Rechnungsanschrift des Vorgangs

Das Zahlungsziel kommt – falls nicht gesetzt – aus den Kundenstammdaten (`Kunde.zahlungsziel`).

### 4.4 Übernahme Anfrage → Projekt

Wird eine Anfrage in ein Projekt überführt (`migrateFromAnfrageToProjekt()`):
1. Alle Dokumente der Anfrage werden dem Projekt zugeordnet
2. Die Anfrage-Referenz wird entfernt (`anfrage = null`), die Anfrage wird danach gelöscht
3. Projektkategorien werden aus den Dokumenten-Positionen automatisch abgeleitet

Details: `ANFRAGEWESEN.md`.

### 4.5 Neue Rechnung aus Storno

`POST /api/ausgangs-dokumente/{id}/neu-aus-storno` (kein Body, `StornoNeuauflageService`). Aus einer **stornierten** Rechnung, Teil-, Abschlags- oder Schlussrechnung entsteht mit einem Klick ein bearbeitbarer Entwurf mit denselben Inhalten, damit nach einem Storno wegen eines Tippfehlers nichts neu abgetippt werden muss. Statt der stornierten Rechnung darf `{id}` auch ihre **Stornorechnung** sein; dann gilt deren Vorgänger als Vorlage (Ergebnis identisch). Ist dieser Vorgänger keine Rechnung (Storno einer Gutschrift) → `400`, fehlt er → `404`.

- **Übernommen:** Typ, `positionenJson` (samt Vor-/Nachtexten, unverändert), `htmlInhalt`, `betreff`, `betragNetto`, Steuerart und `mwstSatz` (Brutto neu gerechnet), `zahlungszielTage`, Skonto, `leistungsdatum`/`leistungsdatumBis`, `rechnungsadresseOverride`, Kunde, Projekt, Anfrage. Eine Abschlagsrechnung behält ihre **Abschlagsnummer** (Ersatz für Nr. 1 ist wieder „1. Abschlagsrechnung“).
- **Neu:** Nummer, Datum heute, nicht gebucht, nicht versandt, nicht storniert.
- **Abschlagsnummern danach:** Eine stornierte Abschlagsrechnung, die einen Ersatz hat, zählt bei der Nummer des nächsten neuen Abschlags nicht mit (`countByVorgaengerIdAndTyp`). Nach „Nr. 1 storniert + Ersatz Nr. 1“ wird der nächste neue Abschlag Nr. 2. Eine stornierte ohne Ersatz zählt wie bisher mit. Im Abrechnungsverlauf stehen die stornierte Nr. 1 (als storniert, ohne Betrag in der Summe) und der Ersatz Nr. 1 untereinander.
- **Kette:** Vorgänger ist der Vorgänger der stornierten Rechnung (AB/Angebot). Eine eigenständige Rechnung ohne Vorgänger bekommt einen Ersatz ohne Vorgänger; die stornierte zählt dabei nicht als vorhandenes Basisdokument.
- **Prüfungen wie beim Anlegen über den Dialog „Rechnung erstellen“**, damit ein Ersatz immer geht, wenn das Original ging: Vorgang abgeschlossen, Abrechnungsbasis, gesperrter/anonymisierter Kunde. Restbetrag: Teil- und Abschlagsrechnung mit ihrem Betrag (die stornierte zählt beim Restbetrag nicht mehr), Schlussrechnung mit dem aktuellen Restbetrag (ihren Betrag rechnen Editor und Listen ohnehin aus Positionen minus den übrigen Rechnungen), **einfache Rechnung ohne Restbetrags-Prüfung** (der Dialog legt sie ohne Betrag an; ein Betrag über dem Auftragswert, etwa durch Zusatzleistungen, ist also möglich). Ist seit dem Storno eine Teil- oder Abschlagsrechnung zum Vorgang dazugekommen, den Betrag im Entwurf prüfen. Die Schlussrechnung bekommt als Betrag den aktuellen Restbetrag, nicht den alten Betrag der stornierten (ist seit dem Storno z. B. ein Abschlag dazugekommen, ist er schon abgezogen).
- **Ersatz-Bezug:** Spalte `ersatz_fuer_id` am Entwurf (V454, eindeutig): je stornierter Rechnung höchstens ein Ersatz, sonst `409` mit der Nummer des vorhandenen. Wird der Ersatz-Entwurf gelöscht, ist der Platz wieder frei; wird der Ersatz selbst storniert, dient er wieder als Vorlage. Antworten mit `AusgangsGeschaeftsDokumentResponseDto` tragen `ersatzFuerId`/`ersatzFuerNummer` (am Ersatz) bzw. `ersetztDurchId`/`ersetztDurchNummer` (an der stornierten Rechnung **und an ihrer Stornorechnung**), für ganze Listen aus einer Abfrage.
- **Prüfprotokoll:** „Initiale Erstellung“ wie beim Anlegen, danach ein Eintrag „Neu angelegt als Ersatz für <Nummer>“ mit dem endgültigen Inhalt (Betrag, Positionen, Abschlagsnummer); der erste Eintrag zeigt den Zwischenstand, den das normale Anlegen erzeugt.
- **Unverändert:** die stornierte Rechnung, ihre Stornorechnung und die Offenen Posten.

---

## 5. Umsatzsteuer

### 5.1 Felder

| Feld | Typ | Beschreibung |
|---|---|---|
| `betragNetto` | `BigDecimal(12,2)` | Nettobetrag |
| `betragBrutto` | `BigDecimal(12,2)` | Bruttobetrag |
| `steuerart` | `Steuerart` | `REGEL`, `KLEINUNTERNEHMER` (§ 19 UStG) oder `BAULEISTUNG_13B` (§ 13b UStG); trägt Satz, Hinweis und XML-Kategorie |
| `mwstSatz` | `BigDecimal(5,4)` | Satz als Dezimalzahl (`0.19` für 19 %, `0` beim Kleinunternehmer und bei § 13b); folgt der Steuerart |

### 5.2 Berechnung

```
Brutto = Netto × (1 + mwstSatz)   (kaufmännisch auf 2 Stellen gerundet)
MwSt-Betrag = Netto × mwstSatz
```

Die Methode `getMwstBetrag()` auf der Entity berechnet:
```java
betragNetto.multiply(mwstSatz)
```

Bei Stornorechnungen werden Netto und Brutto immer als Minderung (negativ) gespeichert.

Gerechnet wird nur in `service/steuer/SteuerRechnung`, nie mit einem festen Satz.

### 5.3 Welche Umsatzsteuer bekommt ein Dokument?

Das bestimmt immer der Server (`service/steuer/SteuerartErmittlung`), nie der Browser:

1. **Storno, Gutschrift und Ersatzrechnung** übernehmen Steuerart und Satz des Originals. Storno und Gutschrift bleiben fest; die Ersatzrechnung lässt sich umstellen wie jeder andere Entwurf (z. B. weil das Original aus Versehen 19 % hatte).
2. Gibt es im selben Vorgang (Angebot, AB und alle Rechnungen daraus) schon eine **gestellte, nicht stornierte Rechnung**, gilt deren Steuerart.
3. Sonst erbt ein neues Dokument die **Bauleistung nach § 13b** von seinem Vorgänger (Angebot → AB → Rechnung), solange der Betrieb kein Kleinunternehmer ist. Das gilt auch, wenn am Kunden inzwischen etwas fehlt; das meldet erst das Buchen.
4. Sonst gilt die Einstellung „Kleinunternehmer (§ 19 UStG)“ unter Firma.

Ausnahme digitale Annahme: Die automatisch erzeugte AB behält die Umsatzsteuer, mit der der Kunde das Angebot angenommen hat; die Rechnung daraus folgt wieder den Regeln oben.

Umschalten unter Firma ändert kein vorhandenes Dokument. Noch änderbare Dokumente lassen sich einzeln umstellen (`PUT /api/ausgangs-dokumente/{id}/steuerart`).

**Bauleistung an Baubetrieb (§ 13b UStG):** schaltet der Betrieb je Dokument ein, nie die Firmeneinstellung. Einschalten geht nur (`service/steuer/Bauleistung13b`), wenn der Betrieb kein Kleinunternehmer ist, der Kunde als Firma angelegt ist und eine gültige USt-IdNr. hat und im Vorgang keine gestellte Rechnung mit anderer Umsatzsteuer dagegensteht. Kunde ist der des Dokuments, sonst der des Projekts, sonst der der Anfrage (`util/kunde/DokumentKunde`). Ausschalten geht immer, außer eine gestellte § 13b-Rechnung bindet den Vorgang. Beim Kleinunternehmer gibt es den Schalter nie, auch nicht an einem alten § 13b-Dokument: Zurück führt dort nur der Vorschlag `KLEINUNTERNEHMER`, denn 19 % dürfte er nicht ausweisen (§ 14c UStG). Nur eine gestellte Rechnung mit 19 % im Vorgang erlaubt `REGEL`. Ob der Kunde selbst Bauleistungen erbringt (Bescheinigung USt 1 TG), prüft das Programm nicht. Den Zustand des Schalters liefert `bauleistung` (`aktiv`, `sperrgrund`; `null` = kein Schalter).

**Was der Server zum Umstellen vorschlägt** (`steuerartVorschlag`, in dieser Reihenfolge):

| Lage | Vorschlag | `steuerartVorschlagGrund` | `steuerartSperrgrund` |
|---|---|---|---|
| Weicht von der gestellten, nicht stornierten Rechnung im Vorgang ab | deren Steuerart, auch gegen die Firmeneinstellung | `VORGANG` | – |
| Ersatzrechnung weicht von der Firmeneinstellung ab | Firmeneinstellung | `ERSATZRECHNUNG` | wenn eine gestellte Rechnung im Vorgang dagegensteht |
| Anderes Dokument weicht von der Firmeneinstellung ab | Firmeneinstellung | `FIRMENEINSTELLUNG` | wie oben |

Eine bewusst eingeschaltete Bauleistung nach § 13b löst bei 19 % in der Firmeneinstellung keinen Vorschlag aus, auch nicht an einer Ersatzrechnung. Bindet eine gestellte § 13b-Rechnung und fehlt am Kunden etwas, steht der Grund in `steuerartSperrgrund`.

**Sperren:** Eine Rechnung mit anderer Steuerart als die gestellte Rechnung im Vorgang lässt sich nicht buchen, auch nicht über den E-Mail-Versand (`400`, vor jedem Schreiben; der Editor bucht vor dem Senden, es geht also nichts raus). Eine § 13b-Rechnung lässt sich außerdem nur buchen, wenn der Kunde als Firma mit gültiger USt-IdNr. angelegt ist. Storno und Gutschrift sind von beidem ausgenommen. Eine E-Rechnung mit § 13b gibt es aber auch für sie nicht ohne die USt-IdNr. (`400`), das normale PDF schon. Ein alter Stand, der eine solche Abweichung zurückbringen würde, lässt sich nicht wiederherstellen; ein § 13b-Stand auch dann nicht, wenn am Kunden etwas fehlt. Ist der Betrieb Kleinunternehmer, bringt ein Stand weder 19 % noch § 13b zurück (§ 14c UStG), außer eine gestellte Rechnung im Vorgang trägt diese Steuerart. Verglichen wird die Steuerart, nicht der Satz. Ein § 13b-Entwurf bleibt nach dem Wechsel zum Kleinunternehmer buchbar: Maßgeblich ist, wann die Leistung erbracht wurde, und eine Leistung aus der Zeit davor wird zu Recht mit § 13b abgerechnet; der gelbe Hinweis schlägt das Umstellen nur vor.

**Altbestand:** Alle Dokumente von vor V474 sind `REGEL`. Ein abweichender gespeicherter Satz (z. B. 16 % aus 2020) bleibt stehen und wird so gedruckt und in die E-Rechnung geschrieben (`service/steuer/DokumentSteuer`), beim Druck eines Stands dessen Satz. Umstellen setzt den Satz der neuen Steuerart. `REGEL` mit 0 %: PDF ja, E-Rechnung nein (kein Befreiungsgrund).

Das gilt auch für noch offene alte Angebote und Auftragsbestätigungen: Sie werden weiter mit ihrem alten Satz gedruckt und lassen sich nicht auf 19 % umstellen, weil ihre Steuerart schon `REGEL` ist. Für einen neuen Auftrag ein neues Angebot anlegen.

**Kleinunternehmer und § 13b im PDF:** keine Zeile „Umsatzsteuer“, kein „netto“/„brutto“, Gesamtsumme = Summe nach Rabatt, darunter „Steuerfrei als Kleinunternehmer nach § 19 UStG.“ bzw. „Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).“

### 5.4 Nettopreise und Erfolgsanalyse

- **Projekt- und Anfragepreis netto** (`nettoPreis`, `betragNetto`) rechnet nur `service/steuer/Nettopreise`: das Netto der Dokumente, die auch den Bruttopreis bestimmen (gleiche Auswahl wie `ProjektpreisService`, umgesetzt in `service/projektpreis/NettoAusDokumenten`). Beispiel: AB 1.000 €/1.190 € mit 19 % und dazu ein Abschlag 500 € als Kleinunternehmer ergibt netto 1.000 €. Passt der gespeicherte Bruttopreis zu keiner Auswahl, gilt das Verhältnis netto/brutto der Dokumente; ohne Dokumente der Satz der Firmeneinstellung. Eine Abfrage je Liste.
- **Erfolgsanalyse:** Beim Kleinunternehmer zählen Eingangsrechnungen mit Umsatzsteuer (gezahlter Betrag, sonst brutto, sonst netto + Satz), weil es keine Vorsteuer zurückgibt; ebenso Kassenbons und Barausgaben. Es gilt die heutige Einstellung für alle Jahre.

---

## 6. Rechnungsadresse

### 6.1 Standard

Die Rechnungsadresse kommt standardmäßig aus den **Kundenstammdaten** (Entity `Kunde`, FK `kunde_id`): Name, Ansprechpartner, Straße, PLZ, Ort.

### 6.2 Override pro Dokument

Über das Feld `rechnungsadresseOverride` (max. 500 Zeichen) kann pro Dokument eine **abweichende Rechnungsadresse** hinterlegt werden. Dieses Override ändert **nicht** die Kundenstammdaten.

**Logik:**
- `rechnungsadresseOverride` gesetzt → Override-Adresse verwenden
- `rechnungsadresseOverride` leer → Adresse aus Kunde laden
- **Vererbung:** Ein neues Dokument im selben Projekt (bzw. derselben Anfrage) erbt die zuletzt bearbeitete Anschrift. Danach hat jedes Dokument seine eigene, unabhängig änderbare Kopie.

### 6.3 Leistungsdatum

Tag oder Zeitraum, in dem die Arbeit ausgeführt wurde (§ 14 UStG): `leistungsdatum` (Tag oder Beginn) und `leistungsdatumBis` (Ende, `null` = einzelner Tag), seit V476. Bestehende Dokumente bleiben leer. Prüfen, Übernehmen und Schreiben als Text macht nur `service/leistungsdatum/Leistungszeitraum`.

- **Eingabe:** Ende ohne Beginn und Ende vor Beginn werden abgelehnt (`400`), gleicher Tag wird zum einzelnen Tag, Daten in der Zukunft sind erlaubt. Beim Speichern gilt immer der gesendete Wert, `null` löscht ihn.
- **Übernahme:** Stornorechnung, Gutschrift (nur beim Anlegen, ein eigener Wert geht vor) und Ersatzrechnung nehmen den Wert der Rechnung; Gutschrift und Ersatzrechnung lassen sich danach ändern. Normale Folgedokumente (z. B. AB → Rechnung) übernehmen nichts.
- **PDF:** Der Platzhalter `{{LEISTUNGSDATUM}}` wird „15.12.2026“ oder „01.12.2026 bis 15.12.2026“, ohne Eintrag leer. Ohne Briefvorlage druckt das PDF „Leistungsdatum: …“ und nimmt ohne Eintrag das Rechnungsdatum. Eine Mahnung ohne Briefvorlage lässt die Zeile ohne Eintrag weg.
- **E-Rechnung:** Tag = BT-72, Zeitraum = BG-14, ohne Eintrag das Rechnungsdatum (`docs/ZUGFERD_E_INVOICING.md`).
- **Automatische Dokumente:** Die automatische Auftragsbestätigung setzt ihren eigenen Wert ein, die Mahnung den der angemahnten Rechnung, sonst nichts.
- **Buchen** ohne Leistungsdatum lehnt der Server nicht ab; danach ist es wie alles andere gesperrt.
- **Stände:** gehört zum Inhalt (festhalten, wiederherstellen, vergleichen). In den Fingerabdruck geht es nur ein, wenn etwas eingetragen ist, damit ältere Fingerabdrücke gültig bleiben.

### 6.4 Skonto

`skontoProzent` und `skontoTage` an Angebot, Nachtragsangebot, Auftragsbestätigung und allen Rechnungsarten, seit V495; beide leer = kein Skonto. Gutschrift, Storno und Mahnung tragen nie eines (`SkontoAnlass`). Was gilt und was geändert werden darf, entscheidet nur `service/skonto/SkontoVorgaben`.

- **Beim Anlegen** (ohne `skontoAktiv` in der Anfrage): das Skonto der stornierten Rechnung, die ersetzt wird, sonst das des Vorgängers, auch wenn es dort keines gibt (so bei allen Dokumenten von vor V495). Nur ohne beide zählen Einstellung und Kunde. So läuft Zugesagtes vom Angebot bis in die Rechnung, auch wenn Skonto inzwischen ausgeschaltet ist.
- **Zusage einhalten (`SkontoZusagen`):** Es zählt das nächste nicht stornierte Dokument davor, egal wie es den Kunden erreicht hat (auch ausgedruckt). Hat der Kunde online angenommen, gilt das Skonto der angenommenen Freigabe. Ein schlechteres Skonto verlangt eine Bestätigung (`skontoAbweichungBestaetigt`), sonst `409`. Die Bestätigung bleibt am Dokument, gilt bis zu den bestätigten Werten und erlischt, sobald das Dokument die Zusage wieder einhält. Im Protokoll stehen jede Änderung auf weniger als zugesagt und der Weg zurück.
- **Ändern:** bis zum Buchen; `skontoAktiv: false` leert, `true` verlangt gültige Werte (über 0 bis 20 %, 1 bis 365 Tage), ohne Feld bleibt der Stand. Ist Skonto ausgeschaltet, lässt es sich nur noch abschalten (sonst `403`).
- **Platzhalter:** `{{SKONTO}}` (ganzer Satz) und fünf Einzelwerte, alle aus `service/skonto/SkontoTexte`. Niemand braucht sie: Der Satz steht von selbst im PDF. Er entfällt nur, wenn ein Skonto-Platzhalter im Text (`kopfdaten.skontoImText`) oder auf Seite 1 der Briefvorlage steht.
- **PDF:** Angebote und Auftragsbestätigungen nennen „2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum“, Rechnungen unter dem Summenblock „Bei Zahlung bis 12.01.2027 2 % Skonto (23,80 €): 1.166,20 €“ (`service/rechnungpdf/SkontoSatz`), gerechnet vom gedruckten Zahlbetrag, bei der Schlussrechnung also vom Rest. Die Frist zählt ab dem gedruckten Rechnungsdatum.
- **E-Rechnung:** `docs/ZUGFERD_E_INVOICING.md` 1.5.
- **Stände:** gehört zum Inhalt (festhalten, vergleichen, wiederherstellen). In den Fingerabdruck geht es nur ein, wenn eines eingetragen ist. Ist Skonto ausgeschaltet, kommt beim Wiederherstellen keines zurück, der übrige Inhalt schon. Würde der Stand eine Zusage brechen, behält der Entwurf sein Skonto.

Vertrag: [skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md).

---

## 7. Positionen-JSON

### 7.1 Struktur

Die Positionen werden als JSON im Feld `positionenJson` (Text-Spalte) gespeichert – entweder als Liste von Blöcken oder als Objekt `{ blocks: [...], globalRabatt: … }`. Block-Typen:

| Block-Typ | Im Editor | Beschreibung |
|---|---|---|
| `TEXT` | Textbaustein | Freitext-Block |
| `SERVICE` | Leistung / Stundensätze / Material | Leistungsposition mit Menge, Einheit, Preis, optional Rabatt |
| `CLOSURE` | – | Zusammenfassung (Netto, MwSt, Brutto, Abrechnungsstand) |
| `SEPARATOR` | Trennlinie | Horizontale Trennlinie |
| `SECTION_HEADER` | Bauabschnitt | Abschnitts-Überschrift, kann Leistungen enthalten |
| `SUBTOTAL` | – | Zwischensumme |

Leistungen können als **optional** oder **alternativ** markiert sein (Knopf mit der Art der Position: „Fest beauftragt“, „Optional“ oder „Alternativ“); solche Positionen zählen nicht zur Nettosumme, bis sie beauftragt sind (siehe `ANGEBOTSWESEN.md`).

### 7.2 Netto-Berechnung aus Positionen

Falls `betragNetto` nicht gespeichert ist, wird der Nettobetrag aus dem `positionenJson` berechnet (`berechneNettoAusPositionenJson()`): Summe aller nicht-optionalen Leistungen (auch innerhalb von Bauabschnitten) inklusive Positionsrabatt, danach abzüglich Pauschalrabatt.

---

## 8. Abrechnungsverlauf

### 8.1 Zweck

Der Abrechnungsverlauf zeigt für ein Basisdokument (Angebot, Nachtragsangebot oder AB) alle direkt daraus erstellten Rechnungen und den verbleibenden **Restbetrag**.

### 8.2 Berechnung

```
Basisbetrag (Netto des Basisdokuments)
  − Abschlags-/Teilrechnungen (Netto, nicht storniert)
  − weitere Rechnungen (Netto, nicht storniert)
  = Restbetrag
```

Stornierte Dokumente werden aus der Summe **ausgenommen**. Bei Teilrechnungen merkt sich der Verlauf, welche Positionen schon abgerechnet sind (`bereitsAbgerechneteBlockIds`).

### 8.3 Schlussrechnung

- Die Schlussrechnung rechnet **ihre eigenen Positionen** ab und zieht die bereits gestellten Rechnungen ab. Entfallene Leistungen (aus der Schlussrechnung gelöscht) und zusätzlich angefallene Leistungen werden dadurch korrekt berücksichtigt; der Editor weist die Differenz zum Angebot aus.
- Solange die Schlussrechnung ein Entwurf ist, wird ihr Betrag bei jeder Anzeige neu abgeleitet (z. B. wenn danach noch eine Teilrechnung storniert wird).
- Beim Buchen (auch beim Buchen durch den E-Mail-Versand) wird genau dieser abgeleitete Betrag festgeschrieben. Weicht er vom gespeicherten ab, weil nach dem letzten Speichern eine Rechnung storniert oder gestellt wurde, wird er vorher übernommen und mit altem und neuem Betrag im Prüfprotokoll vermerkt.
- Ist sie gebucht oder versendet, gilt der gespeicherte Betrag unverändert (GoBD) – auch bei alten Schlussrechnungen ohne Positionen. Anzeige, Offene Posten und Beleg zeigen dann denselben Betrag, selbst wenn später eine andere Rechnung storniert wird.
- Wird eine Abschlagsrechnung storniert, werden zugehörige, nicht stornierte **gebuchte** Schlussrechnungen am selben Vorgänger **automatisch mitstorniert**. Ein Schlussrechnungs-Entwurf bleibt stehen; sein Betrag wird bei jeder Anzeige ohne den stornierten Abschlag abgeleitet. Deshalb zeigt das Projekt nach dem Stornieren einen Hinweis: „mitstorniert“ (Info) bzw. „Entwurf prüfen“ (Warnung).

Auf Rechnungen kann ein **Abrechnungsstand** (Auftragssumme, bereits gestellte Rechnungen, offener Rest, wahlweise mit Fortschrittsbalken) gedruckt werden.

**Zeilen „diese Rechnung“ und Differenzzeile anpassen.** Der Handwerker kann im Editor die Zeile „diese Rechnung“ (bzw. „diese Abschlagsrechnung“/„diese Schlussrechnung“) und die Differenzzeile („Zusätzliche Leistungen“/„Nicht angefallen“) selbst beschriften (Bezeichnung + Unterzeile) oder ganz aus dem PDF nehmen. Der Editor speichert das im `positionenJson` unter `abschlussZeilen` und schickt es beim Drucken im PDF-Request mit (`abrechnungsverlauf.dieseRechnungZeile` / `.differenzZeile`, siehe 10.6).
- **Nur die Zeile fällt weg.** Auftragssumme, Zahlbetrag, Steuer, Fortschrittsbalken und „Noch offen“ bleiben exakt gleich; der Rest wird weiter mit der Differenz gerechnet (bei abschließender Rechnung also 0,00 € bzw. ausgeblendet wie bisher). Die Spalte geht dann optisch nicht mehr auf – das ist gewollt.
- Die Differenzzeile gibt es nur, wenn die Rechnung den Auftrag abschließt und mindestens 1 Cent Unterschied besteht; sonst hat ihre Anpassung keine Wirkung. Vorzeichen und Betrag bleiben automatisch.
- Eine eigene Unterzeile der Differenzzeile geht vor den automatisch ermittelten Leistungsnamen (`differenzHinweis`) und vor „Unterschied zur Auftragsbestätigung“.
- Gebuchte Rechnungen: Die Anpassung ist Teil des Dokumentinhalts (`positionenJson`) und wird beim erneuten Drucken wieder mitgeschickt.

### 8.4 Endpoint

```
GET /api/ausgangs-dokumente/{id}/abrechnungsverlauf
```

Gibt ein `AbrechnungsverlaufDto` zurück mit:
- Basisdokument-Daten (ID, Nummer, Typ, Datum, Netto-Betrag, Positionen)
- Liste der Rechnungen (Nummer, Typ, Datum, Netto-Betrag, Abschlagsnummer, storniert)
- `bereitsAbgerechnet`, `restbetrag`, `bereitsAbgerechneteBlockIds`

---

## 9. Buchung und Offene Posten

### 9.1 Buchungsvorgang

Gebucht wird automatisch aus dem Dokument-Editor:

| Aktion im Editor | Wirkung bei Rechnungstypen |
|---|---|
| **Drucken** → „Drucken & Buchen“ | Gewähltes Datum speichern, buchen + sperren |
| **PDF** (Standard oder ZUGFeRD) | Warnung, dann gewähltes Datum speichern, buchen + sperren |
| **E-Mail** | Gewähltes Datum speichern; gebucht wird beim Klick auf „E-Mail senden“, danach Versanddatum setzen |
| **Entwurf** | Kein Buchen, Datum bleibt – PDF mit Wasserzeichen „ENTWURF“ |

**Datum oben auf dem Dokument:** Weicht das gespeicherte Datum von heute ab, fragt der erste Dialog (Druckoptionen, Formatwahl PDF bzw. E-Mail) danach: „Heute“ (Vorauswahl), „Bisheriges Datum behalten“ oder „Anderes Datum …“ (`DokumentDatumWahl`, Regeln in `datumWahlRegeln.ts`). Rechnungen dürfen nicht in der Zukunft datiert werden; ältere Daten sind erlaubt. Das Zahlungsziel zählt ab dem gewählten Datum. Beim Laden stellt der Editor nichts mehr still auf heute um. Gesperrte Dokumente und Entwürfe mit Wasserzeichen fragen nicht.

Technisch (`buchen()` bzw. `buchenNachEmailVersand()`):

1. `gebucht = true`, `gebuchtAm = heute` setzen (nur Rechnungstypen, Gutschrift, Storno – Angebote/ABs werden nie gebucht)
2. Für Rechnung, Teil-, Abschlags- und Schlussrechnung: Automatischer Eintrag in `ProjektGeschaeftsdokument` (Offene Posten) – nur wenn das Dokument einem Projekt zugeordnet ist
3. Bei E-Mail-Versand zusätzlich: `versandDatum = heute` (auch bei Angeboten/ABs)
4. Audit-Einträge `GEBUCHT` bzw. `VERSENDET` in der Hash-Kette (siehe `GOBD_COMPLIANCE.md`)

Das gedruckte bzw. exportierte PDF wird zusätzlich auf dem Server archiviert (`pdf-speichern`) und am Offenen Posten hinterlegt.

### 9.2 Offene-Posten-Eintrag

Für jede gebuchte Rechnung (mit Projekt) wird automatisch ein `ProjektGeschaeftsdokument`-Eintrag erstellt:

| Feld | Quelle |
|---|---|
| `dokumentid` | Dokumentnummer des AusgangsGeschaeftsDokuments |
| `geschaeftsdokumentart` | „Rechnung“, „Teilrechnung“, „Abschlagsrechnung“ oder „Schlussrechnung“ |
| `rechnungsdatum` | Datum des Dokuments |
| `bruttoBetrag` | Bruttobetrag des Dokuments |
| `bezahlt` | Initial `false` |
| `faelligkeitsdatum` | `datum + zahlungszielTage` (sonst Zahlungsziel des Kunden) |
| `skontoProzent`, `skontoTage` | Skonto des Dokuments, leer = keines |
| `emailVersandDatum` | Versanddatum, sobald per E-Mail versendet |
| `systemGeneriert` | `true` – nur solche Einträge werden automatisch gemahnt |

### 9.3 Mahnwesen

Unbezahlte Rechnungen können automatisch gemahnt werden (Zahlungserinnerung → 1. Mahnung → 2. Mahnung, `Mahnstufe`-Enum). Mahnungen werden als `ProjektGeschaeftsdokument` mit `referenzDokument` → Original-Rechnung gespeichert. Ohne E-Mail-Adresse des Kunden liegt die Mahnung zum Drucken unter der Rechnung und geht per Post; ihre Zahlungsfrist läuft erst ab dem Druck. Die nächste Stufe folgt, wenn die Frist auf dem vorigen Schreiben abgelaufen ist. Details: `ZAHLUNGSVERKEHR.md`.

---

## 10. PDF-Generierung (`RechnungPdfService`)

### 10.1 Architektur

Die PDF-Generierung verwendet **OpenPDF** (Fork von iText 2, Paket `org.openpdf`) mit dem **ColumnText-„Schütten“-Prinzip** (`generatePdfBytes(RechnungDto)`):
1. Inhalt wird in einen ColumnText-Container geschrieben
2. Bei Seitenüberlauf wird automatisch eine neue Seite angelegt
3. Folgeseiten erhalten einen eigenen Kopf (`renderFolgeSeitenKopf`)

Aufgerufen wird der Service über `POST /api/dokument-generator/pdf` bzw. `/preview`. Das Layout (Briefkopf, Adressfeld, Logo …) kommt aus der im **Formularwesen** zugewiesenen Vorlage.

### 10.2 PDF-Aufbau

```
┌─────────────────────────────┐
│  Hintergrundbild (optional) │
│  Briefkopf (Firmendaten)    │
│  Kundenadresse              │
│  Datum, Dokumentnummer      │
│  Betreff                    │
├─────────────────────────────┤
│  Positionen-Tabelle         │
│  (SERVICE, TEXT, SUBTOTAL)  │
│  ...                        │
├─────────────────────────────┤
│  Zusammenfassung (CLOSURE)  │
│  Netto, Rabatt, MwSt, Brutto│
├─────────────────────────────┤
│  Abrechnungsstand           │
│  (bei Folgerechnungen)      │
├─────────────────────────────┤
│  Skonto (falls vereinbart)  │
└─────────────────────────────┘
```

Schrift: Open Sans / Montserrat; Linien, Tabellenkopf und Summen in der Textfarbe des Dokuments. Beim Entwurfsversand trägt das PDF das Wasserzeichen „ENTWURF“; beim endgültigen Drucken/Buchen wird ein Wasserzeichen aus der Vorlage entfernt.

### 10.3 Content-Block-Typen im PDF

| Block-Typ | Rendering |
|---|---|
| `SERVICE` | Leistungszeile mit Menge × Preis = Gesamt (ggf. Rabatt) |
| `TEXT` | HTML-formatierter Freitext (fett, kursiv, Listen, Bilder, Farben) |
| `CLOSURE` | Netto/Rabatt/MwSt/Brutto-Aufschlüsselung, ggf. Abrechnungsstand |
| `SEPARATOR` | Horizontale Linie |
| `SECTION_HEADER` | Abschnitts-Überschrift (Bauabschnitt) |
| `SUBTOTAL` | Zwischensummen-Zeile |

### 10.4 HTML-Parsing

Der Service parst Rich-Text-HTML in PDF-Elemente und unterstützt:
- **Formatierung:** Fett, kursiv, unterstrichen
- **Farben:** Text- und Hintergrundfarben
- **Schriftgrößen:** Verschiedene Font-Sizes
- **Listen:** Aufzählungen und nummerierte Listen
- **Bilder:** Eingebettete Bilder
- **Formular-Blöcke:** Layout-Blöcke aus dem Formularwesen

### 10.5 ZUGFeRD-Integration

Beim Export oder Versand im Format **„ZUGFeRD PDF“** wird das PDF über `POST /api/dokument-generator/zugferd-pdf` mit maschinenlesbaren Rechnungsdaten (EN 16931) angereichert (siehe `ZUGFERD_E_INVOICING.md`). Vorher prüft das Programm, ob die Firmendaten vollständig sind – sonst wird **nicht** gebucht. Das Format gibt es nur für Rechnungen (auch Teil-, Abschlags- und Schlussrechnung), Gutschriften und Stornos und nie für einen Entwurf mit Wasserzeichen; alles andere lehnt der Server mit `400` ab (`service/zugferd/ERechnungErlaubnis`).

### 10.6 Abrechnungsstand im Summenblock

Den Summenblock einer Rechnung mit Bezug zu Angebot/Auftragsbestätigung (`abrechnungsverlauf.basisdokumentBetragNetto > 0`) setzt `service/rechnungpdf/RechnungAbrechnungsstandPdf` (Abschnitte „Abrechnungsstand“ und „Zu zahlen“); die Beträge (Differenz, Rest, Prozent, Anteil) rechnet die reine Klasse `AbrechnungsstandRechnung`. `RechnungPdfService#addSummenBlock` ruft nur noch auf. Zeichenbausteine (Überschrift, Balken, Übersichts-/Zahlzeile) liegen in `SummenblockBausteine`, Farben in `RechnungPdfStil`.

Request-Felder im Objekt `abrechnungsverlauf` von `POST /api/dokument-generator/pdf`, `/preview` und `/zugferd-pdf`:

| Feld | Typ | Bedeutung |
|---|---|---|
| `balkenAnzeigen` | Boolean | Fortschrittsbalken zeigen; fehlt = ja |
| `differenzHinweis` | String | Leistungsnamen als Unterzeile der Differenzzeile; serverseitig bereinigt, max. 200 Zeichen |
| `schliesstAuftragAb` | Boolean | einfache Rechnung über den ganzen Auftrag schließt ihn ab; fehlt = nein |
| `dieseRechnungZeile` | Objekt, optional | `{ "bezeichnung", "unterzeile", "ausblenden" }` für die Zeile „diese Rechnung“ |
| `differenzZeile` | Objekt, optional | dasselbe für die Differenzzeile |

`dieseRechnungZeile`/`differenzZeile` (Record `AbschlussZeileAnpassung`): jedes Feld einzeln optional. `bezeichnung`/`unterzeile` leer oder nur Leerzeichen → automatischer Text; `ausblenden` fehlt → `false`. Serverseitig werden die Texte getrimmt, Steuer- und unsichtbare Formatzeichen (auch Zeilenumbrüche, Richtungsumkehr U+202E, Zero-Width U+200B) zu Leerzeichen und auf 80 (`bezeichnung`) bzw. 200 Zeichen (`unterzeile`) mit „…“ gekürzt (`util/DruckTextBegrenzung`). Unsinn wird gekürzt, nicht abgelehnt; es gibt keine neuen Fehlercodes. Der Text ist Klartext, HTML wird wörtlich gedruckt. Die E-Rechnung (XML) ist davon nicht betroffen, ihre Beträge ändern sich nie.

---

## 11. Rechnungsübersicht

### 11.1 Frontend-Ansicht

Menü: Finanzen & Controlling → Buchhaltung → **„Rechnungen“** (`/rechnungsuebersicht`, Seite „RECHNUNGSÜBERSICHT – Alle Eingangs- und Ausgangsrechnungen nach Monat“).

Als **Ausgangsrechnungen** erscheinen nur Rechnungen, Teil-, Abschlags- und Schlussrechnungen, Gutschriften und Stornorechnungen, die **gebucht, versendet oder storniert** sind – Entwürfe nicht. Diese Regel steht einmal in `service/rechnung/GestellteRechnungen`; die Erfolgsanalyse rechnet ihren Umsatz (netto) aus genau derselben Menge. Jede Zeile nennt netto und brutto mit dem gespeicherten Vorzeichen (Gutschrift und Storno einer Rechnung negativ); die Schlussrechnung steht nur mit dem Rest nach Abzug der übrigen Rechnungen. **Eingangsrechnungen** zeigen die Lieferantenrechnungen, die der angemeldete Benutzer laut Abteilungsrechten sehen darf.

Einen eigenen Upload hat diese Seite nicht: Eingangsrechnungen kommen per E-Mail, über Lieferanten → Dokumente oder über „Belege“ (dort erst nach dem Prüfen). Bei einer XML-E-Rechnung zeigt die Zeile das PDF (PDF des Lieferanten oder die erzeugte Lesefassung) und bietet die Original-XML zum Herunterladen an.

### 11.2 API-Endpoints

| Endpoint | Beschreibung |
|---|---|
| `GET /api/rechnungsuebersicht/ausgang` | Ausgangsrechnungen (Parameter `year`, `month`, `search`); je Zeile `nettoBetrag` und `bruttoBetrag` |
| `GET /api/rechnungsuebersicht/eingang` | Eingangsrechnungen (Parameter `year`, `month`, `search`). Jede Zeile nennt `originalXmlUrl` (Download der Original-XML einer E-Rechnung, sonst `null`) und `lesefassung` (`true`: `pdfUrl` zeigt die aus der XML erzeugte Lesefassung) |
| `POST /api/rechnungsuebersicht/merge-pdf` | Sammel-PDF aus ausgewählten Rechnungen erstellen. Nimmt nur echte PDFs auf; Eingangsrechnungen ohne PDF-Datei (Foto, Datei fehlt) bleiben draußen; eine XML-E-Rechnung geht mit ihrer Lesefassung ins Sammel-PDF, ihre IDs stehen im Antwort-Header `X-Nicht-Enthalten` |

### 11.3 Filter

- **Jahr:** Filterung nach Rechnungsjahr
- **Monat:** „Alle Monate“ oder Januar–Dezember
- **Suche:** Ausgang: Dokumentnummer, Dokumentart, Datum, Betrag (netto und brutto), Auftragsnummer, Kunde

### 11.4 Sammel-PDF-Export

Ausgewählte Rechnungen (Eingang und/oder Ausgang) können als zusammengefügtes PDF exportiert werden. Der Download heißt `Rechnungen_JJJJ.pdf` bzw. `Rechnungen_JJJJ_MM.pdf` (bei gewähltem Monat).

---

## 12. API-Referenz (Ausgangs-Geschäftsdokumente)

### 12.1 Basis-URL

```
/api/ausgangs-dokumente
```

### 12.2 Endpoints

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{id}` | Einzelnes Dokument abrufen |
| `GET` | `/projekt/{projektId}` | Alle Dokumente eines Projekts (inkl. Mahnungen als virtuelle Einträge) |
| `GET` | `/anfrage/{anfrageId}` | Alle Dokumente einer Anfrage |
| `GET` | `/projekt/{projektId}/geerbte-rechnungsadresse` | Rechnungsanschrift, die ein neues Dokument erben würde |
| `GET` | `/anfrage/{anfrageId}/geerbte-rechnungsadresse` | dito für Anfragen |
| `POST` | `/` | Neues Dokument erstellen (vergibt Nummer und Bearbeitungssperre) |
| `PUT` | `/{id}` | Dokument aktualisieren (nur wenn bearbeitbar und Sperre gehalten, sonst 409) |
| `POST` | `/{id}/buchen` | Dokument buchen (sperrt Rechnungstypen) |
| `POST` | `/{id}/email-versendet` | Nach E-Mail-Versand buchen + Versanddatum |
| `POST` | `/{id}/pdf-speichern` | Erzeugtes PDF archivieren und am Offenen Posten hinterlegen |
| `POST` | `/{id}/storno?grund=…` | Gebuchte Rechnung stornieren (erstellt Stornorechnung; nicht für Stornorechnungen und Entwürfe) |
| `POST` | `/{id}/neu-aus-storno` | Neue Rechnung aus einer stornierten Rechnung (Entwurf mit denselben Inhalten, Abschnitt 4.5); vergibt die Bearbeitungssperre. `404` unbekannt, `400` kein Rechnungstyp/nicht storniert/Regel des Anlegens, `409` schon ersetzt |
| `DELETE` | `/{id}?begruendung=…` | Entwurf löschen (nicht wenn gebucht, versandt, digital angenommen oder storniert) |
| `GET` | `/{id}/abrechnungsverlauf` | Abrechnungsverlauf abrufen |
| `GET` | `/{id}/historie` | Audit-Verlauf des Dokuments („Verlauf anzeigen“) |
| `GET` | `/historie/nummer/{dokumentNummer}` | Audit-Verlauf über die Nummer (auch für gelöschte Entwürfe) |
| `GET` | `/freigabe-status?ids=…` | Status der digitalen Freigaben |
| `GET` | `/{id}/freigabe-audit` | Annahme-Nachweis |

### 12.3 Request/Response-DTOs

**Erstellen (`AusgangsGeschaeftsDokumentErstellenDto`):**
- `typ` – Dokumenttyp (Pflicht)
- `datum` – Dokumentdatum (Standard: heute)
- `projektId` / `anfrageId` – Kontext-Zuordnung
- `kundeId` – Kunde für Rechnungsadresse
- `betreff` – Betreff/Titel
- `htmlInhalt` – HTML-Inhalt
- `positionenJson` – Positionen als JSON
- `betragNetto` – Nettobetrag (Umsatzsteuer und Brutto bestimmt der Server, siehe 5.3)
- `zahlungszielTage` – Zahlungsziel in Tagen
- `leistungsdatum`, `leistungsdatumBis` – Tag oder Zeitraum der Arbeiten (6.3)
- `skontoAktiv`, `skontoProzent`, `skontoTage` – Skonto (6.4); ohne `skontoAktiv` gilt Vorgänger oder Vorgabe
- `skontoAbweichungBestaetigt` – das Skonto darf schlechter sein als zugesagt; sonst `409`
- `vorgaengerId` – Vorgänger-Dokument für die Kette
- `erstelltVonId` – Ersteller
- `rechnungsadresseOverride` – Optionaler Adress-Override

**Response (`AusgangsGeschaeftsDokumentResponseDto`):**
- Alle wesentlichen Felder der Entity + berechnete Felder (`mwstBetrag`, bei Bedarf aus Positionen berechnete Beträge)
- `bearbeitbar` – Flag, ob das Dokument bearbeitet werden darf
- `gebucht`, `storniert`, `digitalAngenommen`, `versandDatum`
- `leistungsdatum`, `leistungsdatumBis` – immer dabei, `null` = nichts eingetragen
- `skontoProzent`, `skontoTage` – `null` = kein Skonto
- `skontoZusage` – was dem Kunden im Vorgang zugesagt ist; nur beim einzelnen Dokument, sonst `null`
- `projektBauvorhaben`, `projektnummer` – Daten des verknüpften Projekts
- `kundennummer`, `kundenName`, `rechnungsadresse` – Kundendaten
- `vorgaengerNummer` – Dokumentnummer des Vorgängers
- `ersatzFuerId`, `ersatzFuerNummer` – am Ersatz-Entwurf: die stornierte Rechnung, die er ersetzt (sonst `null`)
- `ersetztDurchId`, `ersetztDurchNummer` – an der stornierten Rechnung: ihr Ersatz (sonst `null`)
- `erstelltVonName` – Name des Erstellers
