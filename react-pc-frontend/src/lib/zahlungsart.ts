/**
 * Zahlungsarten auf Lieferantenrechnungen, wie die KI-Erkennung sie liefert
 * (siehe `DokumentAnalyseService`). Einzige Quelle für Werte und Beschriftungen
 * im Frontend: Auswahlliste beim Import, Schild in den Offenen Posten und
 * Hinweis „Beim Eingang als bezahlt markiert“ im Dokument-Dialog.
 */
export const ZAHLUNGSARTEN = [
    { value: 'VORAUSKASSE', label: 'Vorauskasse' },
    { value: 'SEPA_LASTSCHRIFT', label: 'SEPA-Lastschrift' },
    { value: 'KREDITKARTE', label: 'Kreditkarte' },
    { value: 'PAYPAL', label: 'PayPal' },
    { value: 'AMAZON_PAY', label: 'Amazon Pay' },
    { value: 'UEBERWEISUNG', label: 'Überweisung' },
    { value: 'BAR', label: 'Bar' },
    { value: 'SONSTIGE', label: 'Sonstige Zahlungsart' },
] as const;

const LABELS = new Map<string, string>(ZAHLUNGSARTEN.map(art => [art.value, art.label]));

/**
 * Beschriftung einer Zahlungsart. Bekannte Werte werden übersetzt, von Hand
 * eingetragener Text bleibt, wie er ist. Ohne Angabe: `null`.
 */
export function zahlungsartLabel(zahlungsart: string | null | undefined): string | null {
    const wert = zahlungsart?.trim();
    if (!wert) return null;
    return LABELS.get(wert) ?? wert;
}
