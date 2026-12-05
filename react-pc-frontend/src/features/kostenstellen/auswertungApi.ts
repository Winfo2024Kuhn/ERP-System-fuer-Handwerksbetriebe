import type { DetailFilter } from './adresse';
import type { KostenstellenTyp } from './kostenstellenTypen';

/** So viele Buchungen holt die Detailseite je Seite („Mehr laden“). */
export const BUCHUNGEN_JE_SEITE = 25;

/** Kürzer sucht der Server nicht. */
export const SUCHE_MIN_ZEICHEN = 2;

const BASIS = '/api/kostenstellen-auswertung';

export interface KostenstelleKopf {
    id: number;
    bezeichnung: string;
    typ: KostenstellenTyp;
    beschreibung: string | null;
    aktiv: boolean;
}

export interface MonatsSumme {
    monat: number;
    summe: number;
    summeVorjahr: number;
}

/** `lieferantId` und `name` sind `null` für Buchungen ohne Lieferant. */
export interface LieferantSumme {
    lieferantId: number | null;
    name: string | null;
    summe: number;
    anzahl: number;
}

/** Antwort von `GET /{id}/kennzahlen`. Ohne Jahr („Alle Jahre“) sind die Summen `null` und die Listen leer. */
export interface Kennzahlen {
    kostenstelle: KostenstelleKopf;
    jahr: number | null;
    monat: number | null;
    summe: number | null;
    summeVorjahr: number | null;
    anzahl: number | null;
    anzahlOhneDatum: number;
    monate: MonatsSumme[];
    lieferanten: LieferantSumme[];
}

export type BuchungQuelle = 'LIEFERANT_DOKUMENT' | 'BELEG_SPLIT' | 'BELEG_DIREKT';

export interface Buchung {
    schluessel: string;
    quelle: BuchungQuelle;
    datum: string | null;
    lieferantId: number | null;
    lieferantName: string | null;
    nummer: string | null;
    beschreibung: string | null;
    /** Ganzer dieser Kostenstelle zugeordneter Nettobetrag. */
    betrag: number;
    /** Jahresanteil bei Verteilung über Jahre, sonst gleich `betrag`. */
    betragImZeitraum: number;
    /** `null` = fester Betrag. */
    prozent: number | null;
    streckungJahre: number | null;
    streckungStartJahr: number | null;
    dokumentTyp: string | null;
    dokumentId: number | null;
    belegId: number | null;
    dateiUrl: string | null;
    dateiName: string | null;
    mimeType: string | null;
}

/** Antwort von `GET /{id}/buchungen`. `gesamt` und `summe` gelten für alle Treffer des Filters. */
export interface BuchungenSeite {
    eintraege: Buchung[];
    gesamt: number;
    summe: number;
    seite: number;
    seitenGroesse: number;
    /** Name zum Filter `lieferantId`, sonst `null`. */
    lieferantName: string | null;
}

const pfad = (kostenstelleId: number, rest: string) => `${BASIS}/${encodeURIComponent(kostenstelleId)}/${rest}`;

const mitParametern = (adresse: string, params: URLSearchParams) => {
    const text = params.toString();
    return text ? `${adresse}?${text}` : adresse;
};

export function kennzahlenUrl(kostenstelleId: number, jahr: number | null, monat: number | null): string {
    const params = new URLSearchParams();
    if (jahr !== null) params.set('jahr', String(jahr));
    if (jahr !== null && monat !== null) params.set('monat', String(monat));
    return mitParametern(pfad(kostenstelleId, 'kennzahlen'), params);
}

/** Filter der Buchungsliste als Parameter: Monat nur mit Jahr, Suche erst ab zwei Zeichen. */
function filterParameter(filter: DetailFilter): URLSearchParams {
    const params = new URLSearchParams();
    const suche = filter.suche.trim();
    if (filter.jahr !== null) params.set('jahr', String(filter.jahr));
    if (filter.jahr !== null && filter.monat !== null) params.set('monat', String(filter.monat));
    if (suche.length >= SUCHE_MIN_ZEICHEN) params.set('suche', suche);
    if (filter.lieferant !== null) params.set('lieferantId', String(filter.lieferant));
    if (filter.quelle !== 'ALLE') params.set('quelle', filter.quelle);
    params.set('sortierung', filter.sortierung);
    return params;
}

export function buchungenUrl(kostenstelleId: number, filter: DetailFilter, seite: number): string {
    const params = filterParameter(filter);
    params.set('page', String(seite));
    params.set('size', String(BUCHUNGEN_JE_SEITE));
    return mitParametern(pfad(kostenstelleId, 'buchungen'), params);
}

/** CSV für Excel mit denselben Filtern wie die Liste. */
export function exportUrl(kostenstelleId: number, filter: DetailFilter): string {
    return mitParametern(pfad(kostenstelleId, 'buchungen/export'), filterParameter(filter));
}
