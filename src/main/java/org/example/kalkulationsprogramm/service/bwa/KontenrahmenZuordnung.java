package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;

import java.util.List;
import java.util.Optional;

import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.ABSCHREIBUNG;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.BERATUNG;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.BUERO_TELEFON;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.FAHRZEUG;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.INSTANDHALTUNG_WERKZEUG;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.RAUM;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.REISE;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.SONSTIGES;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.VERSICHERUNG_BEITRAG;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.WERBUNG;
import static org.example.kalkulationsprogramm.domain.BwaKostengruppe.ZINSEN_BANK;

/**
 * Ordnet ein Sachkonto der DATEV-Standardkontenrahmen SKR03/SKR04 einer {@link BwaKostengruppe}
 * zu – oder sagt „nicht speichern“ ({@link Optional#empty()}). Reine Klasse, keine KI, keine
 * Datenbank.
 *
 * <p><b>Gespeichert</b> werden nur Aufwandskonten der laufenden Kosten. <b>Nie</b> gespeichert
 * werden (Datensparsamkeit, Fachregel 3 in {@code docs/stundensatz-rechner-api.md}): Löhne,
 * Gehälter und Sozialabgaben (verraten Einzelverdienste und stecken schon im Lohn-Block),
 * Privatkonten, Erlöse (außer dem Privatanteil, siehe unten), Material/Wareneinsatz, Fremdleistungen,
 * Bestands- und Bilanzkonten,
 * Ertragsteuern (auch Gewerbesteuer), neutrale/periodenfremde Aufwendungen, Forderungsverluste
 * (die deckt der Wagnis-Aufschlag) und kalkulatorische Kosten (sonst doppelt).</p>
 *
 * <p>Nur vierstellige Kontonummern zählen: Fünf- und mehrstellige Nummern sind in der
 * Summen- und Saldenliste Personenkonten (Kunden/Lieferanten). Eine erweiterte
 * Sachkontenlänge (z. B. „43600“) wird deshalb bewusst nicht gelesen.</p>
 *
 * <table>
 *   <caption>Kontenbereiche (von–bis jeweils einschließlich)</caption>
 *   <tr><th>Kostengruppe</th><th>SKR03</th><th>SKR04</th></tr>
 *   <tr><td>RAUM</td><td>4200–4299, 2375 (Grundsteuer)</td><td>6305–6359, 7680 (Grundsteuer)</td></tr>
 *   <tr><td>VERSICHERUNG_BEITRAG</td><td>4360–4399</td><td>6400–6449</td></tr>
 *   <tr><td>FAHRZEUG</td><td>4500–4599, 8921/8924 (Privatanteil, mindert)</td><td>6500–6599, 7685 (Kfz-Steuer), 4645/4639 (Privatanteil, mindert)</td></tr>
 *   <tr><td>WERBUNG</td><td>4600–4659</td><td>6600–6649</td></tr>
 *   <tr><td>REISE</td><td>4660–4699</td><td>6650–6699</td></tr>
 *   <tr><td>INSTANDHALTUNG_WERKZEUG</td><td>4800–4819, 4960–4969, 4980–4989</td><td>6450–6499, 6835–6854</td></tr>
 *   <tr><td>BUERO_TELEFON</td><td>4910–4944, 8922/8918 (Privatanteil, mindert)</td><td>6800–6820, 4646/4638 (Privatanteil, mindert)</td></tr>
 *   <tr><td>BERATUNG</td><td>4950–4959</td><td>6825–6834</td></tr>
 *   <tr><td>ABSCHREIBUNG</td><td>4820–4899</td><td>6200–6299</td></tr>
 *   <tr><td>ZINSEN_BANK</td><td>2100–2149, 4970–4979</td><td>7300–7399, 6855–6859</td></tr>
 *   <tr><td>SONSTIGES</td><td>4300–4319, 4330–4359, 4400–4499, 4700–4779, 4790–4799, 4900–4908, 4945</td>
 *       <td>6300–6302, 6304, 6360–6389, 6700–6779, 6790–6799, 6821, 6860–6879, 7650–7699 (außer 7680/7685)</td></tr>
 * </table>
 *
 * <p><b>Privatanteil (Verwendung von Gegenständen für Zwecke außerhalb des Unternehmens):</b>
 * Diese Erlöskonten werden ausnahmsweise gespeichert und mindern die passende Kostengruppe – sonst
 * zählten Fahrzeug- und Telefonkosten samt privatem Anteil. Ihr Saldo steht im Haben und wird beim
 * Lesen als Soll − Haben negativ ({@link SummenSaldenTextLeser}). Kfz: SKR03 8921 (19 % USt) und
 * 8924 (ohne USt), SKR04 4645 und 4639 → {@code FAHRZEUG}. Telefon: SKR03 8922 (19 % USt) und 8918
 * (ohne USt), SKR04 4646 und 4638 → {@code BUERO_TELEFON}. Quelle der SKR04-Gegenstücke: DATEV-
 * Standardkontenrahmen SKR03/SKR04 (Kontenbezeichnungen „Verwendung von Gegenständen für Zwecke
 * außerhalb des Unternehmens … (Kfz-Nutzung)“ bzw. „(Telefon-Nutzung)“), gegengeprüft mit Haufe
 * („Firmen-Pkw, betriebliche Nutzung bis 50 %“: 8921/4645, 8924/4639) und Infoportal Buchhaltung
 * („Entnahme von sonstigen Leistungen nach § 3 Abs. 9a UStG“: 8922/4646, 8918/4638). Die übrigen
 * Verwendungs-Konten (z. B. SKR03 8920, SKR04 4640 ohne Kfz/Telefon) bleiben draußen – sie lassen
 * sich keiner Kostengruppe sicher zuordnen. Dass eine Gruppe dadurch nicht unter 0 fällt, regelt
 * der Stundensatz-Rechner ({@code BwaGemeinkostenQuelle}).</p>
 *
 * <p>Alles andere (u. a. SKR03 4000–4199, 4320–4329, 4780–4789, 4909, 4946–4949, 4990–4999, Klassen
 * 0, 1, 3, 8, 9; SKR04 5000–6199, 6303, 6390–6399, 6780–6789, 6822–6824, 6880–6999, 7000–7649,
 * 7700 ff.) wird nicht gespeichert.</p>
 */
