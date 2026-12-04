/**
 * Ziehen und Ablegen im Dokumenteditor: was beim Loslassen passiert.
 * Die Events sind von Hand gebaut (Maus mit Zeigerhöhe, Tastatur ohne).
 * DSGVO: nur Dummy-Daten.
 */
import { describe, expect, it, vi } from 'vitest';
import { act, renderHook } from '@testing-library/react';
import type { DragEndEvent, DragStartEvent } from '@dnd-kit/core';
import { useBlockZiehen } from './useBlockZiehen';
import { CLOSURE_BLOCK_ID as Z } from './blockOps';
import type { AenderungsAuftrag, DokumentStand } from './useDokumentVerlauf';
import type { DocBlock } from './types';

const bloecke = (): DocBlock[] => [
    { id: 'V', type: 'TEXT', content: '<p>Vortext</p>', textbausteinRolle: 'VOR' },
    { id: 'T0', type: 'TEXT', content: '<p>Hinweis</p>' },
    { id: 'S1', type: 'SERVICE', title: 'Mauerwerk', quantity: 1, price: 10 },
    { id: 'A', type: 'SECTION_HEADER', sectionLabel: 'Rohbau', children: [
        { id: 'C1', type: 'SERVICE', title: 'Beton', quantity: 1, price: 10 },
        { id: 'C2', type: 'TEXT', content: '<p>Statik</p>' },
    ] },
    { id: Z, type: 'CLOSURE' },
];

const rechteck = (top: number, height = 50) => ({ top, height, left: 0, width: 400, bottom: top + height, right: 400 });

interface EventDaten {
    aktiv: string;
    ueber: string | null;
    ueberTop?: number;
    deltaY: number;
    /** Maus: Höhe beim Greifen. Ohne Angabe: Tastatur. */
    greifY?: number;
    /** Tastatur: wo die gezogene Karte jetzt steht. */
    kartenTop?: number;
}

function ende({ aktiv, ueber, ueberTop = 100, deltaY, greifY, kartenTop = ueberTop }: EventDaten): DragEndEvent {
    const activatorEvent = greifY === undefined
        ? new KeyboardEvent('keydown', { key: ' ' })
        : new MouseEvent('pointerdown', { clientY: greifY });
    return {
        active: { id: aktiv, data: { current: {} }, rect: { current: { initial: rechteck(0), translated: rechteck(kartenTop) } } },
        over: ueber === null ? null : { id: ueber, rect: rechteck(ueberTop), data: { current: {} }, disabled: false },
        delta: { x: 0, y: deltaY },
        activatorEvent,
        collisions: null,
    } as unknown as DragEndEvent;
}

function richteEin(isLocked = false) {
    const stand = bloecke();
    const aendern = vi.fn<(auftrag: AenderungsAuftrag) => boolean>(() => true);
    const warnen = vi.fn<(meldung: string) => void>();
    const blocksRef = { current: stand };
    const { result } = renderHook(() => useBlockZiehen({ blocks: stand, blocksRef, isLocked, aendern, warnen }));
    const lasseLos = (daten: EventDaten) => act(() => result.current.handler.onDragEnd(ende(daten)));
    const ergebnis = () => aendern.mock.calls[0][0].berechne({ blocks: stand } as DokumentStand).blocks!;
    return { result, aendern, warnen, lasseLos, ergebnis };
}

const ids = (blocks: DocBlock[]) => blocks.map(b => b.id);
const kinder = (blocks: DocBlock[]) => ids(blocks.find(b => b.id === 'A')!.children!);

describe('useBlockZiehen – Maus', () => {
    it('legt einen Textbaustein hinter die Leistung im Bauabschnitt (ein Schritt mit Ziel im Abschnitt)', () => {
        const { aendern, lasseLos, ergebnis } = richteEin();
        // Gegriffen bei 20, losgelassen bei 140: untere Hälfte der Karte (100..150).
        lasseLos({ aktiv: 'T0', ueber: 'C1', greifY: 20, deltaY: 120 });
        expect(aendern).toHaveBeenCalledTimes(1);
        expect(aendern.mock.calls[0][0]).toMatchObject({
            bezeichnung: 'Textbaustein verschoben',
            buendelSchluessel: null,
            ziel: { blockId: 'T0', sectionId: 'A' },
        });
        expect(kinder(ergebnis())).toEqual(['C1', 'T0', 'C2']);
        expect(ids(ergebnis())).toEqual(['V', 'S1', 'A', Z]);
    });

    it('obere Hälfte der Karte: davor', () => {
        const { lasseLos, ergebnis } = richteEin();
        lasseLos({ aktiv: 'T0', ueber: 'C1', greifY: 20, deltaY: 90 });
        expect(kinder(ergebnis())).toEqual(['T0', 'C1', 'C2']);
    });

    it('holt eine Karte aus dem Abschnitt auf die oberste Ebene (Ziel ohne Abschnitt)', () => {
        const { aendern, lasseLos, ergebnis } = richteEin();
        lasseLos({ aktiv: 'C2', ueber: 'S1', greifY: 300, deltaY: -190 });
        expect(aendern.mock.calls[0][0].ziel).toEqual({ blockId: 'C2' });
        expect(ids(ergebnis())).toEqual(['V', 'T0', 'C2', 'S1', 'A', Z]);
    });
});

