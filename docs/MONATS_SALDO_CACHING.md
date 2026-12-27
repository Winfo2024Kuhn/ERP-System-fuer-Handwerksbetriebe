# Monats-Saldo-Caching – Performance-Optimierung für Zeitkonto-Salden

> **Stand:** Oktober 2026

## Übersicht

Dieses Dokument beschreibt das Monats-Saldo-Caching-System, das die Performance bei der Abfrage monatlicher Zeitkonto-Salden optimiert. Der Cache speichert berechnete Saldenwerte für vergangene Monate und wird automatisch bei Datenänderungen invalidiert.

Seit dem Monatsabschluss hat die Tabelle `monats_saldo` eine zweite Aufgabe: Ein **abgeschlossener** (festgeschriebener) Monat bewahrt den vom Büro geprüften Stand. Er wird nicht mehr neu berechnet und ist Grundlage für den DATEV-Export (siehe `docs/benutzer/monatsabschluss.md` und `docs/benutzer/datev-lodas-export.md`).

---

## 1. Zweck

### 1.1 Problem

Die Berechnung monatlicher Zeitkonto-Salden erfordert die Aggregation mehrerer Datenquellen:
- Zeitbuchungen (Ist-Stunden)
- Zeitkonto-Versionen (Soll-Stunden je Wochentag, zeitlich versioniert)
- Abwesenheiten (Urlaub, Krankheit, Fortbildung; Zeitausgleich schreibt nichts gut, siehe 3.3)
- Phasen einer Langzeitkrankmeldung (Wiedereingliederung senkt das Soll)
- Feiertage
- Korrekturen

Bei historischen Monaten ändert sich das Ergebnis selten, die Berechnung ist aber aufwändig.

### 1.2 Lösung

Ein **Performance-Cache** speichert berechnete Saldenwerte für vergangene Monate. Aktuelle und zukünftige Monate werden immer live berechnet. Abgeschlossene Monate werden immer aus der Tabelle gelesen.

> ⚠️ **Wichtig:** Für **offene** Monate ist der MonatsSaldo ein reiner Performance-Cache, **kein rechtlich bindendes Dokument**. Die Quelle der Wahrheit sind die Originaldaten (Zeitbuchungen, Abwesenheiten, Korrekturen) mit ihrem Audit-Trail. Für **abgeschlossene** Monate hält der Eintrag den geprüften Monatsstand fest; geändert werden kann er nur, indem der Monat wieder geöffnet wird.

---

## 2. Entity `MonatsSaldo`

### 2.1 Felder

| Feld | Typ | Beschreibung |
|---|---|---|
| `id` | `Long` | Primärschlüssel |
| `version` | `Long` | Optimistische Sperre (`@Version`); wird auch bei jeder Invalidierung erhöht |
| `mitarbeiter` | `Mitarbeiter` (FK) | Zugehöriger Mitarbeiter |
| `jahr` | `Integer` | Jahr (z.B. 2026) |
| `monat` | `Integer` | Monat (1–12) |
| `istStunden` | `BigDecimal` | Tatsächlich geleistete Stunden (aus Zeitbuchungen, ohne PAUSE) |
| `sollStunden` | `BigDecimal` | Soll-Stunden (aus den Zeitkonto-Versionen, siehe 3.2) |
| `abwesenheitsStunden` | `BigDecimal` | Ist-Gutschrift durch Abwesenheit (Urlaub, Krankheit, Fortbildung) – **ohne Zeitausgleich** (seit 12/2026; ältere abgeschlossene Monate enthalten ihn noch, siehe 3.3) |
| `urlaubStunden`, `krankheitStunden`, `fortbildungStunden`, `zeitausgleichStunden`, `krankengeldStunden`, `wiedereingliederungStunden` | `BigDecimal` (nullable) | Aufteilung der Abwesenheit; wird **nur beim Abschluss** gespeichert. `null` bei Abschlüssen vor Einführung der Aufteilung |
| `feiertagsStunden` | `BigDecimal` | Bezahlte Feiertags-Stunden (50 % für halbe Feiertage) |
| `korrekturStunden` | `BigDecimal` | Manuelle Stunden-Korrekturen (aus ZeitkontoKorrektur) |
| `gueltig` | `Boolean` | Cache-Gültigkeitsflag |
| `berechnetAm` | `LocalDateTime` | Zeitpunkt der letzten Berechnung |
| `festgeschrieben` | `Boolean` | Monat abgeschlossen (Monatsabschluss) |
| `festgeschriebenAm` | `LocalDateTime` | Zeitpunkt des Abschlusses |
| `festgeschriebenVon` | `Mitarbeiter` (FK) | Wer abgeschlossen hat |