public final class KontenrahmenZuordnung {

    private record Bereich(int von, int bis, BwaKostengruppe gruppe) {
        boolean enthaelt(int konto) {
            return konto >= von && konto <= bis;
        }
    }

    /** Reihenfolge zählt: Einzelkonten und engere Ausnahmen stehen vor den breiten Bereichen. */
    private static final List<Bereich> SKR03 = List.of(
            new Bereich(2100, 2149, ZINSEN_BANK),
            new Bereich(2375, 2375, RAUM),
            new Bereich(4200, 4299, RAUM),
            new Bereich(4300, 4319, SONSTIGES),
            new Bereich(4330, 4359, SONSTIGES),
            new Bereich(4360, 4399, VERSICHERUNG_BEITRAG),
            new Bereich(4400, 4499, SONSTIGES),
            new Bereich(4500, 4599, FAHRZEUG),
            new Bereich(4600, 4659, WERBUNG),
            new Bereich(4660, 4699, REISE),
            new Bereich(4700, 4779, SONSTIGES),
            new Bereich(4790, 4799, SONSTIGES),
            new Bereich(4800, 4819, INSTANDHALTUNG_WERKZEUG),
            new Bereich(4820, 4899, ABSCHREIBUNG),
            new Bereich(4900, 4908, SONSTIGES),
            new Bereich(4910, 4944, BUERO_TELEFON),
            new Bereich(4945, 4945, SONSTIGES),
            new Bereich(4950, 4959, BERATUNG),
            new Bereich(4960, 4969, INSTANDHALTUNG_WERKZEUG),
            new Bereich(4970, 4979, ZINSEN_BANK),
            new Bereich(4980, 4989, INSTANDHALTUNG_WERKZEUG),
            // Privatanteil (Haben-Saldo, mindert die Gruppe)
            new Bereich(8918, 8918, BUERO_TELEFON),
            new Bereich(8921, 8921, FAHRZEUG),
            new Bereich(8922, 8922, BUERO_TELEFON),
            new Bereich(8924, 8924, FAHRZEUG));

