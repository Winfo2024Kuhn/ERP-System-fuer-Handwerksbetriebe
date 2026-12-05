/** Ansagen für Screenreader und Beschriftung der Griffe beim Verschieben. DSGVO: nur Dummy-Daten. */
import { describe, expect, it } from 'vitest';
import type { Active, Over } from '@dnd-kit/core';
import { griffBeschriftung, kartenName, ZIEH_ANLEITUNG, ziehAnsagen } from './ziehAnsagen';
import { abschnittsAbwurfId } from './blockVerschieben';
import type { DocBlock } from './types';

const BLOECKE: DocBlock[] = [
    { id: 's', type: 'SERVICE', title: 'Mauerwerk erstellen' },
    { id: 'lang', type: 'SERVICE', title: 'Geländer aus Edelstahl V4A montieren, inklusive Befestigung und Abdeckkappen' },
    { id: 't', type: 'TEXT', content: '<p>Hinweis</p>' },
    { id: 'a', type: 'SECTION_HEADER', sectionLabel: 'Rohbau', children: [] },
];
const finde = (id: string) => BLOECKE.find(b => b.id === id);
const aktiv = (id: string) => ({ id }) as unknown as Active;
const ueber = (id: string) => ({ id }) as unknown as Over;

describe('kartenName / griffBeschriftung', () => {
    it('nennt Art und kurzen Titel', () => {
        expect(kartenName(BLOECKE[0])).toBe('Leistung „Mauerwerk erstellen“');
        expect(kartenName(BLOECKE[1])).toBe('Leistung');
        expect(kartenName(BLOECKE[2])).toBe('Textbaustein');
        expect(kartenName(BLOECKE[3])).toBe('Bauabschnitt „Rohbau“');
        expect(griffBeschriftung(BLOECKE[2])).toBe('Textbaustein verschieben');
    });
});

describe('ziehAnsagen', () => {
    const ansagen = ziehAnsagen(finde);

    it('sagt Aufnehmen, Ziel, Ablegen und Abbrechen auf Deutsch an', () => {
        expect(ansagen.onDragStart({ active: aktiv('t') })).toBe('Textbaustein aufgenommen.');
        expect(ansagen.onDragOver({ active: aktiv('t'), over: ueber('s') }))
            .toBe('Textbaustein über Leistung „Mauerwerk erstellen“.');
        expect(ansagen.onDragOver({ active: aktiv('t'), over: ueber(abschnittsAbwurfId('a')) }))
            .toBe('Textbaustein über Bauabschnitt „Rohbau“, landet am Ende.');
        expect(ansagen.onDragOver({ active: aktiv('t'), over: null })).toBe('Textbaustein ist über keiner Ablagestelle.');
        expect(ansagen.onDragEnd({ active: aktiv('t'), over: ueber('s') }))
            .toBe('Textbaustein bei Leistung „Mauerwerk erstellen“ losgelassen.');
        expect(ansagen.onDragEnd({ active: aktiv('t'), over: null })).toBe('Textbaustein losgelassen, nichts verschoben.');
        expect(ansagen.onDragCancel({ active: aktiv('t'), over: null })).toBe('Verschieben abgebrochen.');
    });

    it('hat eine Anleitung für die Tastatur', () => {
        expect(ZIEH_ANLEITUNG.draggable).toMatch(/Leertaste/);
    });
});
