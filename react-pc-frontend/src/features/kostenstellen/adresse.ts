import { KOSTENSTELLEN_TYP_OPTIONS } from './kostenstellenTypen';
import type { ArtFilter, UebersichtSortierung } from './uebersichtLogik';

/** Filter der Übersicht `/kostenstellen`, wie er in der Adresse steht. */
export interface UebersichtFilter {
    jahr: number;
    monat: number | null;
    suche: string;
    art: ArtFilter;
    sortierung: UebersichtSortierung;
}

/** Filter „Art“ der Buchungsliste; die Werte gehen so an den Server (`ALLE` = ohne Angabe). */
export type QuelleFilter = 'ALLE' | 'LIEFERANTENRECHNUNG' | 'BELEG';

/** Sortierung der Buchungsliste; die Werte gehen so an den Server. */
export type BuchungSortierung = 'DATUM_AB' | 'DATUM_AUF' | 'BETRAG_AB' | 'BETRAG_AUF';

/** Filter der Detailseite `/kostenstellen/:id`. `jahr: null` heißt „Alle Jahre“. */
export interface DetailFilter {
    jahr: number | null;
    monat: number | null;
    suche: string;
    lieferant: number | null;
    quelle: QuelleFilter;
    sortierung: BuchungSortierung;
}

/** Ist außer Zeitraum und Sortierung etwas gefiltert? */
export function hatBuchungenFilter(filter: DetailFilter): boolean {
    return filter.suche.trim() !== '' || filter.lieferant !== null || filter.quelle !== 'ALLE';
}

/** Setzt Suche, Lieferant und Art zurück; Zeitraum und Sortierung bleiben. */
export const BUCHUNGEN_FILTER_LEER: Pick<DetailFilter, 'suche' | 'lieferant' | 'quelle'> = { suche: '', lieferant: null, quelle: 'ALLE' };

const ALLE_JAHRE = 'alle';
const QUELLEN: QuelleFilter[] = ['LIEFERANTENRECHNUNG', 'BELEG'];
const BUCHUNG_SORTIERUNGEN: BuchungSortierung[] = ['DATUM_AB', 'DATUM_AUF', 'BETRAG_AB', 'BETRAG_AUF'];
const UEBERSICHT_SORTIERUNG_AUS_ADRESSE: Record<string, UebersichtSortierung> = { anstieg: 'ANSTIEG', name: 'NAME' };

/** Nur ganze Zahlen aus Ziffern; „1e3“, „2.5“ oder „-1“ gelten nicht. */
function ganzeZahl(text: string | null, von: number, bis: number): number | null {
    if (text === null || !/^\d{1,9}$/.test(text)) return null;
    const wert = Number(text);
    return wert >= von && wert <= bis ? wert : null;
}

const leseJahr = (text: string | null) => ganzeZahl(text, 2000, 2100);
const leseMonat = (text: string | null) => ganzeZahl(text, 1, 12);

export function leseUebersichtFilter(params: URLSearchParams, aktuellesJahr: number): UebersichtFilter {
    const art = params.get('art');
    return {
        jahr: leseJahr(params.get('jahr')) ?? aktuellesJahr,
        monat: leseMonat(params.get('monat')),
        suche: params.get('suche') ?? '',
        art: KOSTENSTELLEN_TYP_OPTIONS.some(o => o.value === art) ? art as ArtFilter : 'ALLE',
        sortierung: UEBERSICHT_SORTIERUNG_AUS_ADRESSE[params.get('sortierung') ?? ''] ?? 'KOSTEN',
    };
}

/** Parameter für die Adresse der Übersicht; Standardwerte bleiben weg. */
export function uebersichtParameter(filter: UebersichtFilter, aktuellesJahr: number): URLSearchParams {
    const params = new URLSearchParams();
    if (filter.jahr !== aktuellesJahr) params.set('jahr', String(filter.jahr));
    if (filter.monat !== null) params.set('monat', String(filter.monat));
    if (filter.suche.trim()) params.set('suche', filter.suche);
    if (filter.art !== 'ALLE') params.set('art', filter.art);
    if (filter.sortierung !== 'KOSTEN') params.set('sortierung', filter.sortierung.toLowerCase());
    return params;
}

export function leseDetailFilter(params: URLSearchParams, aktuellesJahr: number): DetailFilter {
    const alleJahre = params.get('jahr') === ALLE_JAHRE;
    const quelle = params.get('quelle') as QuelleFilter | null;
    const sortierung = params.get('sortierung') as BuchungSortierung | null;
    return {
        jahr: alleJahre ? null : leseJahr(params.get('jahr')) ?? aktuellesJahr,
        monat: alleJahre ? null : leseMonat(params.get('monat')),
        suche: params.get('suche') ?? '',
        lieferant: ganzeZahl(params.get('lieferant'), 1, 999_999_999),
        quelle: quelle && QUELLEN.includes(quelle) ? quelle : 'ALLE',
        sortierung: sortierung && BUCHUNG_SORTIERUNGEN.includes(sortierung) ? sortierung : 'DATUM_AB',
    };
}

/** Parameter für die Adresse der Detailseite; Standardwerte bleiben weg, bei „Alle Jahre“ auch der Monat. */
export function detailParameter(filter: DetailFilter, aktuellesJahr: number): URLSearchParams {
    const params = new URLSearchParams();
    if (filter.jahr === null) params.set('jahr', ALLE_JAHRE);
    else if (filter.jahr !== aktuellesJahr) params.set('jahr', String(filter.jahr));
    if (filter.jahr !== null && filter.monat !== null) params.set('monat', String(filter.monat));
    if (filter.suche.trim()) params.set('suche', filter.suche);
    if (filter.lieferant !== null) params.set('lieferant', String(filter.lieferant));
    if (filter.quelle !== 'ALLE') params.set('quelle', filter.quelle);
    if (filter.sortierung !== 'DATUM_AB') params.set('sortierung', filter.sortierung);
    return params;
}

const mitParametern = (pfad: string, params: URLSearchParams) => {
    const text = params.toString();
    return text ? `${pfad}?${text}` : pfad;
};

const DETAIL_STANDARD: Omit<DetailFilter, 'jahr' | 'monat'> = { suche: '', lieferant: null, quelle: 'ALLE', sortierung: 'DATUM_AB' };

/** Adresse der Detailseite; Jahr und Monat der Übersicht gehen mit. */
export function detailAdresse(id: number, zeitraum: { jahr: number | null; monat: number | null }, aktuellesJahr: number): string {
    return mitParametern(`/kostenstellen/${encodeURIComponent(id)}`, detailParameter({ ...DETAIL_STANDARD, ...zeitraum }, aktuellesJahr));
}

/** Adresse zurück zur Übersicht mit demselben Jahr und Monat („Alle Jahre“ gibt es dort nicht: laufendes Jahr). */
export function uebersichtAdresse(zeitraum: { jahr: number | null; monat: number | null }, aktuellesJahr: number): string {
    const jahr = zeitraum.jahr ?? aktuellesJahr;
    const monat = zeitraum.jahr === null ? null : zeitraum.monat;
    return mitParametern('/kostenstellen', uebersichtParameter({ jahr, monat, suche: '', art: 'ALLE', sortierung: 'KOSTEN' }, aktuellesJahr));
}
