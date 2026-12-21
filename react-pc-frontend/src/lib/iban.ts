/**
 * Einzige IBAN-/BIC-Prüfung und -Formatierung im PC-Frontend (Lieferanten-Bankverbindungen,
 * Sammelüberweisung). Regeln wie der Server: Leerzeichen raus, groß, Format
 * `^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$`, Länge je Land, Prüfziffer Mod 97 = 1.
 * Gespeichert wird immer ohne Leerzeichen, angezeigt in Vierergruppen.
 */

export const IBAN_MAX_LAENGE = 34;
export const IBAN_FEHLT = 'Bitte gib die IBAN ein.';
const BIC_FEHLER = 'Der BIC ist ungültig (8 oder 11 Zeichen).';

/** Länder im SEPA-Raum mit fester IBAN-Länge. */
const LAENDER: Record<string, { name: string; laenge: number }> = {
    AT: { name: 'Österreich', laenge: 20 },
    BE: { name: 'Belgien', laenge: 16 },
    CH: { name: 'der Schweiz', laenge: 21 },
    CZ: { name: 'Tschechien', laenge: 24 },
    DE: { name: 'Deutschland', laenge: 22 },
    DK: { name: 'Dänemark', laenge: 18 },
    ES: { name: 'Spanien', laenge: 24 },
    FR: { name: 'Frankreich', laenge: 27 },
    GB: { name: 'Großbritannien', laenge: 22 },
    IT: { name: 'Italien', laenge: 27 },
    LI: { name: 'Liechtenstein', laenge: 21 },
    LU: { name: 'Luxemburg', laenge: 20 },
    NL: { name: 'den Niederlanden', laenge: 18 },
    PL: { name: 'Polen', laenge: 28 },
    SE: { name: 'Schweden', laenge: 24 },
};

/** Name und Länge des Landes; `null`, wenn das Land nicht in der Tabelle steht. */
export function ibanLand(kuerzel: string): { name: string; laenge: number } | null {
    return LAENDER[kuerzel.toUpperCase()] ?? null;
}

/** Nur Buchstaben und Ziffern, groß, höchstens 34 Zeichen. */
export function normalisiereIban(eingabe: string): string {
    return eingabe.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, IBAN_MAX_LAENGE);
}

/** „DE02 1203 0000 0000 2020 51“ */
export function formatIban(iban: string): string {
    return normalisiereIban(iban).replace(/(.{4})(?=.)/g, '$1 ');
}

/** Prüfziffer nach ISO 13616: erste vier Zeichen ans Ende, Buchstaben als Zahlen, Rest bei 97 ist 1. */
function pruefzifferStimmt(iban: string): boolean {
    const umgestellt = iban.slice(4) + iban.slice(0, 4);
    let rest = 0;
    for (const zeichen of umgestellt) {
        const wert = zeichen >= 'A' ? String(zeichen.charCodeAt(0) - 55) : zeichen;
        for (const ziffer of wert) rest = (rest * 10 + Number(ziffer)) % 97;
    }
    return rest === 1;
}

/** Fehlermeldung zur IBAN oder `null`, wenn sie stimmt. */
export function pruefeIban(eingabe: string): string | null {
    const iban = normalisiereIban(eingabe);
    if (!iban) return IBAN_FEHLT;
    if (!/^[A-Z]{2}/.test(iban)) return 'Die IBAN beginnt mit dem Länderkürzel, z. B. DE.';
    const land = ibanLand(iban.slice(0, 2));
    if (land && iban.length !== land.laenge) {
        return `Eine IBAN aus ${land.name} hat ${land.laenge} Zeichen, hier sind es ${iban.length}.`;
    }
    if (!/^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$/.test(iban)) return 'Die IBAN ist ungültig. Bitte prüfe die Eingabe.';
    if (!pruefzifferStimmt(iban)) return 'Die Prüfziffer stimmt nicht. Bitte vergleiche die IBAN Zeichen für Zeichen.';
    return null;
}

/** BIC ohne Leerzeichen, groß. */
export function normalisiereBic(eingabe: string): string {
    return eingabe.toUpperCase().replace(/\s/g, '');
}

/** Fehlermeldung zum BIC oder `null`; ein leerer BIC ist erlaubt. */
export function pruefeBic(eingabe: string): string | null {
    const bic = normalisiereBic(eingabe);
    if (!bic) return null;
    return /^[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?$/.test(bic) ? null : BIC_FEHLER;
}
