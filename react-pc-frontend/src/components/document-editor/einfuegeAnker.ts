import { insertAtAnchor, insertBeforeNachtexte, insertIntoSection } from './blockOps';
import type { DocBlock } from './types';

/**
 * Zielposition fuer das Einfuegen eines neuen Blocks. Wird vor dem Oeffnen
 * eines Auswahlfensters gesetzt; beim Schliessen auf den Standard zurueckgesetzt.
 *  - 'between-nach': zwischen Vor- und Nachtexte (Standard fuer die Kopfleiste)
 *  - 'after':        direkt unterhalb des angegebenen Anker-Blocks
 *  - 'in-section':   als letztes Kind im angegebenen Bauabschnitt
 */
export type InsertAnchor =
    | { kind: 'between-nach' }
    | { kind: 'after'; id: string }
    | { kind: 'in-section'; sectionId: string };

export const DEFAULT_ANCHOR: InsertAnchor = { kind: 'between-nach' };

export function applyInsert(prev: DocBlock[], block: DocBlock, anchor: InsertAnchor): DocBlock[] {
    switch (anchor.kind) {
        case 'between-nach':
            return insertBeforeNachtexte(prev, block);
        case 'after':
            return insertAtAnchor(prev, block, anchor.id);
        case 'in-section':
            return insertIntoSection(prev, block, anchor.sectionId);
    }
}

/**
 * Anker fuer das naechste Einfuegen aus demselben offenen Fenster: „unter X“
 * rueckt auf den zuletzt eingefuegten Block weiter, damit mehrere Eintraege in
 * Klick-Reihenfolge landen. Standard und Bauabschnitt haengen ohnehin hinten an.
 */
export function folgeAnker(anchor: InsertAnchor, eingefuegtId: string): InsertAnchor {
    return anchor.kind === 'after' ? { kind: 'after', id: eingefuegtId } : anchor;
}
