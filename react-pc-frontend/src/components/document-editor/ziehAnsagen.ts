import type { Announcements, ScreenReaderInstructions } from '@dnd-kit/core';
import { htmlZuEinzeiler } from '../../lib/htmlSanitizer';
import { abschnittAusAbwurfId, VERBOTS_MELDUNGEN } from './blockVerschieben';
import type { Ablagestelle } from './tastaturStellen';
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
    draggable: 'Zum Verschieben die Leertaste drücken. Jeder Pfeil nach oben oder unten rückt die Karte einen Platz weiter. Mit der Leertaste ablegen, mit Escape abbrechen.',
};

/** So viel vom Text eines Textbausteins nennt die Ansage. */
const MAX_TEXTANFANG = 30;

/** Anfang eines Textbausteins als Klartext, ohne Satzzeichen am Ende, lange Texte am Wortende gekürzt. */
function textAnfang(html: string | undefined): string {
    const text = htmlZuEinzeiler(html);
    if (text.length <= MAX_TEXTANFANG) return text.replace(/[.,;:!?]+$/, '');
    const anfang = text.slice(0, MAX_TEXTANFANG);
    const wortEnde = anfang.lastIndexOf(' ');
    return wortEnde > 0 ? `${anfang.slice(0, wortEnde)} …` : `${anfang}…`;
}

/** Name in den Ansagen: wie am Griff, Textbausteine zusätzlich mit ihrem Anfang (sonst hießen alle gleich). */
export function ansageName(block: DocBlock | undefined): string {
    if (block?.type !== 'TEXT') return kartenName(block);
    const anfang = textAnfang(block.content);
    return anfang ? `Textbaustein „${anfang}“` : 'Textbaustein';
}

/** Stand beim Verschieben per Tastatur. */
export interface TastaturStand {
    /** Gewählte Stelle, `null` = eigener Platz. */
    stelle: Ablagestelle | null;
    /** Kam schon ein Pfeil? */
    bewegt: boolean;
    /** Abgelegt oder abgebrochen: Was dnd-kit danach noch meldet, wird nicht mehr angesagt. */
    beendet: boolean;
}

/**
 * Ansagen für Screenreader beim Verschieben (dnd-kit spricht sonst Englisch).
 * `tastatur` liefert beim Verschieben per Tastatur den Stand, mit der Maus `null`.
 * Per Tastatur nennt die Ansage die Stelle genau („vor …“, „hinter …“).
 */
export function ziehAnsagen(
    finde: (id: string) => DocBlock | undefined,
    tastatur: () => TastaturStand | null,
): Announcements {
    const name = (id: string | number) => ansageName(finde(String(id)));
    const ziel = (id: string | number) => {
        const abschnitt = abschnittAusAbwurfId(String(id));
        return abschnitt !== null ? `${name(abschnitt)}, landet am Ende` : name(id);
    };
    const stelleText = ({ ueberId, danach }: Ablagestelle) => {
        const abschnitt = abschnittAusAbwurfId(ueberId);
        if (abschnitt !== null) return `am Ende von ${name(abschnitt)}`;
        return `${danach ? 'hinter' : 'vor'} ${name(ueberId)}`;
    };
    const tastaturText = (aktivId: string | number, stand: TastaturStand) => {
        // Eine verspätete Bewegung (Nachscrollen) überschriebe sonst „losgelassen“.
        if (stand.beendet) return undefined;
        if (stand.stelle?.verboten) {
            return `${name(aktivId)} ${stelleText(stand.stelle)}. Hier nicht möglich: ${VERBOTS_MELDUNGEN[stand.stelle.verboten]}`;
        }
        if (stand.stelle) return `${name(aktivId)} ${stelleText(stand.stelle)}.`;
        return stand.bewegt ? `${name(aktivId)} wieder am alten Platz.` : `${name(aktivId)} aufgenommen.`;
    };
    return {
        onDragStart: ({ active }) => `${name(active.id)} aufgenommen.`,
        onDragMove: ({ active }) => {
            const stand = tastatur();
            return stand ? tastaturText(active.id, stand) : undefined;
        },
        onDragOver: ({ active, over }) => {
            const stand = tastatur();
            if (stand) return tastaturText(active.id, stand);
            return over
                ? `${name(active.id)} über ${ziel(over.id)}.`
                : `${name(active.id)} ist über keiner Ablagestelle.`;
        },
        onDragEnd: ({ active, over }) => {
            const stand = tastatur();
            if (stand?.stelle?.verboten) {
                return `${name(active.id)} losgelassen, nichts verschoben. ${VERBOTS_MELDUNGEN[stand.stelle.verboten]}`;
            }
            if (stand?.stelle) return `${name(active.id)} ${stelleText(stand.stelle)} losgelassen.`;
            return over && !stand
                ? `${name(active.id)} bei ${ziel(over.id)} losgelassen.`
                : `${name(active.id)} losgelassen, nichts verschoben.`;
        },
        onDragCancel: () => 'Verschieben abgebrochen.',
    };
}
