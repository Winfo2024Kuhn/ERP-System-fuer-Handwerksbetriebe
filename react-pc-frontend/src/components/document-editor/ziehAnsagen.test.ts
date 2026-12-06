/** Ansagen für Screenreader und Beschriftung der Griffe beim Verschieben. DSGVO: nur Dummy-Daten. */
import { describe, expect, it } from 'vitest';
import type { Active, Over } from '@dnd-kit/core';
import { ansageName, griffBeschriftung, kartenName, ZIEH_ANLEITUNG, ziehAnsagen, type TastaturStand } from './ziehAnsagen';
import { abschnittsAbwurfId } from './blockVerschieben';
import type { DocBlock } from './types';

const BLOECKE: DocBlock[] = [
    { id: 's', type: 'SERVICE', title: 'Mauerwerk erstellen' },
    { id: 'lang', type: 'SERVICE', title: 'Geländer aus Edelstahl V4A montieren, inklusive Befestigung und Abdeckkappen' },
    { id: 't', type: 'TEXT', content: '<p>Hinweis</p>' },
    { id: 'a', type: 'SECTION_HEADER', sectionLabel: 'Rohbau', children: [] },
    { id: 'z', type: 'CLOSURE' },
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

describe('ansageName', () => {
    it('nennt beim Textbaustein den Anfang des Textes, damit mehrere unterscheidbar sind', () => {
        expect(ansageName({ id: 'x', type: 'TEXT', content: '<p>Die Statik stellt der Bauherr.</p>' }))
            .toBe('Textbaustein „Die Statik stellt der Bauherr“');
        expect(ansageName({ id: 'x', type: 'TEXT', content: '<p>Anfahrt und Abfahrt werden nach Aufwand berechnet.</p><p>Mehr.</p>' }))
            .toBe('Textbaustein „Anfahrt und Abfahrt werden …“');
        expect(ansageName({ id: 'x', type: 'TEXT', content: '<p>Donaudampfschifffahrtsgesellschaftskapitänsmütze</p>' }))
            .toBe('Textbaustein „Donaudampfschifffahrtsgesellsc…“');
        expect(ansageName({ id: 'x', type: 'TEXT', content: '<p></p>' })).toBe('Textbaustein');
        expect(ansageName({ id: 'x', type: 'TEXT' })).toBe('Textbaustein');
    });

    it('zeigt HTML im Text nur als Text', () => {
        expect(ansageName({ id: 'x', type: 'TEXT', content: '<img src=x onerror=alert(1)><script>alert(2)</script>Hinweis' }))
            .toBe('Textbaustein „alert(2) Hinweis“');
    });

    it('lässt die anderen Karten wie am Griff', () => {
        expect(ansageName(BLOECKE[0])).toBe('Leistung „Mauerwerk erstellen“');
        expect(ansageName(BLOECKE[3])).toBe('Bauabschnitt „Rohbau“');
        expect(ansageName(undefined)).toBe('Karte');
    });
});

describe('ziehAnsagen – Maus', () => {
    const ansagen = ziehAnsagen(finde, () => null);

    it('sagt Aufnehmen, Ziel, Ablegen und Abbrechen auf Deutsch an', () => {
        expect(ansagen.onDragStart({ active: aktiv('t') })).toBe('Textbaustein „Hinweis“ aufgenommen.');
        expect(ansagen.onDragOver({ active: aktiv('t'), over: ueber('s') }))
            .toBe('Textbaustein „Hinweis“ über Leistung „Mauerwerk erstellen“.');
        expect(ansagen.onDragOver({ active: aktiv('t'), over: ueber(abschnittsAbwurfId('a')) }))
            .toBe('Textbaustein „Hinweis“ über Bauabschnitt „Rohbau“, landet am Ende.');
        expect(ansagen.onDragOver({ active: aktiv('t'), over: null })).toBe('Textbaustein „Hinweis“ ist über keiner Ablagestelle.');
        expect(ansagen.onDragEnd({ active: aktiv('t'), over: ueber('s') }))
            .toBe('Textbaustein „Hinweis“ bei Leistung „Mauerwerk erstellen“ losgelassen.');
        expect(ansagen.onDragEnd({ active: aktiv('t'), over: null })).toBe('Textbaustein „Hinweis“ losgelassen, nichts verschoben.');
        expect(ansagen.onDragCancel({ active: aktiv('t'), over: null })).toBe('Verschieben abgebrochen.');
    });

    it('sagt beim Bewegen der Maus nichts an (sonst spräche jede Bewegung)', () => {
        expect(ansagen.onDragMove?.({ active: aktiv('t'), over: ueber('s') })).toBeUndefined();
    });

    it('hat eine Anleitung für die Tastatur', () => {
        expect(ZIEH_ANLEITUNG.draggable).toMatch(/Leertaste/);
    });
});

describe('ziehAnsagen – Tastatur', () => {
    let stand: TastaturStand | null = null;
    const ansagen = ziehAnsagen(finde, () => stand);
    const beide = (over: Over | null) => {
        const text = ansagen.onDragOver({ active: aktiv('s'), over });
        // Wechselt nur vor/hinter derselben Karte, meldet dnd-kit kein neues Ziel: dann sagt es die Bewegung an.
        expect(ansagen.onDragMove?.({ active: aktiv('s'), over })).toBe(text);
        return text;
    };

    it('nennt die Stelle eindeutig: vor oder hinter welcher Karte', () => {
        stand = { stelle: { ueberId: 't', danach: true }, bewegt: true, beendet: false };
        // dnd-kit kann beim schnellen Tippen noch das alte Ziel melden: es zählt die gemerkte Stelle.
        expect(beide(ueber('lang'))).toBe('Leistung „Mauerwerk erstellen“ hinter Textbaustein „Hinweis“.');
        stand = { stelle: { ueberId: 'a', danach: false }, bewegt: true, beendet: false };
        expect(beide(ueber('a'))).toBe('Leistung „Mauerwerk erstellen“ vor Bauabschnitt „Rohbau“.');
        stand = { stelle: { ueberId: abschnittsAbwurfId('a'), danach: true }, bewegt: true, beendet: false };
        expect(beide(null)).toBe('Leistung „Mauerwerk erstellen“ am Ende von Bauabschnitt „Rohbau“.');
    });

    it('am eigenen Platz: erst „aufgenommen“, nach einem Pfeil „wieder am alten Platz“', () => {
        stand = { stelle: null, bewegt: false, beendet: false };
        expect(beide(ueber('s'))).toBe('Leistung „Mauerwerk erstellen“ aufgenommen.');
        stand = { stelle: null, bewegt: true, beendet: false };
        expect(beide(ueber('s'))).toBe('Leistung „Mauerwerk erstellen“ wieder am alten Platz.');
    });

    it('nach dem Ablegen sagt eine verspätete Bewegung nichts mehr an, sonst überschriebe sie „losgelassen“', () => {
        stand = { stelle: { ueberId: 't', danach: true }, bewegt: true, beendet: true };
        expect(ansagen.onDragMove?.({ active: aktiv('s'), over: ueber('t') })).toBeUndefined();
        expect(ansagen.onDragOver({ active: aktiv('s'), over: ueber('t') })).toBeUndefined();
        expect(ansagen.onDragEnd({ active: aktiv('s'), over: ueber('t') }))
            .toBe('Leistung „Mauerwerk erstellen“ hinter Textbaustein „Hinweis“ losgelassen.');
    });

    it('verbotene Stelle: nennt den Grund gleich beim Pfeil und beim Ablegen', () => {
        stand = { stelle: { ueberId: 'z', danach: true, verboten: 'SERVICE_AFTER_CLOSURE' }, bewegt: true, beendet: false };
        expect(beide(ueber('z'))).toBe(
            'Leistung „Mauerwerk erstellen“ hinter Abschluss. Hier nicht möglich: Leistungen und Bauabschnitte müssen vor dem Abschluss bleiben.');
        stand = { ...stand, beendet: true };
        expect(ansagen.onDragEnd({ active: aktiv('s'), over: ueber('z') })).toBe(
            'Leistung „Mauerwerk erstellen“ losgelassen, nichts verschoben. Leistungen und Bauabschnitte müssen vor dem Abschluss bleiben.');
    });

    it('sagt beim Ablegen dieselbe Stelle an', () => {
        stand = { stelle: { ueberId: 't', danach: false }, bewegt: true, beendet: false };
        expect(ansagen.onDragEnd({ active: aktiv('s'), over: ueber('t') }))
            .toBe('Leistung „Mauerwerk erstellen“ vor Textbaustein „Hinweis“ losgelassen.');
        stand = { stelle: { ueberId: abschnittsAbwurfId('a'), danach: true }, bewegt: true, beendet: false };
        expect(ansagen.onDragEnd({ active: aktiv('s'), over: null }))
            .toBe('Leistung „Mauerwerk erstellen“ am Ende von Bauabschnitt „Rohbau“ losgelassen.');
        stand = { stelle: null, bewegt: true, beendet: false };
        expect(ansagen.onDragEnd({ active: aktiv('s'), over: ueber('s') }))
            .toBe('Leistung „Mauerwerk erstellen“ losgelassen, nichts verschoben.');
    });
});
