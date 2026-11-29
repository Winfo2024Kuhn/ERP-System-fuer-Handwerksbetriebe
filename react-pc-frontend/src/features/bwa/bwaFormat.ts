import type { BwaDokumentArt, BwaKostengruppe, BwaZeilenQuelle } from './bwaTypen';

/** Anzeige-Texte rund um die BWA. Ohne React, einzeln getestet. */

const MONATE = ['Januar', 'Februar', 'März', 'April', 'Mai', 'Juni', 'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember'];

export function monatName(monat: number): string {
    return MONATE[monat - 1] ?? String(monat);
}

/** „September 2026“, ohne Monat nur „2026“. */
export function monatJahrText(monat: number | null, jahr: number): string {
    return monat ? `${monatName(monat)} ${jahr}` : String(jahr);
}

export function bwaTitel(bwa: { monat: number | null; jahr: number }): string {
    return bwa.monat ? `BWA ${monatJahrText(bwa.monat, bwa.jahr)}` : `BWA ${bwa.jahr} (ganzes Jahr)`;
}

/** Text der Lösch-Rückfrage: welche Datei, dass es endgültig ist und was mit einem E-Mail-Anhang passiert. */
export function bwaLoeschenText(bwa: { monat: number | null; jahr: number; originalDateiname: string | null; herkunft: string }): string {
    const name = bwa.originalDateiname ? `„${bwa.originalDateiname}“ (${bwaTitel(bwa)})` : bwaTitel(bwa);
    return `${name} wird mit allen Kostenzeilen gelöscht. Das lässt sich nicht rückgängig machen.`
        + (bwa.herkunft === 'EMAIL' ? ' Der Anhang in der E-Mail bleibt erhalten.' : '');
}

const DOKUMENT_ARTEN: Record<BwaDokumentArt, string> = {
    SUMMEN_SALDEN: 'Summen & Salden · zählt für den Stundensatz',
    AUSWERTUNG: 'Auswertung · nur abgelegt',
    UNBEKANNT: 'Unbekannt · zählt nicht',
};

export const dokumentArtText = (art: BwaDokumentArt): string => DOKUMENT_ARTEN[art] ?? art;

/** Auswahl der Dokumentart im Kopf des Zeilen-Dialogs. */
export const DOKUMENT_ART_OPTIONEN: { value: BwaDokumentArt; label: string }[] = [
    { value: 'SUMMEN_SALDEN', label: 'Summen- und Saldenliste (zählt für den Stundensatz)' },
    { value: 'AUSWERTUNG', label: 'Auswertung (nur ablegen)' },
    { value: 'UNBEKANNT', label: 'Unbekannt (zählt nicht)' },
];

export function leseQuelleText(quelle: BwaZeilenQuelle | null): string {
    if (quelle === 'LOKAL') return 'vom Server gelesen';
    if (quelle === 'KI') return 'von KI gelesen';
    if (quelle === 'HAND') return 'von Hand';
    return 'noch nicht gelesen';
}

export function zeilenQuelleText(quelle: BwaZeilenQuelle): string {
    return quelle === 'LOKAL' ? 'gelesen' : leseQuelleText(quelle);
}

export const KOSTENGRUPPEN: { value: BwaKostengruppe; label: string }[] = [
    { value: 'RAUM', label: 'Miete, Strom & Werkstatt' },
    { value: 'VERSICHERUNG_BEITRAG', label: 'Versicherungen & Beiträge' },
    { value: 'FAHRZEUG', label: 'Fahrzeuge' },
    { value: 'WERBUNG', label: 'Werbung' },
    { value: 'REISE', label: 'Reisekosten' },
    { value: 'INSTANDHALTUNG_WERKZEUG', label: 'Reparaturen & Werkzeug' },
    { value: 'BUERO_TELEFON', label: 'Büro, Telefon & Software' },
    { value: 'BERATUNG', label: 'Steuerberater & Buchhaltung' },
    { value: 'ABSCHREIBUNG', label: 'Abschreibungen (große Anschaffungen)' },
    { value: 'ZINSEN_BANK', label: 'Zinsen & Bankgebühren' },
    { value: 'SONSTIGES', label: 'Sonstige Kosten' },
];

/** Monate 1–12 plus „ganzes Jahr“ (leerer Wert = `monat: null`). */
export const MONAT_OPTIONEN: { value: string; label: string }[] = [
    { value: '', label: 'Ganzes Jahr (Jahreswerte)' },
    ...MONATE.map((name, i) => ({ value: String(i + 1), label: name })),
];

/** Jahre zur Auswahl: sechs zurück bis eins voraus, das Jahr der BWA immer dabei. */
export function jahrOptionen(jahr: number, aktuell = new Date().getFullYear()) {
    const jahre = new Set<number>([jahr]);
    for (let j = aktuell - 6; j <= aktuell + 1; j++) jahre.add(j);
    return [...jahre].sort((a, b) => b - a).map(j => ({ value: String(j), label: String(j) }));
}