describe('useBlockZiehen – Tastatur', () => {
    // Die Tastatur richtet die Karte an der Ober- bzw. Unterkante des Ziels aus:
    // bei gleich hohen Karten liegen beide Mitten aufeinander.
    it('Pfeil runter legt hinter das Ziel', () => {
        const { lasseLos, ergebnis } = richteEin();
        lasseLos({ aktiv: 'T0', ueber: 'S1', deltaY: 60 });
        expect(ids(ergebnis())).toEqual(['V', 'S1', 'T0', 'A', Z]);
    });

    it('Pfeil hoch legt vor das Ziel', () => {
        const { lasseLos, ergebnis } = richteEin();
        lasseLos({ aktiv: 'S1', ueber: 'T0', deltaY: -60 });
        expect(ids(ergebnis())).toEqual(['V', 'S1', 'T0', 'A', Z]);
    });

    it('scrollt die Liste mit, bleibt die Verschiebung 0: es zählt die Reihenfolge, nicht die Strecke', () => {
        const { lasseLos, ergebnis } = richteEin();
        lasseLos({ aktiv: 'C1', ueber: 'C2', deltaY: 0 });
        expect(kinder(ergebnis())).toEqual(['C2', 'C1']);
    });

    it('kommt im Bauabschnitt bis ans Ende', () => {
        const { lasseLos, ergebnis } = richteEin();
        lasseLos({ aktiv: 'C1', ueber: 'C2', deltaY: 60 });
        expect(kinder(ergebnis())).toEqual(['C2', 'C1']);
    });
});

describe('useBlockZiehen – Regeln', () => {
    it('Standardtexte bleiben draußen: Meldung, kein Verlaufsschritt', () => {
        const { aendern, warnen, lasseLos } = richteEin();
        lasseLos({ aktiv: 'V', ueber: 'C1', greifY: 20, deltaY: 120 });
        expect(aendern).not.toHaveBeenCalled();
        expect(warnen).toHaveBeenCalledWith('In einen Bauabschnitt passen nur Leistungen und eigene Textbausteine.');
    });

    it('Leistung hinter den Abschluss: Meldung', () => {
        const { aendern, warnen, lasseLos } = richteEin();
        lasseLos({ aktiv: 'S1', ueber: Z, greifY: 20, deltaY: 120 });
        expect(aendern).not.toHaveBeenCalled();
        expect(warnen).toHaveBeenCalledWith('Leistungen und Bauabschnitte müssen vor dem Abschluss bleiben.');
    });

    it('auf sich selbst oder ins Leere: nichts', () => {
        const { aendern, warnen, lasseLos } = richteEin();
        lasseLos({ aktiv: 'T0', ueber: 'T0', greifY: 20, deltaY: 5 });
        lasseLos({ aktiv: 'T0', ueber: null, greifY: 20, deltaY: 500 });
        expect(aendern).not.toHaveBeenCalled();
        expect(warnen).not.toHaveBeenCalled();
    });

    it('gesperrtes Dokument: nichts', () => {
        const { aendern, lasseLos } = richteEin(true);
        lasseLos({ aktiv: 'T0', ueber: 'C1', greifY: 20, deltaY: 120 });
        expect(aendern).not.toHaveBeenCalled();
    });

    it('Start setzt die gezogene Karte, Loslassen räumt auf', () => {
        const { result, lasseLos } = richteEin();
        act(() => result.current.handler.onDragStart({ active: { id: 'C2' } } as unknown as DragStartEvent));
        expect(result.current.zustand.aktivId).toBe('C2');
        expect(result.current.aktivBlock?.id).toBe('C2');
        lasseLos({ aktiv: 'C2', ueber: null, deltaY: 0 });
        expect(result.current.zustand.aktivId).toBeNull();
    });
});
