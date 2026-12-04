/**
 * Vitest-Suite fuer die Einfuege-Anker beim mehrfachen Einfuegen aus einem offenen Auswahlfenster.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { describe, expect, it } from 'vitest';
import { applyInsert, DEFAULT_ANCHOR, folgeAnker, type InsertAnchor } from './einfuegeAnker';
import type { DocBlock } from './types';

const leistung = (id: string): DocBlock => ({ id, type: 'SERVICE', title: id, quantity: 1, unit: 'Stk', price: 1 });

describe('folgeAnker', () => {
    it('rückt beim Anker „unter X“ auf den zuletzt eingefügten Block weiter', () => {
        expect(folgeAnker({ kind: 'after', id: 'a' }, 'neu')).toEqual({ kind: 'after', id: 'neu' });
    });

    it('behält „in den Bauabschnitt“ und den Standard bei, weil beide hinten anhängen', () => {
        const abschnitt: InsertAnchor = { kind: 'in-section', sectionId: 's' };
        expect(folgeAnker(abschnitt, 'neu')).toBe(abschnitt);
        expect(folgeAnker(DEFAULT_ANCHOR, 'neu')).toBe(DEFAULT_ANCHOR);
    });

    it('fügt mehrere Leistungen unter einem Anker in Klick-Reihenfolge ein', () => {
        let blocks = [leistung('a'), leistung('z')];
        let anker: InsertAnchor = { kind: 'after', id: 'a' };
        for (const id of ['n1', 'n2', 'n3']) {
            blocks = applyInsert(blocks, leistung(id), anker);
            anker = folgeAnker(anker, id);
        }
        expect(blocks.map(b => b.id)).toEqual(['a', 'n1', 'n2', 'n3', 'z']);
    });
});