    private static final List<Bereich> SKR04 = List.of(
            // Privatanteil (Haben-Saldo, mindert die Gruppe)
            new Bereich(4638, 4638, BUERO_TELEFON),
            new Bereich(4639, 4639, FAHRZEUG),
            new Bereich(4645, 4645, FAHRZEUG),
            new Bereich(4646, 4646, BUERO_TELEFON),
            new Bereich(6200, 6299, ABSCHREIBUNG),
            new Bereich(6300, 6302, SONSTIGES),
            new Bereich(6304, 6304, SONSTIGES),
            new Bereich(6305, 6359, RAUM),
            new Bereich(6360, 6389, SONSTIGES),
            new Bereich(6400, 6449, VERSICHERUNG_BEITRAG),
            new Bereich(6450, 6499, INSTANDHALTUNG_WERKZEUG),
            new Bereich(6500, 6599, FAHRZEUG),
            new Bereich(6600, 6649, WERBUNG),
            new Bereich(6650, 6699, REISE),
            new Bereich(6700, 6779, SONSTIGES),
            new Bereich(6790, 6799, SONSTIGES),
            new Bereich(6800, 6820, BUERO_TELEFON),
            new Bereich(6821, 6821, SONSTIGES),
            new Bereich(6825, 6834, BERATUNG),
            new Bereich(6835, 6854, INSTANDHALTUNG_WERKZEUG),
            new Bereich(6855, 6859, ZINSEN_BANK),
            new Bereich(6860, 6879, SONSTIGES),
            new Bereich(7300, 7399, ZINSEN_BANK),
            new Bereich(7680, 7680, RAUM),
            new Bereich(7685, 7685, FAHRZEUG),
            new Bereich(7650, 7699, SONSTIGES));

    private KontenrahmenZuordnung() {
    }

    /**
     * @param konto       Kontonummer wie in der BWA, z. B. "4360"
     * @param kontenrahmen SKR03 oder SKR04; ohne bekannten Kontenrahmen wird nichts zugeordnet
     * @return die Kostengruppe, oder leer = Zeile nicht speichern
     */
    public static Optional<BwaKostengruppe> kostengruppe(String konto, BwaKontenrahmen kontenrahmen) {
        Integer nummer = vierstellig(konto);
        if (nummer == null || kontenrahmen == null) {
            return Optional.empty();
        }
        List<Bereich> bereiche = switch (kontenrahmen) {
            case SKR03 -> SKR03;
            case SKR04 -> SKR04;
            case UNBEKANNT -> List.of();
        };
        for (Bereich bereich : bereiche) {
            if (bereich.enthaelt(nummer)) {
                return Optional.of(bereich.gruppe());
            }
        }
        return Optional.empty();
    }

    /** Genau vier Ziffern (Leerraum außen erlaubt), sonst {@code null}. */
    private static Integer vierstellig(String konto) {
        if (konto == null) {
            return null;
        }
        String bereinigt = konto.strip();
        if (bereinigt.length() != 4) {
            return null;
        }
        for (int i = 0; i < 4; i++) {
            if (bereinigt.charAt(i) < '0' || bereinigt.charAt(i) > '9') {
                return null;
            }
        }
        return Integer.parseInt(bereinigt);
    }
}
