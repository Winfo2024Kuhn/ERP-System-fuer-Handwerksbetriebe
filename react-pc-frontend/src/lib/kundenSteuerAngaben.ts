/**
 * Kundenart, USt-IdNr. und Leitweg-ID: Normalisieren und Prüfen mit denselben Regeln
 * und Meldungen wie das Backend (Gegenstück zur Prüfklasse dort). Reine Funktionen,
 * damit die Formulare die Eingabe schon vor dem Speichern am Feld prüfen können.
 */

export type KundenArt = 'PRIVAT' | 'FIRMA' | 'OEFFENTLICH';

export const KUNDENARTEN: readonly KundenArt[] = ['PRIVAT', 'FIRMA', 'OEFFENTLICH'];

export const USTID_FEHLER = 'Die USt-IdNr. stimmt nicht. Sie beginnt mit dem Länderkürzel, z. B. DE123456789.';
export const LEITWEG_FEHLER = 'Die Leitweg-ID stimmt nicht. Sie steht im Auftrag der Behörde, z. B. 04011000-1234512345-06.';

const USTID_MUSTER = /^[A-Z]{2}[A-Z0-9]{2,12}$/;
const USTID_DE_MUSTER = /^DE\d{9}$/;
const LEITWEG_MUSTER = /^\d{2,12}(-[A-Z0-9]{1,30})?-\d{2}$/;

/** Wandelt einen beliebigen Wert in eine gültige Kundenart; Unbekanntes wird PRIVAT. */
export function alsKundenArt(wert: unknown): KundenArt {
    return KUNDENARTEN.includes(wert as KundenArt) ? (wert as KundenArt) : 'PRIVAT';
}

/** Leerraum weg, groß geschrieben; leer wird null. */
export function normalisiereUstIdNr(wert: string | null | undefined): string | null {
    const ohneLeerraum = (wert ?? '').replace(/\s/g, '').toUpperCase();
    return ohneLeerraum === '' ? null : ohneLeerraum;
}

/** Getrimmt, groß geschrieben; leer wird null. */
export function normalisiereLeitwegId(wert: string | null | undefined): string | null {
    const getrimmt = (wert ?? '').trim().toUpperCase();
    return getrimmt === '' ? null : getrimmt;
}

/** Meldung, wenn die USt-IdNr. nicht stimmt; leer ist erlaubt (freiwillig). */
export function pruefeUstIdNr(wert: string | null | undefined): string | null {
    const nummer = normalisiereUstIdNr(wert);
    if (nummer === null) return null;
    if (!USTID_MUSTER.test(nummer)) return USTID_FEHLER;
    if (nummer.startsWith('DE') && !USTID_DE_MUSTER.test(nummer)) return USTID_FEHLER;
    return null;
}

/**
 * Prüfziffer nach ISO 7064 Mod 97-10 über alle Zeichen ohne Bindestriche, Buchstaben
 * A=10 … Z=35 wie bei der IBAN. Gültig, wenn der Rest 1 ist. Stückweise gerechnet,
 * damit lange IDs nicht über die Genauigkeit von `number` laufen.
 */
export function leitwegPruefzifferStimmt(leitwegId: string): boolean {
    let rest = 0;
    for (const zeichen of leitwegId.replace(/-/g, '').toUpperCase()) {
        const ziffern = /\d/.test(zeichen) ? zeichen : String(zeichen.charCodeAt(0) - 55);
        for (const ziffer of ziffern) rest = (rest * 10 + Number(ziffer)) % 97;
    }
    return rest === 1;
}

/** Meldung, wenn die Leitweg-ID nicht stimmt (Format oder Prüfziffer); leer ist erlaubt. */
export function pruefeLeitwegId(wert: string | null | undefined): string | null {
    const id = normalisiereLeitwegId(wert);
    if (id === null) return null;
    if (!LEITWEG_MUSTER.test(id) || !leitwegPruefzifferStimmt(id)) return LEITWEG_FEHLER;
    return null;
}

export interface SteuerEingabe {
    ustIdNr?: string | null;
    leitwegId?: string | null;
}

export interface SteuerAngaben {
    kundenart: KundenArt;
    ustIdNr: string | null;
    leitwegId: string | null;
}

/** Felder fürs Speichern: Privatkunden ohne beides, Firmen ohne Leitweg-ID, alles normalisiert. */
export function angabenFuerArt(kundenart: KundenArt, eingabe: SteuerEingabe): SteuerAngaben {
    return {
        kundenart,
        ustIdNr: kundenart === 'PRIVAT' ? null : normalisiereUstIdNr(eingabe.ustIdNr),
        leitwegId: kundenart === 'OEFFENTLICH' ? normalisiereLeitwegId(eingabe.leitwegId) : null,
    };
}

/** Meldungen je Feld; geprüft wird nur, was zur Kundenart gehört. */
export function pruefeSteuerAngaben(kundenart: KundenArt, eingabe: SteuerEingabe): { ustIdNr: string | null; leitwegId: string | null } {
    return {
        ustIdNr: kundenart === 'PRIVAT' ? null : pruefeUstIdNr(eingabe.ustIdNr),
        leitwegId: kundenart === 'OEFFENTLICH' ? pruefeLeitwegId(eingabe.leitwegId) : null,
    };
}

/** Fehlt eine Angabe, die zur Kundenart gehört (Firma ohne USt-IdNr., Behörde ohne Leitweg-ID)? */
export function fehlenSteuerAngaben(kunde: { kundenart?: string | null; ustIdNr?: string | null; leitwegId?: string | null }): boolean {
    const art = alsKundenArt(kunde.kundenart);
    if (art === 'FIRMA') return !normalisiereUstIdNr(kunde.ustIdNr);
    if (art === 'OEFFENTLICH') return !normalisiereLeitwegId(kunde.leitwegId);
    return false;
}