### 2.2 Unique Constraint

`uk_monats_saldo_mitarbeiter_jahr_monat` auf `(mitarbeiter_id, jahr, monat)` – Pro Mitarbeiter und Monat existiert maximal ein Saldo-Eintrag.

### 2.3 Berechnete Methoden

```java
BigDecimal getGesamtIst()
    // = istStunden + abwesenheitsStunden + feiertagsStunden + korrekturStunden

BigDecimal getDifferenz()
    // = getGesamtIst() - sollStunden
```

---

## 3. Komponenten der Saldo-Berechnung

### 3.1 Ist-Stunden

- Quelle: `Zeitbuchung`-Entity (Startzeit im Monat)
- Berechnung: Summe aller `anzahlInStunden` für den Monat
- Ausnahmen: PAUSE-Buchungen und noch laufende Buchungen (`anzahlInStunden = null`) werden **nicht** gezählt

### 3.2 Soll-Stunden

- Quelle: `ZeitkontoVersion` des Mitarbeiters – für jeden Tag gilt die an diesem Tag gültige Version mit ihren Stunden je Wochentag
- Berechnung: `ZeitkontoService.berechneSollstundenFuerMonat()` → `TagesSollService.periodenSollSumme()`
- Feiertag auf einem Arbeitstag: Soll bleibt voll (bezahlter Arbeitstag) – auch am halben Feiertag; dort wird nur die Hälfte gutgeschrieben (siehe 3.4)
- Läuft eine Wiedereingliederung (Langzeitkrankmeldung), ersetzen deren Stunden pro Tag das Tages-Soll (höchstens bis zum Zeitkonto-Soll)

### 3.3 Abwesenheits-Stunden

- Quelle: `Abwesenheit`-Entity (`AbwesenheitRepository.sumIstGutschriftStunden`)
- Typen: Urlaub, Krankheit, Fortbildung. **Zeitausgleich zählt nicht ins Ist** (seit 12/2026): Er baut Überstunden ab, der Tag geht mit −Soll ins Plus/Minus. Vorher wurde er wie gearbeitet gutgeschrieben und baute nie etwas ab, obwohl `AbwesenheitService` vorher prüft, ob genug Überstunden da sind. Dieselbe Regel gilt im Kalender (`service/kalender/KalenderTage`, Tages-Ist), in der Handy-App (`HandyGesamtsaldo`, anteiliger Monat) und im Mitarbeiter-Bericht.
- Die Regel steht an einer Stelle: `AbwesenheitsTyp.zaehltInsIst()`. Offene, schon gecachte Monate setzt die Migration `V455__monats_saldo_zeitausgleich_neu_rechnen.sql` auf `gueltig = false`, damit sie neu gerechnet werden.
- Abgeschlossene Monate von vorher bleiben unverändert (sie werden nie neu gerechnet, siehe 4.). Enthält ein solcher Monat Zeitausgleich, ergeben die Tage im Kalender dort nicht mehr die eingefrorene Monatssumme (der Kalender rechnet nach der neuen Regel). Soll der Kontostand angepasst werden, geht das über eine Korrekturbuchung im Zeitkonto, nicht durch Ändern des Abschlusses. In der Monatsübersicht steht der Zeitausgleich solcher Monate unter „Sonstige“. Der DATEV-Export liest Stände beider Arten und nutzt dafür `MonatsSaldo.zeitausgleichAusserhalbAbwesenheit()`: Ergibt die gespeicherte Aufteilung inklusive Zeitausgleich genau `abwesenheitsStunden`, ist es ein alter Stand (0), sonst der ganze Zeitausgleich.
- Berechnung: Summe der Stunden aller gebuchten Abwesenheiten im Monat. Abwesenheiten entstehen beim Genehmigen eines Antrags oder durch manuelles Buchen am PC; ein stornierter Antrag löscht seine Abwesenheiten wieder. Eine Langzeitkrankmeldung legt fehlende Krankheitstage bis heute selbst an (`KrankheitstageEintragen`, nie in abgeschlossenen Monaten) und ordnet Krankheitstage ihren Phasen (Krankengeld, Wiedereingliederung) zu: neu gebuchte sofort, vorhandene beim Speichern der Meldung (`KrankheitstagZuordnung`). Tage von früher holt die Migration V480 einmalig nach; gespeicherte Abschlüsse ändert sie nicht.
- Beim Abschluss wird die Summe zusätzlich nach Urlaub, Krankheit, Fortbildung, Zeitausgleich, Krankengeld und Wiedereingliederung aufgeteilt gespeichert (`sichereAbwesenheitsDetails`). Die Aufteilung **ohne Zeitausgleich** muss die Summe ergeben, sonst wird der Abschluss mit `409` abgelehnt; der Zeitausgleich steht nur in `zeitausgleichStunden` (für DATEV als eigene Lohnart).

