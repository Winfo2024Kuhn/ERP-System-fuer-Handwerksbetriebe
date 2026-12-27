/** Stunden mit genau einer Nachkommastelle, z. B. „168,0h“. */
export const stundenText = (stunden: number): string =>
    `${stunden.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}h`;

/** Wie {@link stundenText}, Plusstunden mit Vorzeichen: „+8,0h“, „-2,5h“. */
export const saldoText = (stunden: number): string => `${stunden >= 0 ? '+' : ''}${stundenText(stunden)}`;
