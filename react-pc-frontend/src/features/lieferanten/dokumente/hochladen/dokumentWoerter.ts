/** Arten eines Lieferanten-Dokuments, in der Reihenfolge der Auswahl. */
export const DOKUMENT_TYPEN = [
    { value: 'RECHNUNG', label: 'Rechnung' },
    { value: 'ANGEBOT', label: 'Angebot' },
    { value: 'AUFTRAGSBESTAETIGUNG', label: 'Auftragsbestätigung' },
    { value: 'LIEFERSCHEIN', label: 'Lieferschein' },
    { value: 'WERKSTOFFZEUGNIS', label: 'Werkstoffzeugnis' },
    { value: 'GUTSCHRIFT', label: 'Gutschrift' },
    { value: 'SONSTIG', label: 'Sonstiges' },
];

/** „Rechnung“, „Lieferschein“ … Unbekanntes heißt „Dokument“. */
export const dokumentTypLabel = (typ: string) =>
    typ === 'SONSTIG' ? 'Dokument' : DOKUMENT_TYPEN.find((t) => t.value === typ)?.label ?? 'Dokument';

/** „Rechnungsnummer“ bei einer Rechnung, sonst „Nummer“; ebenso beim Datum. */
export const nummerWort = (typ: string) => typ === 'RECHNUNG' ? 'Rechnungsnummer' : 'Nummer';
export const datumWort = (typ: string) => typ === 'RECHNUNG' ? 'Rechnungsdatum' : 'Datum';
