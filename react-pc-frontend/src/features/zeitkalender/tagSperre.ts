/** Wer darf einen Tag im Zeitkalender ändern? Reine Regeln, die Prüfung selbst macht der Server. */

/** Antwort von `/api/zeitverwaltung/zeitkorrektur-regel`, schon für den angemeldeten Benutzer berechnet. */
export interface ZeitkorrekturRegel {
    /** Heutiger Tag laut Server (Deutschland), `yyyy-MM-dd`. Nie aus der Uhr des Browsers. */
    heute: string;
    nurHeute: boolean;
}

/** Warum ein Tag nur zum Ansehen offen ist. */
export type TagSperre = 'MONAT_ABGESCHLOSSEN' | 'NICHT_HEUTE' | 'REGEL_LAEDT' | 'REGEL_FEHLER';

export interface RegelStand {
    istAdmin: boolean;
    regel: ZeitkorrekturRegel | null;
    laedt: boolean;
    fehler: boolean;
}

/** Grund, warum der Tag gesperrt ist, oder `null`. Im Zweifel gesperrt. Abgeschlossene Monate prüft der Aufrufer vorher. */
export function tagSperre({ istAdmin, regel, laedt, fehler, datum }: RegelStand & { datum: string }): TagSperre | null {
    if (istAdmin) return null;
    if (fehler) return 'REGEL_FEHLER';
    // Auch während des Neuladens: der Grund soll nicht flackern.
    if (regel?.nurHeute && datum !== regel.heute) return 'NICHT_HEUTE';
    return laedt || !regel ? 'REGEL_LAEDT' : null;
}

/** Satz im Seitenkopf: Was passiert beim Doppelklick, und was darf der Benutzer ändern? */
export function kalenderHinweis({ istAdmin, regel, fehler }: RegelStand): string {
    if (istAdmin) return 'Doppelklick auf einen Tag, um Zeiten zu bearbeiten';
    if (fehler) return 'Ob du Zeiten ändern darfst, konnte nicht geprüft werden. Tage öffnen sich nur zum Ansehen, bis „Neu laden“ klappt.';
    if (!regel) return 'Doppelklick auf einen Tag öffnet seine Zeiten.';
    return regel.nurHeute
        ? 'Doppelklick auf einen Tag öffnet seine Zeiten. Ändern kannst du nur Zeiten von heute.'
        : 'Doppelklick auf einen Tag, um Zeiten zu bearbeiten';
}
