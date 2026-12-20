import { formatIban, normalisiereBic, normalisiereIban, pruefeBic, pruefeIban } from '../../../lib/iban';

/** Herkunft einer Bankverbindung: von Hand angelegt oder beim Einlesen einer Rechnung gefunden. */
export type BankQuelle = 'HAND' | 'KI' | 'ZUGFERD' | 'XRECHNUNG';

/** `LieferantBankverbindungDto` vom Server; `iban` kommt ohne Leerzeichen. */
export interface LieferantBankverbindung {
    id: number;
    iban: string;
    bic: string | null;
    kontoinhaber: string | null;
    bankName: string | null;
    bestaetigt: boolean;
    bestaetigtAm: string | null;
    bestaetigtVon: string | null;
    zuletztGesehenAm: string | null;
    quelle: BankQuelle | string;
    aktiv: boolean;
    standard: boolean;
    erstelltAm: string | null;
}

/** Formularstand im Dialog (alles als Text). */
export interface BankverbindungEntwurf {
    iban: string;
    bic: string;
    kontoinhaber: string;
    bankName: string;
    standard: boolean;
}

/** Grenzen wie in der Datenbank. */
/** Ohne Recht hebt Reaktivieren oder Ändern von IBAN, BIC, Kontoinhaber die Bestätigung auf (Regel des Servers). */
export const BESTAETIGUNG_FAELLT_WEG =
    'Danach ist die Bankverbindung wieder nicht bestätigt und kommt erst nach erneuter Bestätigung in Überweisungen.';

export const MAX_LAENGE = { bic: 11, kontoinhaber: 140, bankName: 140 } as const;

export const leererEntwurf = (): BankverbindungEntwurf => ({ iban: '', bic: '', kontoinhaber: '', bankName: '', standard: false });

export function entwurfAus(b: LieferantBankverbindung): BankverbindungEntwurf {
    return { iban: formatIban(b.iban), bic: b.bic ?? '', kontoinhaber: b.kontoinhaber ?? '', bankName: b.bankName ?? '', standard: b.standard };
}

/** Erster Fehler im Formular (IBAN vor BIC) oder `null`. */
export function pruefeEntwurf(entwurf: BankverbindungEntwurf): { feld: 'iban' | 'bic'; meldung: string } | null {
    const iban = pruefeIban(entwurf.iban);
    if (iban) return { feld: 'iban', meldung: iban };
    const bic = pruefeBic(entwurf.bic);
    if (bic) return { feld: 'bic', meldung: bic };
    return null;
}

const leerZuNull = (text: string): string | null => text.trim() || null;

/** Body für `POST`/`PUT …/bankverbindungen`. */
export function zuAnfrage(entwurf: BankverbindungEntwurf) {
    return {
        iban: normalisiereIban(entwurf.iban),
        bic: leerZuNull(normalisiereBic(entwurf.bic)),
        kontoinhaber: leerZuNull(entwurf.kontoinhaber),
        bankName: leerZuNull(entwurf.bankName),
        standard: entwurf.standard,
    };
}

const QUELLEN: Record<string, string> = {
    HAND: 'von Hand',
    KI: 'aus KI-Auslesung',
    ZUGFERD: 'aus E-Rechnung',
    XRECHNUNG: 'aus E-Rechnung',
};

export const quelleText = (quelle: string): string => QUELLEN[quelle] ?? quelle;

/** Aktive vor deaktivierten, darin der Standard zuerst, dann nach Nummer. */
export function sortiereBankverbindungen(liste: readonly LieferantBankverbindung[]): LieferantBankverbindung[] {
    return [...liste].sort((a, b) =>
        Number(b.aktiv) - Number(a.aktiv) || Number(b.standard) - Number(a.standard) || a.id - b.id);
}
