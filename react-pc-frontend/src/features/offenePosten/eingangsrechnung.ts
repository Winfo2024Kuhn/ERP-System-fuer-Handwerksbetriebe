import type { ERechnungAngaben } from '../lieferanten/dokumente/erechnungRegeln';

/** Warum eine Rechnung wartet und bei welcher Lieferung es hängt. */
export interface Zurueckstellung {
    grund: 'REKLAMATION_OFFEN' | 'WARE_FEHLT';
    text: string;
    lieferungId: number;
}

/** Eine Zeile aus `GET /api/offene-posten/eingang` bzw. `/eingang/alle`. */
export interface Eingangsrechnung extends ERechnungAngaben {
    id: number;
    dokumentId: number;
    lieferantId: number;
    lieferantName: string;
    dokumentNummer: string;
    dokumentDatum: string | null;
    zahlungsziel: string | null;
    betragNetto: number | null;
    betragBrutto: number | null;
    bezahlt: boolean;
    bezahltAm: string | null;
    bereitsGezahlt: boolean;
    zahlungsart: string | null;
    dateiname: string;
    pdfUrl: string;
    ueberfaellig: boolean;
    genehmigt: boolean;
    darfGenehmigen: boolean; // Vom Backend: true, wenn die Abteilung des Users das Recht „Rechnungen genehmigen“ hat
    // Skonto-Felder
    skontoTage: number | null;
    skontoProzent: number | null;
    nettoTage: number | null;
    skontoFrist: string | null;
    skontoVerbleibendeTage: number | null;
    skontoAbgelaufen: boolean;
    tatsaechlichGezahlt: number | null;
    mitSkonto: boolean;
    referenzNummer?: string;
    typ?: string;
    /**
     * Fertige deutsche Gründe, warum die Rechnung geprüft werden sollte
     * („Zahlungsziel fehlt“ …), in fester Reihenfolge vom Server.
     * Leer = alles da. Ältere Antworten ohne das Feld gelten als leer.
     */
    fehlendeAngaben?: string[] | null;
    /** Vorschlag für „Wie viel hast du bezahlt?“: Skonto-Betrag, solange die Frist läuft, sonst brutto. */
    vorschlagGezahltBrutto?: number | null;
    /** `null` = kann in die Sammelüberweisung; sonst ein fertiger Satz vom Server („Noch nicht genehmigt“ …). */
    ueberweisungSperrgrund?: string | null;
    /** Wartet wegen des Wareneingangs. `text` ist ein fertiger Satz vom Server. Ältere Antworten haben das Feld nicht. */
    zurueckgestellt?: Zurueckstellung | null;
    /** Automatisch bezahlt, obwohl Skonto möglich war: Der gezahlte Betrag soll bestätigt werden. */
    gezahltBestaetigen?: boolean;
    /** Betrag mit Skonto, vom Server auf den Cent gerechnet; `null` = kein Skonto. */
    betragMitSkonto?: number | null;
}

/**
 * Gutschriften bekommen keinen gezahlten Betrag: Haken ohne Dialog, keine „gezahlt“-Anzeige.
 * Wie im Backend zählt auch ein negativer Betrag als Gutschrift.
 */
export function istGutschrift(rechnung: Partial<Pick<Eingangsrechnung, 'typ' | 'betragBrutto'>>): boolean {
    return rechnung.typ === 'GUTSCHRIFT' || (rechnung.betragBrutto ?? 0) < 0;
}

type PruefAngaben = Pick<Eingangsrechnung, 'bezahlt' | 'fehlendeAngaben'>;

/** Gründe für „Bitte prüfen“; bezahlte Rechnungen und alte Antworten ohne Feld haben keine. */
export function fehlendeAngabenVon(item: PruefAngaben): string[] {
    if (item.bezahlt) return [];
    return Array.isArray(item.fehlendeAngaben) ? item.fehlendeAngaben : [];
}

/** Zurückgestellt sind nur unbezahlte Rechnungen. */
export function zurueckstellungVon(item: Pick<Eingangsrechnung, 'bezahlt' | 'zurueckgestellt'>): Zurueckstellung | null {
    return item.bezahlt ? null : item.zurueckgestellt ?? null;
}

/** Wie viele Rechnungen gelb markiert sind. */
export function zuPruefenAnzahl(items: readonly PruefAngaben[]): number {
    return items.filter(item => fehlendeAngabenVon(item).length > 0).length;
}

/**
 * Hintergrund der Tabellenzeile: bezahlt grün, überfällig rot, zu prüfen gelb.
 * Rot geht vor Gelb, damit „überfällig“ nie übersehen wird; die Schilder zeigen beides.
 * Eine Gutschrift unter ihrer Rechnung (`istKind`) ist nur im Normalfall leicht grau,
 * damit sie die Zustandsfarben nicht überdeckt.
 */
export function zeilenHintergrund(item: PruefAngaben & Pick<Eingangsrechnung, 'ueberfaellig'>, istKind = false): string {
    if (item.bezahlt) return 'bg-green-50/60 opacity-60';
    if (item.ueberfaellig) return 'bg-red-50/50 hover:bg-red-50';
    if (fehlendeAngabenVon(item).length > 0) return 'bg-amber-50/60 hover:bg-amber-50';
    return istKind ? 'bg-slate-50/30 hover:bg-slate-50/80' : 'bg-white hover:bg-slate-50/80';
}

/** Datum im deutschen Format, „–“ ohne gültigen Wert. */
export function formatDate(isoText: string | undefined | null): string {
    if (!isoText) return '–';
    const date = new Date(isoText);
    return Number.isNaN(date.getTime()) ? '–' : date.toLocaleDateString('de-DE');
}

/** Betrag mit zwei Nachkommastellen (ohne €-Zeichen), „–“ ohne gültigen Wert. */
export function formatEuro(value: number | undefined | null): string {
    if (value == null || !Number.isFinite(value)) return '–';
    return new Intl.NumberFormat('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(value);
}

/** Rechnung mit ihren Gutschriften (nach Datum), wie sie in der Tabelle untereinander stehen. */
export interface RechnungsGruppe {
    item: Eingangsrechnung;
    children: Eingangsrechnung[];
}

/**
 * Hängt Gutschriften unter die Rechnung, auf die sie verweisen (`referenzNummer` = Rechnungsnummer).
 * Gutschriften ohne gefundene Rechnung stehen als eigene Zeile am Ende.
 */
export function gruppiereMitGutschriften(items: readonly Eingangsrechnung[]): RechnungsGruppe[] {
    const nummern = new Set(items.map(item => item.dokumentNummer).filter(Boolean));
    const kinder = new Map<string, Eingangsrechnung[]>();
    const wurzeln: Eingangsrechnung[] = [];
    for (const item of items) {
        if (item.typ === 'GUTSCHRIFT' && item.referenzNummer) {
            kinder.set(item.referenzNummer, [...(kinder.get(item.referenzNummer) ?? []), item]);
        } else {
            wurzeln.push(item);
        }
    }
    kinder.forEach((liste, nummer) => { if (!nummern.has(nummer)) wurzeln.push(...liste); });
    const zeit = (item: Eingangsrechnung) => (item.dokumentDatum ? new Date(item.dokumentDatum).getTime() : 0);
    return wurzeln.map(item => ({
        item,
        children: [...(kinder.get(item.dokumentNummer) ?? [])].sort((a, b) => zeit(a) - zeit(b)),
    }));
}
