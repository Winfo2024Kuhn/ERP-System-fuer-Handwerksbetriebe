const NOMEN = {
    mails: ['Nachricht', 'Nachrichten'],
    entwuerfe: ['Entwurf', 'Entwürfe'],
    treffer: ['Treffer', 'Treffer'],
} as const;

/**
 * Zähler unter der Mailliste. `gesamt` ist die Zahl des Servers für den Ordner; bei Suche und „Ungelesen“
 * wäre sie irreführend und wird als `null` übergeben.
 */
export function listenFussText({ sichtbar, gesamt, art }: { sichtbar: number; gesamt: number | null; art: keyof typeof NOMEN }): string {
    const nomen = NOMEN[art][sichtbar === 1 ? 0 : 1];
    return gesamt != null && gesamt > sichtbar ? `${sichtbar} von ${gesamt} ${nomen}` : `${sichtbar} ${nomen}`;
}
