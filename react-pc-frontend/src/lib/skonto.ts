/**
 * Skonto für Kunden: Grenzen, Rechnung und Anzeige für Einstellungen, Kunde, Dokument-Editor
 * und offene Posten. Grenzen und Rundung sind dieselben wie im Backend.
 */
import { formatProzent, parseDecimal, rundeAufCent } from './dezimalZahl';
import { plusTage } from './datum';

const MAX_SKONTO_PROZENT = 20;
const MAX_SKONTO_TAGE = 365;
/** Thema „Skonto“ in den System-Einstellungen (nur Admin). */
export const SKONTO_EINSTELLUNG_PFAD = '/einstellungen#nummern/skonto';
export const SKONTO_AUSGESCHALTET = 'Skonto ist in den Einstellungen ausgeschaltet.';

const PROZENT_MELDUNG = `Trag einen Prozentsatz über 0 bis ${MAX_SKONTO_PROZENT} ein, z. B. 2 oder 2,5.`;
const TAGE_MELDUNG = `Trag ganze Tage von 1 bis ${MAX_SKONTO_TAGE} ein.`;

export interface SkontoWerte {
    /** Prozent als Zahl, z. B. 2,5 (nicht 0,025). */
    prozent: number;
    tage: number;
}

/** Was im Betrieb gilt: gar kein Skonto, für jeden Kunden dasselbe oder je Kunde einstellbar. */
export type SkontoModus = 'AUS' | 'FUER_ALLE' | 'JE_KUNDE';

/** `GET /api/firma/skonto`. */
export interface SkontoVorgabe {
    modus: SkontoModus;
    prozent: number | null;
    tage: number | null;
}

/** Was am Kunden gespeichert ist: wie in den Einstellungen, eigene Werte oder keines. */
export type SkontoRegel = 'STANDARD' | 'EIGENES' | 'KEIN';

export interface KundenSkonto {
    skontoRegel?: SkontoRegel | null;
    skontoProzent?: number | null;
    skontoTage?: number | null;
}

/** Die beiden Felder, wie sie getippt werden. */
export interface SkontoEntwurf {
    prozent: string;
    tage: string;
}

type SkontoPruefung =
    | { gueltig: true; werte: SkontoWerte }
    | { gueltig: false; prozentFehler?: string; tageFehler?: string };

/** Prüft beide Felder einzeln, damit jeder Fehler an seinem Feld steht. */
export function pruefeSkonto(entwurf: SkontoEntwurf): SkontoPruefung {
    const prozent = parseDecimal(entwurf.prozent);
    const prozentGueltig = prozent !== null && prozent > 0 && prozent <= MAX_SKONTO_PROZENT && rundeAufCent(prozent) === prozent;
    const tage = /^\d{1,3}$/.test(entwurf.tage.trim()) ? Number(entwurf.tage) : 0;
    const tageGueltig = tage >= 1 && tage <= MAX_SKONTO_TAGE;
    if (prozentGueltig && tageGueltig) return { gueltig: true, werte: { prozent, tage } };
    return {
        gueltig: false,
        ...(!prozentGueltig && { prozentFehler: PROZENT_MELDUNG }),
        ...(!tageGueltig && { tageFehler: TAGE_MELDUNG }),
    };
}

/** Skontobetrag auf Cent, wie ihn PDF und offene Posten nennen. */
export const skontoBetrag = (brutto: number, prozent: number): number => rundeAufCent(brutto * prozent / 100);

export const betragMitSkonto = (brutto: number, prozent: number): number => rundeAufCent(brutto - skontoBetrag(brutto, prozent));

/** Letzter Tag mit Skonto (zählt mit); `null` ohne gültiges Rechnungsdatum. */
export const skontoFrist = (rechnungsdatum: string, tage: number): string | null => plusTage(rechnungsdatum, tage);

/** „2 % in 10 Tagen“ oder „kein Skonto“. */
export const skontoText = (werte: SkontoWerte | null): string =>
    werte ? `${formatProzent(werte.prozent)} in ${werte.tage}\u00a0${werte.tage === 1 ? 'Tag' : 'Tagen'}` : 'kein Skonto';

/** Serverfelder als Werte; fehlt eines, gibt es kein Skonto. */
export const werteAus = (prozent: number | null | undefined, tage: number | null | undefined): SkontoWerte | null =>
    prozent != null && tage != null ? { prozent, tage } : null;

export const entwurfAus = (werte: SkontoWerte | null): SkontoEntwurf =>
    ({ prozent: werte ? String(werte.prozent).replace('.', ',') : '', tage: werte ? String(werte.tage) : '' });

/** Was für eine neue Rechnung dieses Kunden gilt. */
export function skontoFuerKunden(vorgabe: SkontoVorgabe, kunde: KundenSkonto): SkontoWerte | null {
    if (vorgabe.modus === 'AUS') return null;
    const standard = werteAus(vorgabe.prozent, vorgabe.tage);
    if (vorgabe.modus === 'FUER_ALLE') return standard;
    switch (kunde.skontoRegel ?? 'STANDARD') {
        case 'EIGENES': return werteAus(kunde.skontoProzent, kunde.skontoTage);
        case 'KEIN': return null;
        case 'STANDARD': return standard;
    }
}

const SKONTO_RECHNUNGEN = new Set(['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG']);
const SKONTO_ZUSAGEN = new Set(['ANGEBOT', 'NACHTRAGSANGEBOT', 'AUFTRAGSBESTAETIGUNG']);

/** Auf Rechnungen stehen letzter Tag und Betrag fest; Angebote nennen nur Prozent und Tage. */
export const istSkontoRechnung = (dokumentTyp: string | undefined): boolean => SKONTO_RECHNUNGEN.has(dokumentTyp ?? '');

/** Kann Skonto tragen; Gutschrift, Storno und Mahnung nie. */
export const istSkontoDokument = (dokumentTyp: string | undefined): boolean =>
    istSkontoRechnung(dokumentTyp) || SKONTO_ZUSAGEN.has(dokumentTyp ?? '');