### 3.4 Feiertags-Stunden

- Quelle: `TagesSollService.feiertagsGutschriftSumme()` mit den Feiertagen aus `FeiertagService` – **nur Bayern** (`"BY"`, fest im Code)
- Bezahlte Stunden für Feiertage, die auf Arbeitstage (Tages-Soll > 0) fallen
- Halbe Feiertage: 50 % der Tagesstunden
- Das Soll bleibt an jedem Feiertag stehen, gemindert wird nur über die Gutschrift. Am halben Feiertag (8-h-Tag) heißt das: Soll 8 h, Gutschrift 4 h, also 4 h zu arbeiten. Wer 4 h arbeitet, steht bei 0 (Fachentscheidung 12.10.2026; vorher wurden Soll und Gutschrift halbiert, der halbe Feiertag wirkte wie ein ganzer). Umgesetzt in `TagesSollService`.
- Halbe Feiertage lassen sich im Programm noch nicht pflegen (nur direkt in der Datenbank, `feiertag.halb_tag`).

### 3.5 Korrektur-Stunden

- Quelle: `ZeitkontoKorrektur`-Entity
- Nur Korrekturen vom Typ `STUNDEN` (nicht `URLAUB`), nicht storniert, mit Datum im Monat
- Manuelle Anpassungen (positiv oder negativ)
- Jede Korrektur hat einen eigenen Audit-Trail (`ZeitkontoKorrekturAudit`)

---

## 4. Caching-Strategie

### 4.1 Entscheidungslogik

```
Abfrage: getOrBerechne(mitarbeiterId, jahr, monat)
    │
    ├── Mitarbeiter sperren (PESSIMISTIC_WRITE), Saldo-Zeile sperren
    │
    ├── Monat abgeschlossen (festgeschrieben = true)?
    │    └── JA → Gespeicherten Stand zurückgeben 🔒
    │
    ├── Aktueller oder zukünftiger Monat?
    │    └── JA → Immer live berechnen (kein Cache)
    │
    └── Vergangener Monat?
         │
         ├── Cache vorhanden + gueltig = true?
         │    └── JA → Cache verwenden ✅
         │
         └── Cache fehlt oder gueltig = false?
              └── Neuberechnung, Ergebnis speichern ♻️
```

Daneben gibt es `berechneOhneSpeichern()` – eine schreibfreie Vorschau (abgeschlossene Monate kommen aus der Tabelle, alle anderen werden live berechnet). Sie wird z. B. bei der Vorschau eines Zeitkonto-Wechsels und im Kalender am PC genutzt.

### 4.2 Übersicht

| Zeitraum | Caching-Verhalten |
|---|---|
| **Abgeschlossener Monat** | 🔒 Festgehaltener Stand, nie neu berechnet |
| **Aktueller Monat** | ❌ Immer live berechnen |
| **Zukünftiger Monat** | ❌ Immer live berechnen |
| **Vergangener Monat + Cache gültig** | ✅ Cache verwenden |
| **Vergangener Monat + Cache ungültig** | ♻️ Neuberechnung + Cache aktualisieren |
| **Vergangener Monat + kein Cache** | ♻️ Erstberechnung + Cache speichern |

### 4.3 Wer liest den Cache?

