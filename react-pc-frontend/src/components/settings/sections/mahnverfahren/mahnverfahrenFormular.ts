import { parseIsoDatum, plusTage } from '../../../../lib/datum';
import type { Mahnverfahren } from './mahnverfahrenApi';

const MAX_TAGE = 365;
export const TAGE_MELDUNG = `Trag 1 bis ${MAX_TAGE} Tage ein.`;
export const SPEICHERN_GESPERRT = `Trag bei jedem Schritt 1 bis ${MAX_TAGE} Tage ein.`;

export type TageFeld = Exclude<keyof Mahnverfahren, 'aktiv'>;
/** Die Karte „Mahnungen“, wie sie ausgefüllt wird. */
export type MahnFormular = Record<TageFeld, string> & { aktiv: boolean };

/** Ein Schreiben im Beispiel; `null`, solange die Tage davor nicht stimmen. */
export interface BeispielSchreiben {
    am: string | null;
    zahlbarBis: string | null;
}

export interface Beispiel {
    start: string;
    zahlungserinnerung: BeispielSchreiben;
    ersteMahnung: BeispielSchreiben;
    zweiteMahnung: BeispielSchreiben;
}

export const formularAus = (stand: Mahnverfahren): MahnFormular => ({
    aktiv: stand.aktiv,
    tageBisZahlungserinnerung: String(stand.tageBisZahlungserinnerung),
    fristZahlungserinnerung: String(stand.fristZahlungserinnerung),
    fristErsteMahnung: String(stand.fristErsteMahnung),
    fristZweiteMahnung: String(stand.fristZweiteMahnung),
});

/** Ganze Tage von 1 bis 365, sonst `null`. */
function tageAus(eingabe: string): number | null {
    const tage = /^\d{1,3}$/.test(eingabe.trim()) ? Number(eingabe) : 0;
    return tage >= 1 && tage <= MAX_TAGE ? tage : null;
}

export const tageGueltig = (eingabe: string): boolean => tageAus(eingabe) !== null;

/** Was gespeichert wird; `null`, solange eine Zahl nicht stimmt. */
export function mahnverfahrenAus(formular: MahnFormular): Mahnverfahren | null {
    const tageBisZahlungserinnerung = tageAus(formular.tageBisZahlungserinnerung);
    const fristZahlungserinnerung = tageAus(formular.fristZahlungserinnerung);
    const fristErsteMahnung = tageAus(formular.fristErsteMahnung);
    const fristZweiteMahnung = tageAus(formular.fristZweiteMahnung);
    if (tageBisZahlungserinnerung === null || fristZahlungserinnerung === null || fristErsteMahnung === null || fristZweiteMahnung === null) return null;
    return { aktiv: formular.aktiv, tageBisZahlungserinnerung, fristZahlungserinnerung, fristErsteMahnung, fristZweiteMahnung };
}

/** Beispiel mit einer Rechnung, die am 1. März fällig ist. Die nächste Stufe kommt am Tag nach der Frist. */
export function beispielAblauf(formular: MahnFormular, jahr: number): Beispiel {
    const start = `${jahr}-03-01`;
    const plus = (datum: string | null, tage: number | null) => (datum && tage !== null ? plusTage(datum, tage) : null);
    const kurz = (iso: string | null) => {
        const datum = iso && parseIsoDatum(iso);
        if (!datum) return null;
        return `${datum.getDate()}.${datum.getMonth() + 1}.${datum.getFullYear() === jahr ? '' : datum.getFullYear()}`;
    };

    const erinnerung = plus(start, tageAus(formular.tageBisZahlungserinnerung));
    const fristErinnerung = plus(erinnerung, tageAus(formular.fristZahlungserinnerung));
    const erste = plus(fristErinnerung, 1);
    const fristErste = plus(erste, tageAus(formular.fristErsteMahnung));
    const zweite = plus(fristErste, 1);
    const fristZweite = plus(zweite, tageAus(formular.fristZweiteMahnung));
    return {
        start: '1.3.',
        zahlungserinnerung: { am: kurz(erinnerung), zahlbarBis: kurz(fristErinnerung) },
        ersteMahnung: { am: kurz(erste), zahlbarBis: kurz(fristErste) },
        zweiteMahnung: { am: kurz(zweite), zahlbarBis: kurz(fristZweite) },
    };
}

/** Stand im Themen-Verzeichnis. */
export const mahnverfahrenStand = (formular: MahnFormular | null): string | undefined =>
    formular ? (formular.aktiv ? 'eingeschaltet' : 'ausgeschaltet') : undefined;
