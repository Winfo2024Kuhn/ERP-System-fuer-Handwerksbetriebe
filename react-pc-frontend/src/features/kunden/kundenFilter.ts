export interface KundenFilter {
    q: string;
    nummer: string;
    ort: string;
    typ: string;
    /** 'true' = nur gesperrte Kunden (nur Admins), sonst leer. */
    gesperrte: string;
}

export const LEERE_FILTER: KundenFilter = { q: '', nummer: '', ort: '', typ: '', gesperrte: '' };

export const TYP_OPTIONS = [
    { value: '', label: 'Alle (Kunden & Anfrager)' },
    { value: 'KUNDE', label: 'Nur Kunden (mit Projekt)' },
    { value: 'ANFRAGER', label: 'Nur Anfrager (ohne Projekt)' },
];

/** Kunden je Seite in der Übersicht. */
export const KUNDEN_SEITE = 12;
