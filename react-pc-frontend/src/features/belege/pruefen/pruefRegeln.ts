import { fragtNachZahlung, giltAlsBezahlt, istBezahlbar } from '../../../components/kasse/zahlungsartRegeln';
import { heuteIso } from '../../../lib/datum';
import type { Beleg, BelegUebernahme } from '../../../types';
import { hatFesteKategorie } from './kassenWirkung';

/** Reine Regeln des Prüf-Fensters: Art des Belegs, Zahlungsstand im Request, Meldung nach dem Speichern. */

const BELEGARTEN = [
    { value: 'RECHNUNG', label: 'Rechnung' },
    { value: 'GUTSCHRIFT', label: 'Gutschrift' },
    { value: 'LIEFERSCHEIN', label: 'Lieferschein' },
    { value: 'ANGEBOT', label: 'Angebot' },
    { value: 'AUFTRAGSBESTAETIGUNG', label: 'Auftragsbestätigung' },
    { value: 'SONSTIG', label: 'Kassenbon oder Sonstiges' },
];
/** Nur wählbar, wenn die KI es erkannt hat. Der Server nimmt diese Art nicht als Änderung an. */
const ZEUGNIS = { value: 'WERKSTOFFZEUGNIS', label: 'Werkstoffzeugnis' };

/** Auswahlwert zur erkannten Art. Nicht erkannt oder unbekannt gilt als „Kassenbon oder Sonstiges“. */
export function belegartVon(dokumentTyp: string | null | undefined): string {
    return [...BELEGARTEN, ZEUGNIS].some(o => o.value === dokumentTyp) ? dokumentTyp! : 'SONSTIG';
}

/** Auswahlliste; ein erkanntes Werkstoffzeugnis bleibt als eigene Zeile sichtbar. */
export function belegartOptionen(erkannt: string | null | undefined): { value: string; label: string }[] {
    return erkannt === ZEUGNIS.value ? [...BELEGARTEN, ZEUGNIS] : BELEGARTEN;
}

/** `dokumentTyp` für den Request: nur gesetzt, wenn der Nutzer etwas anderes als das Erkannte gewählt hat. */
export function geaenderteBelegart(gewaehlt: string | null, erkannt: string | null | undefined): string | undefined {
    return gewaehlt !== null && gewaehlt !== belegartVon(erkannt) ? gewaehlt : undefined;
}

/** KEINE: nichts zu bezahlen. SOFORT: gilt durch die Zahlungsart als bezahlt. FRAGE: „Ist die Rechnung schon bezahlt?“ */
export type ZahlungsRegel = 'KEINE' | 'SOFORT' | 'FRAGE';

/**
 * Was das Fenster über die Zahlung wissen muss. Mit Lieferant wird aus „Kassenbon oder Sonstiges“ eine Rechnung
 * (so auch im Server, `KettenStand.art`). Privates und Umbuchungen haben keine Rechnung, die man bezahlt.
 */
export function zahlungsRegel(beleg: Beleg, belegart: string, zahlungsart: string, lieferantId: number | null): ZahlungsRegel {
    if (hatFesteKategorie(beleg)) return 'KEINE';
    const art = belegart === 'SONSTIG' && lieferantId ? 'RECHNUNG' : belegart;
    if (fragtNachZahlung(zahlungsart, art)) return 'FRAGE';
    return giltAlsBezahlt(zahlungsart) && istBezahlbar(art) ? 'SOFORT' : 'KEINE';
}

export interface Zahlungswahl {
    bezahlt: boolean;
    bezahltAm: string;
}

/** Zahlungsstand für den Request: genau das, was im Fenster steht. Sofort Bezahltes zählt am Belegdatum. */
export function zahlungsFelder(regel: ZahlungsRegel, wahl: Zahlungswahl, belegDatum: string): { zahlungsstatus?: 'BEZAHLT' | 'OFFEN'; bezahltAm?: string | null } {
    if (regel === 'KEINE') return {};
    if (regel === 'SOFORT') return { zahlungsstatus: 'BEZAHLT', bezahltAm: belegDatum || heuteIso() };
    return wahl.bezahlt ? { zahlungsstatus: 'BEZAHLT', bezahltAm: wahl.bezahltAm } : { zahlungsstatus: 'OFFEN', bezahltAm: null };
}

const MELDUNGEN: Record<BelegUebernahme, { art: 'success' | 'warning'; text: string }> = {
    OFFENE_POSTEN: { art: 'success', text: 'Beleg gespeichert. Die Rechnung steht jetzt in Offene Posten.' },
    BESTELLUNGEN: { art: 'success', text: 'Beleg gespeichert. Du findest ihn jetzt in Bestellungen.' },
    SCHON_VORHANDEN: { art: 'warning', text: 'Beleg gespeichert. Diese Rechnung gibt es bei dem Lieferanten schon, sie wurde nicht noch einmal angelegt.' },
    UNVERAENDERT: { art: 'warning', text: 'Beleg gespeichert. Die Rechnung ist schon genehmigt oder bezahlt. Betrag, Datum und Nummer bleiben dort, wie sie sind.' },
};

/** Toast nach dem Speichern, abgeleitet aus `uebernahme` in der Antwort des Servers und dem gesendeten Zahlungsstand. */
export function uebernahmeMeldung(uebernahme: BelegUebernahme | null | undefined, bezahlt: boolean): { art: 'success' | 'warning'; text: string } {
    const meldung = (uebernahme && MELDUNGEN[uebernahme]) || { art: 'success', text: 'Beleg gespeichert.' };
    if (uebernahme !== 'SCHON_VORHANDEN' || !bezahlt) return meldung;
    return { ...meldung, text: `${meldung.text} Prüf in Offene Posten, ob sie dort schon als bezahlt steht.` };
}
