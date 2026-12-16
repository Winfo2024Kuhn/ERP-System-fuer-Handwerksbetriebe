/** Betrag in den Köpfen von Projekt und Anfrage: „1.234,50 €“, fehlender Wert als „0,00 €“. */
export function formatEuro(betrag?: number | null): string {
    return new Intl.NumberFormat('de-DE', { style: 'currency', currency: 'EUR' }).format(betrag || 0);
}