- `ZeiterfassungSaldoService` (mit `HandyGesamtsaldo`) – Saldo für die Mobile-App (`GET /api/zeiterfassung/saldo/{token}`)
- `MonatsabschlussUebersichtService` – Monatsübersicht im Monatsabschluss
- `GesamtsaldoRechner.berechneGesamtsaldo()` – Gesamtsaldo bis zu einem Stichtag (ab Eintrittsdatum bzw. erster Buchung; angebrochene erste/letzte Monate werden live gerechnet, außer sie sind festgeschrieben; Geschäftsführer → 0). Liest den Cache nur, schreibt nie hinein. Aufrufer: `AbwesenheitService` (aktueller Saldo), Steuerberater-Bericht, Mitarbeiter-Bericht (`MitarbeiterBerichtStundenkonto`).
- `MonatsSaldoWarmupService` – Vorberechnung beim Start

---

## 5. Invalidierung

### 5.1 Prinzip

Wenn sich Quelldaten ändern, wird der zugehörige Cache als ungültig markiert (`gueltig = false`, `version + 1`). Die Neuberechnung erfolgt erst bei der nächsten Abfrage (**Lazy Invalidation**).

**Abgeschlossene Monate werden nie invalidiert** – die Update-Abfragen in `MonatsSaldoRepository` schließen `festgeschrieben = true` aus. Zusätzlich lehnen das Ändern/Stornieren von Zeitbuchungen am PC und das Buchen/Löschen von Abwesenheiten in einem abgeschlossenen Monat mit `409` ab, ebenso das Verschieben einer Zeitbuchung dorthin (bei Zeitbuchungen „Dieser Monat ist schon abgeschlossen. Setz zuerst den Monatsabschluss zurück.“).

### 5.2 Invalidierungs-Trigger

| Änderung | Wo | Invalidierte Einträge |
|---|---|---|
| Zeitbuchung am Handy gestartet / gestoppt / Pause / Nachtrag | `HandyAnstechen`, `HandyBuchungBeenden` (über `StempelService`) | Monat der Buchung (Startzeit) |
| Zeitbuchung automatisch beendet | `ZeitbuchungAutoStopService` | Monat der Buchung |
| Zeitbuchung am PC erstellt / geändert / storniert | `ZeitbuchungBearbeitung` (über `ZeitbuchungController`) | Monat der Buchung; beim Verschieben in einen anderen Monat beide |
| Abwesenheit manuell gebucht / gelöscht | `AbwesenheitService` | Monat der Abwesenheit |
| Urlaubsantrag genehmigt / storniert | `UrlaubsantragService` | Alle Monate von–bis |
| Langzeitkrankmeldung angelegt / geändert / beendet / wieder geöffnet / abgebrochen, Phase geändert | `LangzeitkrankmeldungService` | Alle Monate von Beginn bis heute, auch wenn die Meldung früher endet (eine entfallene Wiedereingliederung ändert dort das Soll); weiter bis zum Ende bzw. zum letzten neu zugeordneten Krankheitstag |
| Stündlicher Lauf trägt Krankheitstage ein oder rechnet sie nach | `KrankheitstageEintragen` | Monate der geänderten Tage; abgeschlossene Monate lässt er aus |
| Urlaub wird Krankheit (Attest bestätigt) | `UrlaubBeiKrankheit` | Monate der umgewandelten Tage; liegt einer in einem abgeschlossenen Monat, wird abgelehnt |
| ZeitkontoKorrektur erstellt / geändert / storniert | `ZeitkontoKorrekturService` | Monat der Korrektur |
| Neue Arbeitszeit (Zeitkonto-Version) / Zeitkonto ausgeschaltet | `ZeitkontoService` | Alle nicht abgeschlossenen Monate des Mitarbeiters |
| Monat wieder geöffnet | `MonatsabschlussService.oeffnen()` | Dieser Monat (sofort neu berechnet) |

Eine neue Zeitkonto-Version darf nicht in einem bereits abgeschlossenen Monat beginnen (`ZeitkontoService.pruefeOffeneMonate`).

### 5.3 Invalidierungs-Methoden

| Methode | Beschreibung |
|---|---|
| `invalidiereMonat(mitarbeiterId, jahr, monat)` | Einzelnen Monat invalidieren |
| `invalidiereJahr(mitarbeiterId, jahr)` | Gesamtes Jahr invalidieren (derzeit ohne Aufrufer) |
| `invalidiereAlle(mitarbeiterId)` | Alle Einträge des Mitarbeiters invalidieren |
| `invalidiereFuerDatum(mitarbeiterId, datum)` | Monat basierend auf einem Datum invalidieren |
| `invalidiereFuerDateTime(mitarbeiterId, dateTime)` | Monat basierend auf einem DateTime invalidieren |

