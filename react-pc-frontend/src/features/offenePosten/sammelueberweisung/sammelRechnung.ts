import { formatEur, rundeAufCent } from '../../../lib/dezimalZahl';
import { isoDatum } from '../../../lib/datum';
import { betragEntwurf, mehrAlsRechnung, pruefeGezahlt } from '../bezahlt/gezahltBetrag';

/** Ein Posten aus `POST /api/offene-posten/eingang/sammelueberweisung/vorschau`. */
export interface VorschauPosten {
    id: number;
    lieferantName: string;
    dokumentNummer: string;
    /** Vorgeschlagener Betrag: mit Skonto, wenn das Ausführungsdatum in der Frist liegt. */
    betrag: number;
    betragBrutto: number;
    /** Betrag mit Skonto, wenn die Rechnung Skonto hat (unabhängig von der Frist). */
    skontoBetrag: number | null;
    skontoProzent: number | null;
    skontoFrist: string | null;
    mitSkonto: boolean;
    iban: string | null;
    kontoinhaber: string | null;
    verwendungszweck: string;
    sperrgrund: string | null;
}

export interface SammelVorschau {
    posten: VorschauPosten[];
    anzahl: number;
    summe: number;
    auftraggeberName: string | null;
    auftraggeberIban: string | null;
    auftraggeberFehler: string | null;
}

/** Betrag als Text im Eingabefeld; `eigen` = vom Nutzer geändert, bleibt beim Datumswechsel stehen. */
export interface BetragEntwurf {
    text: string;
    eigen: boolean;
}

export type BetragEntwuerfe = Readonly<Record<number, BetragEntwurf>>;

/** Nach jeder Vorschau: neue und unberührte Posten mit dem Vorschlag belegen, eigene Eingaben behalten. */
export function entwuerfeNachVorschau(posten: readonly VorschauPosten[], bisher: BetragEntwuerfe): Record<number, BetragEntwurf> {
    const neu: Record<number, BetragEntwurf> = {};
    for (const p of posten) {
        if (p.sperrgrund) continue;
        const alt = bisher[p.id];
        neu[p.id] = alt?.eigen ? alt : { text: betragEntwurf(p.betrag), eigen: false };
    }
    return neu;
}

export interface SammelPruefung {
    /** Meldung je Posten-ID, deren Betrag nicht stimmt. */
    fehler: Record<number, string>;
    /** Für `POST …/sammelueberweisung` und `…/bezahlt-sammel`: nur gültige Beträge. */
    posten: { id: number; betrag: number }[];
    /** Summe der gültigen Beträge. */
    summe: number;
    /** Zahl der überweisbaren Posten (auch mit Fehler). */
    anzahl: number;
}

/**
 * Prüft alle Beträge der überweisbaren Posten (Regeln wie beim Bezahlt-Dialog). Mehr als den
 * Rechnungsbetrag überweist nur, wer Rechnungen genehmigen darf (`canApprove`); der Server prüft das auch.
 */
export function pruefeSammel(posten: readonly VorschauPosten[], entwuerfe: BetragEntwuerfe, canApprove: boolean): SammelPruefung {
    const ergebnis: SammelPruefung = { fehler: {}, posten: [], summe: 0, anzahl: 0 };
    for (const p of posten) {
        if (p.sperrgrund) continue;
        ergebnis.anzahl += 1;
        const geprueft = pruefeGezahlt(entwuerfe[p.id]?.text ?? '');
        if ('fehler' in geprueft) {
            ergebnis.fehler[p.id] = geprueft.fehler;
        } else if (!canApprove && mehrAlsRechnung(geprueft.wert, p.betragBrutto)) {
            ergebnis.fehler[p.id] = 'Höchstens der Rechnungsbetrag.';
        } else {
            ergebnis.posten.push({ id: p.id, betrag: geprueft.wert });
            ergebnis.summe += geprueft.wert;
        }
    }
    ergebnis.summe = rundeAufCent(ergebnis.summe);
    return ergebnis;
}

/** Warum „Datei herunterladen“ gerade nicht geht; `null` = frei. */
export function downloadSperrgrund({ vorschau, veraltet, anzahl, fehlerAnzahl }: {
    vorschau: SammelVorschau | null;
    veraltet: boolean;
    anzahl: number;
    fehlerAnzahl: number;
}): string | null {
    if (!vorschau) return 'Die Übersicht wird geladen …';
    if (veraltet) return 'Die Übersicht wird für das neue Datum geladen …';
    if (vorschau.auftraggeberFehler) return vorschau.auftraggeberFehler;
    if (anzahl === 0) return 'Keine der ausgewählten Rechnungen kann überwiesen werden.';
    if (fehlerAnzahl > 0) return 'Bitte prüfe die rot markierten Beträge.';
    return null;
}

/**
 * Hinweis, wenn der Server gewählte Rechnungen ganz weglässt: ohne Genehmigungsrecht
 * fehlen Rechnungen, deren Freigabe inzwischen zurückgenommen wurde. `null` = alle da.
 */
export function fehlendeHinweis(ids: readonly number[], posten: readonly VorschauPosten[]): string | null {
    const fehlend = new Set(ids).size - posten.length;
    if (fehlend <= 0) return null;
    return fehlend === 1
        ? '1 Rechnung ist nicht mehr freigegeben oder nicht mehr da und bleibt draußen.'
        : `${fehlend} Rechnungen sind nicht mehr freigegeben oder nicht mehr da und bleiben draußen.`;
}

/** Ausführungsdatum: heute bis in 90 Tagen (wie der Server). */
export function ausfuehrungsGrenzen(heute: Date): { min: string; max: string } {
    const spaeter = new Date(heute.getFullYear(), heute.getMonth(), heute.getDate() + 90);
    return { min: isoDatum(heute), max: isoDatum(spaeter) };
}

/** Anzahl und Summe wie in der Sammelleiste: „3 Rechnungen · 4.210,50 €“. */
export function anzahlUndSumme(anzahl: number, summe: number): string {
    return `${anzahl} ${anzahl === 1 ? 'Rechnung' : 'Rechnungen'} · ${formatEur(summe)}`;
}
