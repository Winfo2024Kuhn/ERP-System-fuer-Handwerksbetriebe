import type { BelegKategorie } from '../../types';

// Diese Klartext-Tabelle entspricht der Stammdaten-Tabelle in
// ZahlungsartMapper.java. KI-Codes werden dort zuerst in diese Werte übersetzt.
const REGELN: Record<string, { kategorie: BelegKategorie; bezahlt: boolean }> = {
    Bar: { kategorie: 'KASSE_AUSGABE', bezahlt: true },
    'EC-Karte': { kategorie: 'BANK', bezahlt: true },
    Überweisung: { kategorie: 'BANK', bezahlt: false },
    Lastschrift: { kategorie: 'BANK', bezahlt: false },
    Kreditkarte: { kategorie: 'KREDITKARTE', bezahlt: true },
    PayPal: { kategorie: 'BANK', bezahlt: true },
    'Online-Zahlung': { kategorie: 'BANK', bezahlt: true },
    Scheck: { kategorie: 'BANK', bezahlt: false },
    Rechnung: { kategorie: 'SONSTIGER_BELEG', bezahlt: false },
    'Privat bezahlt': { kategorie: 'SONSTIGER_BELEG', bezahlt: true },
};

function regel(zahlungsart: string | null | undefined) {
    return zahlungsart ? REGELN[zahlungsart.trim()] : undefined;
}

/** "Wo gezahlt" aus der Zahlungsart, bar immer als Ausgabe (Einnahmen behalten ihre Kategorie). null = keine Ableitung moeglich. */
export function kategorieAusZahlungsart(zahlungsart: string | null | undefined): BelegKategorie | null {
    return regel(zahlungsart)?.kategorie ?? null;
}

/** true, wenn diese Zahlungsart automatisch als bezahlt gilt. */
export function giltAlsBezahlt(zahlungsart: string | null | undefined): boolean {
    return regel(zahlungsart)?.bezahlt === true;
}

/** Angebot, Auftragsbestätigung, Lieferschein und Zeugnis bezahlt niemand. */
const NICHT_BEZAHLBAR = ['ANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'LIEFERSCHEIN', 'WERKSTOFFZEUGNIS'];

/** false bei Arten, die nie „bezahlt“ sein können. Unbekannte Arten zählen als bezahlbar (Kassenbon). */
export function istBezahlbar(dokumentTyp: string | null | undefined): boolean {
    return !dokumentTyp || !NICHT_BEZAHLBAR.includes(dokumentTyp);
}