Alle Methoden sperren vorher den Mitarbeiter (`MonatsSaldoSperre`, dieselbe Sperre wie beim Abschluss). `ZeitkontoService` ruft direkt `MonatsSaldoRepository.invalidiereAlle()` auf.

### 5.4 Transaktions-Handling

- `getOrBerechne()` läuft in einer **eigenen `REQUIRES_NEW`-Transaktion** und darf nicht aufgerufen werden, während der Aufrufer schon die Mitarbeitersperre hält.
- `ladeOderBerechne()` ist dieselbe Logik wie `getOrBerechne()`, aber in der Transaktion des Aufrufers (nur für `MonatsabschlussService.status()`, damit der Status keine zweite Verbindung belegt).
- `saveMonatsSaldoCache()` und `berechneUndSpeichere()` laufen **in der Transaktion des Aufrufers** und sperren Mitarbeiter und Saldo-Zeile (`PESSIMISTIC_WRITE`, über `MonatsSaldoSperre`). So werden das erste Anlegen eines Eintrags und ein gleichzeitiger Monatsabschluss serialisiert; ein bereits abgeschlossener Monat wird nie überschrieben.
- Monatsabschluss und Wiedereröffnung rechnen und speichern unter derselben Mitarbeitersperre (ohne `REQUIRES_NEW`).

---

## 6. Warmup (`MonatsSaldoWarmupService`)

### 6.1 Zweck

Der Warmup-Service füllt den Cache beim Anwendungsstart vor, damit die ersten Abfragen nicht alle Saldenwerte live berechnen müssen. Er läuft im `ApplicationReadyEvent`-Listener (ohne `@Async`) und kann zusätzlich über `POST /api/zeitverwaltung/saldo-cache/warmup` angestoßen werden (nur Admin).

### 6.2 Ablauf

```
Anwendungsstart (ApplicationReadyEvent)
    │
    ▼
MonatsSaldoWarmupService.warmupCache()
    │
    ├── Alle aktiven Mitarbeiter laden
    │    └── nur Art MENSCH mit fuehrtZeitkonto = true
    │
    ├── Pro Mitarbeiter:
    │    ├── Start-Monat: erste Zeitbuchung, sonst Eintrittsdatum (ohne beides: nichts tun)
    │    ├── Bis zum Vormonat iterieren
    │    ├── Abgeschlossene oder gültige Einträge überspringen
    │    └── Fehlende/ungültige Einträge über getOrBerechne() berechnen + speichern
    │
    ▼
Cache aufgewärmt ✅
    └── Log: "MonatsSaldo-Cache Warmup abgeschlossen: X Mitarbeiter, Y Monate berechnet, Z übersprungen, Dauer: N ms"
```

Fehler bei einem Mitarbeiter werden geloggt und brechen den Warmup für die anderen nicht ab.

### 6.3 Performance-Logging

Der Warmup-Service protokolliert:
- Anzahl aktiver Mitarbeiter
- Anzahl berechneter und übersprungener Monate
- Gesamtdauer in Millisekunden

---

## 7. Saldo-Berechnung im Detail

### 7.1 Methode `MonatsSaldoBerechnung.berechne()`

Die Rechnung liegt allein in `MonatsSaldoBerechnung` (liest nur, speichert nichts). Cache (`MonatsSaldoService`), Gesamtsaldo (`GesamtsaldoRechner`, für angebrochene Monate `istImZeitraum()` + `TagesSollService.periodenSollSumme()`) und Monatsabschluss (`MonatsabschlussService`) nutzen sie gemeinsam.

```
Input: mitarbeiterId, jahr, monat

1. Ist-Stunden berechnen:
   → Summe(Zeitbuchung.anzahlInStunden) WHERE startZeit im Monat, PAUSE und offene Buchungen ausgenommen

2. Soll-Stunden berechnen:
   → ZeitkontoService.berechneSollstundenFuerMonat()
   → je Tag: Stunden der gültigen Zeitkonto-Version für den Wochentag
     (Wiedereingliederung ersetzt das Tages-Soll; Feiertage – auch halbe – lassen das Soll voll stehen)

3. Abwesenheits-Stunden berechnen:
   → Summe(Abwesenheit.stunden) im Monat, ohne Zeitausgleich

4. Feiertags-Stunden berechnen:
   → TagesSollService.feiertagsGutschriftSumme(mitarbeiterId, erster, letzter Tag)
   → Nur Feiertage (Bayern) auf Arbeitstagen
   → 50% für halbe Feiertage

5. Korrektur-Stunden berechnen:
   → Summe(ZeitkontoKorrektur.stunden) WHERE datum im Monat, Typ STUNDEN, nicht storniert

6. MonatsSaldo erstellen (transient):
   → gueltig = true
   → berechnetAm = jetzt

Output: MonatsSaldo
```

