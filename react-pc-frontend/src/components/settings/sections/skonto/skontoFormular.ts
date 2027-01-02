import { entwurfAus, pruefeSkonto, skontoText, werteAus, type SkontoModus, type SkontoVorgabe } from '../../../../lib/skonto';

/** Die Karte „Skonto“, wie sie ausgefüllt wird. */
export interface SkontoFormular {
    modus: SkontoModus;
    /** Nur bei „Je Kunde“: Gibt es Skonto für alle, die nichts Eigenes haben? */
    standardAn: boolean;
    prozent: string;
    tage: string;
}

export function formularAus({ modus, prozent, tage }: SkontoVorgabe): SkontoFormular {
    const werte = werteAus(prozent, tage);
    return { modus, standardAn: werte !== null, ...entwurfAus(werte) };
}

/** Stehen Prozent und Tage auf der Karte? */
export const brauchtWerte = ({ modus, standardAn }: SkontoFormular): boolean => modus === 'FUER_ALLE' || (modus === 'JE_KUNDE' && standardAn);

/** Was gespeichert wird; `null`, solange Prozent oder Tage nicht stimmen. */
export function vorgabeAus(formular: SkontoFormular): SkontoVorgabe | null {
    const { modus } = formular;
    const geprueft = pruefeSkonto(formular);
    if (geprueft.gueltig && (modus === 'AUS' || brauchtWerte(formular))) return { modus, ...geprueft.werte };
    return brauchtWerte(formular) ? null : { modus, prozent: null, tage: null };
}

/** Stand im Themen-Verzeichnis. */
export function skontoStand(formular: SkontoFormular | null): string | undefined {
    if (!formular) return undefined;
    if (formular.modus === 'AUS') return 'Kein Skonto';
    if (formular.modus === 'JE_KUNDE') return 'Je Kunde';
    const geprueft = pruefeSkonto(formular);
    return `Für alle: ${skontoText(geprueft.gueltig ? geprueft.werte : null)}`;
}
