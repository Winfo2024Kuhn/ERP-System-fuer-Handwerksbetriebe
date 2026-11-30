import type { Beschaeftigungsart } from '../../components/mitarbeiter/BeschaeftigungsWizard';
import { formatEur } from '../../lib/dezimalZahl';
import { pruefeEuroUeberNull } from './euroBetrag';

/** Wie der Lohn einer Person bestimmt wird (API-Feld `lohnart`, fehlt = Stundenlohn). */
export type Lohnart = 'STUNDENLOHN' | 'MONATSLOHN' | 'MINIJOB_GRENZE';

const LOHNARTEN: readonly Lohnart[] = ['STUNDENLOHN', 'MONATSLOHN', 'MINIJOB_GRENZE'];

export const LOHNART_TEXTE: Record<Lohnart, string> = {
    STUNDENLOHN: 'Stundenlohn',
    MONATSLOHN: 'Fester Monatslohn',
    MINIJOB_GRENZE: 'Minijob-Grenze',
};

export function lohnartOderStandard(wert: string | null | undefined): Lohnart {
    return LOHNARTEN.includes(wert as Lohnart) ? (wert as Lohnart) : 'STUNDENLOHN';
}

const NUR_MINIJOB = 'Die Minijob-Grenze geht nur bei Anstellungsart Minijob.';

/** Grund, warum „Minijob-Grenze“ gesperrt ist, oder `null`, wenn sie wählbar ist. */
export function minijobGrenzeSperrgrund(beschaeftigungsart: Beschaeftigungsart | null | undefined): string | null {
    return beschaeftigungsart === 'MINIJOB' ? null : NUR_MINIJOB;
}

export interface LohnartEingabe {
    lohnart: Lohnart;
    festerMonatslohn: string;
    beschaeftigungsart: Beschaeftigungsart | null | undefined;
    istGeschaeftsfuehrer: boolean;
}

export interface LohnartWerte {
    lohnart: Lohnart;
    festerMonatslohn: number | null;
}

/**
 * Prüft die Lohnart vor dem Speichern (gleiche Meldungen wie der Server) und
 * liefert die API-Werte. Geschäftsführer rechnen mit dem Wunschlohn, deshalb
 * gilt für sie immer „Stundenlohn“.
 */
export function pruefeLohnart(e: LohnartEingabe): { ok: true; werte: LohnartWerte } | { ok: false; meldung: string } {
    if (e.istGeschaeftsfuehrer || e.lohnart === 'STUNDENLOHN') return { ok: true, werte: { lohnart: 'STUNDENLOHN', festerMonatslohn: null } };
    if (e.lohnart === 'MINIJOB_GRENZE') {
        const sperre = minijobGrenzeSperrgrund(e.beschaeftigungsart);
        return sperre ? { ok: false, meldung: sperre } : { ok: true, werte: { lohnart: 'MINIJOB_GRENZE', festerMonatslohn: null } };
    }
    const betrag = pruefeEuroUeberNull(e.festerMonatslohn, { name: 'den Monatslohn', zuKlein: 'Bitte einen festen Monatslohn über 0 € eintragen.' });
    return betrag.ok ? { ok: true, werte: { lohnart: 'MONATSLOHN', festerMonatslohn: betrag.betrag } } : betrag;
}

/** Zeile „Konditionen“ in der Detailansicht: Monatsbetrag statt Stundenlohn, wo er gilt. */
export function lohnAnzeige(m: { lohnart?: string | null; stundenlohn: number | null; monatslohnAktuell?: number | null }): { beschriftung: string; wert: string } {
    const lohnart = lohnartOderStandard(m.lohnart);
    const monat = m.monatslohnAktuell != null ? `${formatEur(m.monatslohnAktuell)} im Monat` : null;
    if (lohnart === 'MONATSLOHN') return { beschriftung: 'Fester Monatslohn', wert: monat ?? '-' };
    if (lohnart === 'MINIJOB_GRENZE') return { beschriftung: 'Lohn: Minijob-Grenze', wert: monat ?? 'keine Grenze eingetragen' };
    return { beschriftung: 'Stundenlohn', wert: m.stundenlohn ? formatEur(m.stundenlohn) : '-' };
}