### 7.2 Gesamt-Ist und Differenz

```
Gesamt-Ist = Ist-Stunden + Abwesenheits-Stunden + Feiertags-Stunden + Korrektur-Stunden
Differenz  = Gesamt-Ist − Soll-Stunden
```

**Interpretation der Differenz:**
- Differenz > 0 → **Überstunden** (mehr geleistet als erforderlich)
- Differenz = 0 → **Soll erfüllt** (exakt)
- Differenz < 0 → **Minusstunden** (weniger geleistet als erforderlich)

---

## 8. Monatsabschluss (Festschreiben)

Alle Methoden liegen in `MonatsabschlussService` (Controller `MonatsabschlussController`, Sammelabschluss `MonatsabschlussSammelService`). Sie sperren den Mitarbeiter über dieselbe `MonatsSaldoSperre` wie Cache-Schreiben und Invalidierung und schreiben den frisch gerechneten Stand über `MonatsSaldoService.berechneUndSpeichere()`.

| Methode | Wirkung |
|---|---|
| `abschliessen()` / `abschliessenOhneVerlauf()` | Nur vergangene Monate. Abgelehnt (`409`) für System-Mitarbeiter, Geschäftsführer, Mitarbeiter ohne Zeiterfassung und bereits abgeschlossene Monate. Rechnet frisch, speichert die Abwesenheits-Aufteilung, setzt `festgeschrieben`, `festgeschriebenAm`, `festgeschriebenVon` und schreibt `MonatsabschlussAudit` (`ABSCHLIESSEN`). |
| `oeffnen()` | Hebt den Abschluss auf, setzt `gueltig = false`, rechnet sofort neu und schreibt `MonatsabschlussAudit` (`OEFFNEN`). |
| `status()` | Monatsstand inkl. Verlauf (Abschlüsse/Wiedereröffnungen). |

Abschließen und Wiederöffnen dürfen nur Admins, deren Benutzer mit einem aktiven Mitarbeiter verknüpft ist (`MonatsabschlussBerechtigungService`); das frühere Abteilungsrecht gibt es seit V482 nicht mehr. Der Sammelabschluss für bis zu 500 Mitarbeiter läuft über `MonatsabschlussSammelService` (eine Transaktion je Mitarbeiter).

---

## 9. Entitäten-Übersicht

| Entity / Service | Zweck |
|---|---|
| `MonatsSaldo` | Cache-Entity für berechnete Monatssalden und festgehaltene Monatsstände |
| `MonatsSaldoService` | Cache lesen (`getOrBerechne`, `berechneOhneSpeichern`, `isMonatFestgeschrieben`), speichern und invalidieren |
| `MonatsSaldoBerechnung` | Rechnung eines Monats bzw. Zeitraums aus den Quelldaten (liest nur) |
| `MonatsSaldoSperre` | Gemeinsame Sperre je Mitarbeiter (`PESSIMISTIC_WRITE`) und gesperrtes Lesen der Saldo-Zeile |
| `GesamtsaldoRechner` | Stand des Stundenkontos an einem Stichtag |
| `MonatsabschlussService` | Abschließen, Wiederöffnen, Status mit Verlauf, Abwesenheits-Aufteilung beim Abschluss |
| `MonatsSaldoWarmupService` | Vorberechnung beim Anwendungsstart |
| `MonatsSaldoRepository` | Datenbankzugriff mit Invalidierungs-Methoden (ohne abgeschlossene Monate) |
| `TagesSollService` | Tages-Soll, Feiertagsgutschrift, Wiedereingliederung |
| `MonatsabschlussAudit` | Verlauf von Abschluss und Wiedereröffnung |
| `MonatsabschlussSammelService` / `MonatsabschlussUebersichtService` | Sammelabschluss und Monatsübersicht |
