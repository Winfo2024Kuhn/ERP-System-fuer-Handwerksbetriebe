import type { Announcements, ScreenReaderInstructions } from '@dnd-kit/core';
import { abschnittAusAbwurfId } from './blockVerschieben';
import type { DocBlock } from './types';

/** Längere Titel lassen wir in Griff und Ansage weg, sonst wird es ein Satz. */
const MAX_TITEL = 40;

const mitTitel = (art: string, titel: string | undefined) => {
    const t = titel?.trim();
    return t && t.length <= MAX_TITEL ? `${art} „${t}“` : art;
};

/** „Leistung „Mauerwerk erstellen““, „Textbaustein“, „Bauabschnitt „Rohbau““ … */
export function kartenName(block: DocBlock | undefined): string {
    switch (block?.type) {
        case 'SERVICE': return mitTitel('Leistung', block.title);
        case 'TEXT': return 'Textbaustein';
        case 'SECTION_HEADER': return mitTitel('Bauabschnitt', block.sectionLabel);
        case 'SEPARATOR': return 'Trennlinie';
        case 'CLOSURE': return 'Abschluss';
        default: return 'Karte';
    }
}

/** Name des Griffs, z. B. „Textbaustein verschieben“. */
export function griffBeschriftung(block: DocBlock): string {
    return `${kartenName(block)} verschieben`;
}

export const ZIEH_ANLEITUNG: ScreenReaderInstructions = {
    draggable: 'Zum Verschieben die Leertaste drücken. Mit den Pfeiltasten die Stelle wählen, mit der Leertaste ablegen, mit Escape abbrechen.',
};

/** Ansagen für Screenreader beim Verschieben (dnd-kit spricht sonst Englisch). */
export function ziehAnsagen(finde: (id: string) => DocBlock | undefined): Announcements {
    const name = (id: string | number) => kartenName(finde(String(id)));
    const ziel = (id: string | number) => {
        const abschnitt = abschnittAusAbwurfId(String(id));
        return abschnitt !== null ? `${kartenName(finde(abschnitt))}, landet am Ende` : name(id);
    };
    return {
        onDragStart: ({ active }) => `${name(active.id)} aufgenommen.`,
        onDragOver: ({ active, over }) => over
            ? `${name(active.id)} über ${ziel(over.id)}.`
            : `${name(active.id)} ist über keiner Ablagestelle.`,
        onDragEnd: ({ active, over }) => over
            ? `${name(active.id)} bei ${ziel(over.id)} losgelassen.`
            : `${name(active.id)} losgelassen, nichts verschoben.`,
        onDragCancel: () => 'Verschieben abgebrochen.',
    };
}
