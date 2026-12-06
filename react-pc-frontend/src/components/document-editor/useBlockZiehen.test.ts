/**
 * Ziehen und Ablegen im Dokumenteditor: was beim Loslassen passiert.
 * Die Events sind von Hand gebaut: die Maus mit Zeigerhöhe, die Tastatur über die
 * Pfeiltasten-Funktion des Tastatur-Sensors (eine Stelle je Pfeil).
 * DSGVO: nur Dummy-Daten.
 */
import { describe, expect, it, vi } from 'vitest';
import { act, renderHook } from '@testing-library/react';
import type { Active, CollisionDetection, DragEndEvent, DragStartEvent, KeyboardCoordinateGetter } from '@dnd-kit/core';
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
    /** Höhe des Zeigers beim Greifen. */
    greifY: number;
}

/** Loslassen mit der Maus. */
function ende({ aktiv, ueber, ueberTop = 100, deltaY, greifY }: EventDaten): DragEndEvent {
    return {
        active: { id: aktiv, data: { current: {} }, rect: { current: { initial: rechteck(0), translated: rechteck(ueberTop) } } },
        over: ueber === null ? null : { id: ueber, rect: rechteck(ueberTop), data: { current: {} }, disabled: false },
        delta: { x: 0, y: deltaY },
        activatorEvent: new MouseEvent('pointerdown', { clientY: greifY }),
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
    // Niedrige Leistung über zwei hohen Textbausteinen: Mit der alten Treffer-Ermittlung über
    // Kartenmitten sprang die Leistung bei einem Pfeil runter hinter den zweiten Textbaustein.
    const DREI_KINDER: DocBlock[] = [
        { id: 'C1', type: 'SERVICE', title: 'Beton', quantity: 1, price: 10 },
        { id: 'C2', type: 'TEXT', content: '<p>Statik</p>' },
        { id: 'C3', type: 'TEXT', content: '<p>Anfahrt</p>' },
    ];
    const RECHTECKE: Record<string, ReturnType<typeof rechteck>> = {
        V: rechteck(0), T0: rechteck(60), S1: rechteck(120), A: rechteck(180, 420),
        C1: rechteck(240, 99), C2: rechteck(349, 118), C3: rechteck(477, 118),
        [Z]: rechteck(610),
    };

    function tastatur(optionen: { kinder?: DocBlock[]; ohneRechteck?: string[]; abwurf?: ReturnType<typeof rechteck>; isLocked?: boolean } = {}) {
        const stand = bloecke().map(b => b.id === 'A' ? { ...b, children: optionen.kinder ?? DREI_KINDER } : b);
        const aendern = vi.fn<(auftrag: AenderungsAuftrag) => boolean>(() => true);
        const warnen = vi.fn<(meldung: string) => void>();
        const blocksRef = { current: stand };
        const { result } = renderHook(() => useBlockZiehen({ blocks: stand, blocksRef, isLocked: optionen.isLocked ?? false, aendern, warnen }));
        const droppableRects = new Map(Object.entries(RECHTECKE).filter(([id]) => !optionen.ohneRechteck?.includes(id)));
        if (optionen.abwurf) droppableRects.set('section-drop-A', optionen.abwurf);
        const taste = new KeyboardEvent('keydown', { key: ' ' });
        let aktivId = '';
        let koordinaten = { x: 40, y: 0 };

        const nimmAuf = (id: string) => {
            aktivId = id;
            koordinaten = { x: 40, y: RECHTECKE[id].top };
            act(() => result.current.handler.onDragStart({ active: { id }, activatorEvent: taste } as unknown as DragStartEvent));
        };
        const pfeil = (code: 'ArrowDown' | 'ArrowUp') => {
            const sensor = result.current.sensors.find(s => typeof s.options.coordinateGetter === 'function');
            const getter = sensor!.options.coordinateGetter as KeyboardCoordinateGetter;
            let neu: ReturnType<KeyboardCoordinateGetter>;
            act(() => {
                neu = getter(new KeyboardEvent('keydown', { code }), {
                    active: aktivId,
                    currentCoordinates: koordinaten,
                    context: { droppableRects },
                } as unknown as Parameters<KeyboardCoordinateGetter>[1]);
            });
            if (neu) koordinaten = neu;
            return neu;
        };
        /** Ablegen; `ueber` ist, was dnd-kit gerade als Ziel meldet (beim schnellen Tippen noch das alte). */
        const legeAb = (ueber: string | null = null) => act(() => result.current.handler.onDragEnd({
            active: { id: aktivId, data: { current: {} }, rect: { current: { initial: null, translated: null } } },
            over: ueber === null ? null : { id: ueber, rect: RECHTECKE[ueber], data: { current: {} }, disabled: false },
            delta: { x: 0, y: 0 },
            activatorEvent: taste,
            collisions: null,
        } as unknown as DragEndEvent));
        const treffer = () => result.current.kollision({
            active: { id: aktivId },
            pointerCoordinates: null,
            droppableContainers: [...droppableRects.keys()].map(id => ({ id })),
        } as unknown as Parameters<CollisionDetection>[0]).map(t => t.id);
        const ergebnisKinder = () => kinder(aendern.mock.calls[0][0].berechne({ blocks: stand } as DokumentStand).blocks!);
        const ergebnisOben = () => ids(aendern.mock.calls[0][0].berechne({ blocks: stand } as DokumentStand).blocks!);
        return { result, aendern, warnen, nimmAuf, pfeil, legeAb, treffer, ergebnisKinder, ergebnisOben };
    }

    it('ein Pfeil runter ist genau ein Platz, auch wenn die Leistung niedriger ist als die Textbausteine', () => {
        const t = tastatur();
        t.nimmAuf('C1');
        t.pfeil('ArrowDown');
        expect(t.result.current.zustand).toEqual({ aktivId: 'C1', ueberId: 'C2', danach: true, zielBehaelter: 'A' });
        expect(t.treffer()).toEqual(['C2']);
        t.legeAb('C2');
        expect(t.ergebnisKinder()).toEqual(['C2', 'C1', 'C3']);
        expect(t.aendern.mock.calls[0][0]).toMatchObject({ bezeichnung: 'Position verschoben', ziel: { blockId: 'C1', sectionId: 'A' } });
    });

    it('zwei Pfeile runter sind zwei Plätze, ein Pfeil hoch nimmt einen zurück', () => {
        const zwei = tastatur();
        zwei.nimmAuf('C1');
        zwei.pfeil('ArrowDown');
        zwei.pfeil('ArrowDown');
        zwei.legeAb('C3');
        expect(zwei.ergebnisKinder()).toEqual(['C2', 'C3', 'C1']);

        const zurueck = tastatur();
        zurueck.nimmAuf('C1');
        zurueck.pfeil('ArrowDown');
        zurueck.pfeil('ArrowDown');
        zurueck.pfeil('ArrowUp');
        zurueck.legeAb('C2');
        expect(zurueck.ergebnisKinder()).toEqual(['C2', 'C1', 'C3']);
    });

    it('Pfeil hoch legt einen Platz weiter oben ab', () => {
        const t = tastatur();
        t.nimmAuf('C3');
        t.pfeil('ArrowUp');
        expect(t.result.current.zustand).toMatchObject({ ueberId: 'C2', danach: false });
        t.legeAb('C2');
        expect(t.ergebnisKinder()).toEqual(['C1', 'C3', 'C2']);
    });

    it('schnelles Tippen: es zählt die gewählte Stelle, nicht das Ziel, das dnd-kit noch meldet', () => {
        const t = tastatur();
        t.nimmAuf('C1');
        t.pfeil('ArrowDown');
        t.legeAb('C1');
        expect(t.ergebnisKinder()).toEqual(['C2', 'C1', 'C3']);
    });

    it('aufnehmen und gleich ablegen verschiebt nichts', () => {
        const t = tastatur();
        t.nimmAuf('C1');
        expect(t.treffer()).toEqual(['C1']);
        expect(t.result.current.zustand).toEqual({ aktivId: 'C1', ueberId: null, danach: false, zielBehaelter: null });
        t.legeAb('C1');
        expect(t.aendern).not.toHaveBeenCalled();
        expect(t.warnen).not.toHaveBeenCalled();
    });

    it('hin und zurück: wieder am alten Platz, nichts verschoben', () => {
        const t = tastatur();
        t.nimmAuf('C2');
        t.pfeil('ArrowDown');
        t.pfeil('ArrowUp');
        expect(t.treffer()).toEqual(['C2']);
        expect(t.result.current.zustand.ueberId).toBeNull();
        t.legeAb('C2');
        expect(t.aendern).not.toHaveBeenCalled();
    });

    it('am Ende der Liste bleibt die Karte stehen', () => {
        const t = tastatur();
        t.nimmAuf('S1');
        for (let i = 0; i < 12; i++) t.pfeil('ArrowUp');
        expect(t.result.current.zustand).toMatchObject({ ueberId: 'V', danach: false, zielBehaelter: 'root' });
        t.legeAb('V');
        expect(t.ergebnisOben()).toEqual(['S1', 'V', 'T0', 'A', Z]);
    });

    it('setzt die Vorschau knapp unter die Einfügelinie und lässt sie waagerecht stehen', () => {
        const t = tastatur();
        t.nimmAuf('C1');
        // Hinter C2: dessen Unterkante (349 + 118 = 467) plus 8 px, damit die Linie sichtbar bleibt.
        expect(t.pfeil('ArrowDown')).toEqual({ x: 40, y: 475 });
        // Zurück am alten Platz: genau die alte Lage.
        expect(t.pfeil('ArrowUp')).toEqual({ x: 40, y: 240 });
        // Vor den Bauabschnitt (Oberkante 180).
        expect(t.pfeil('ArrowUp')).toEqual({ x: 40, y: 188 });
    });

    it('Ablagefläche des Bauabschnitts: die Vorschau hängt an deren Unterkante', () => {
        const t = tastatur({ ohneRechteck: ['C1', 'C2', 'C3'], abwurf: rechteck(180, 60) });
        t.nimmAuf('S1');
        expect(t.pfeil('ArrowDown')).toEqual({ x: 40, y: 232 });
    });

    it('fehlt die Fläche des Ziels, bleibt die Vorschau stehen, die Stelle gilt trotzdem', () => {
        const t = tastatur({ ohneRechteck: ['C1', 'C2', 'C3'] });
        t.nimmAuf('S1');
        expect(t.pfeil('ArrowDown')).toBeUndefined();
        expect(t.result.current.zustand.ueberId).toBe('section-drop-A');
    });

    it('zugeklappter Bauabschnitt: die Karte landet am Ende', () => {
        const t = tastatur({ ohneRechteck: ['C1', 'C2', 'C3'] });
        t.nimmAuf('S1');
        t.pfeil('ArrowDown');
        expect(t.result.current.zustand).toMatchObject({ ueberId: 'section-drop-A', zielBehaelter: 'A' });
        t.legeAb();
        expect(t.ergebnisKinder()).toEqual(['C1', 'C2', 'C3', 'S1']);
    });

    it('Escape: Stelle verworfen, nichts verschoben, späte Bewegung sagt nichts mehr an', () => {
        const t = tastatur();
        t.nimmAuf('C1');
        t.pfeil('ArrowDown');
        act(() => t.result.current.handler.onDragCancel());
        expect(t.result.current.zustand).toEqual({ aktivId: null, ueberId: null, danach: false, zielBehaelter: null });
        const ansagen = t.result.current.accessibility.announcements;
        expect(ansagen.onDragMove?.({ active: { id: 'C1' } as unknown as Active, over: null })).toBeUndefined();
        expect(ansagen.onDragCancel({ active: { id: 'C1' } as unknown as Active, over: null })).toBe('Verschieben abgebrochen.');
        expect(t.aendern).not.toHaveBeenCalled();
        expect(t.warnen).not.toHaveBeenCalled();
    });

    it('gesperrtes Dokument: Pfeil und Ablegen ändern nichts', () => {
        const t = tastatur({ isLocked: true });
        t.nimmAuf('C1');
        t.pfeil('ArrowDown');
        t.legeAb('C2');
        expect(t.aendern).not.toHaveBeenCalled();
        expect(t.warnen).not.toHaveBeenCalled();
    });

    it('verbotene Stelle: die Ansage nennt den Grund schon beim Pfeil, die Einfügelinie bleibt wie sonst', () => {
        const t = tastatur();
        t.nimmAuf('S1');
        for (let i = 0; i < 12; i++) t.pfeil('ArrowDown');
        expect(t.result.current.zustand).toEqual({ aktivId: 'S1', ueberId: Z, danach: true, zielBehaelter: 'root' });
        expect(t.result.current.accessibility.announcements.onDragMove?.({ active: { id: 'S1' } as unknown as Active, over: null }))
            .toBe('Leistung „Mauerwerk“ hinter Abschluss. Hier nicht möglich: Leistungen und Bauabschnitte müssen vor dem Abschluss bleiben.');
    });

    it('verbotene Stelle: Meldung beim Ablegen, kein Verlaufsschritt', () => {
        const t = tastatur();
        t.nimmAuf('S1');
        for (let i = 0; i < 12; i++) t.pfeil('ArrowDown');
        t.legeAb(Z);
        expect(t.aendern).not.toHaveBeenCalled();
        expect(t.warnen).toHaveBeenCalledWith('Leistungen und Bauabschnitte müssen vor dem Abschluss bleiben.');
    });

    it('sagt die Stelle eindeutig an und nach dem Ablegen dieselbe', () => {
        const t = tastatur();
        const ansagen = () => t.result.current.accessibility.announcements;
        const aktiv = { id: 'C1' } as unknown as Active;
        t.nimmAuf('C1');
        expect(ansagen().onDragOver({ active: aktiv, over: null })).toBe('Leistung „Beton“ aufgenommen.');
        t.pfeil('ArrowDown');
        expect(ansagen().onDragMove?.({ active: aktiv, over: null })).toBe('Leistung „Beton“ hinter Textbaustein „Statik“.');
        t.legeAb('C2');
        expect(ansagen().onDragEnd({ active: aktiv, over: null })).toBe('Leistung „Beton“ hinter Textbaustein „Statik“ losgelassen.');
        // Kommt nach dem Ablegen noch eine Bewegung von dnd-kit an, bleibt „losgelassen“ stehen.
        expect(ansagen().onDragMove?.({ active: aktiv, over: null })).toBeUndefined();
    });

    it('nach der Tastatur wieder mit der Maus: die Maus bestimmt das Ziel', () => {
        const t = tastatur();
        t.nimmAuf('C1');
        t.pfeil('ArrowDown');
        t.legeAb('C2');
        act(() => t.result.current.handler.onDragStart({
            active: { id: 'T0' }, activatorEvent: new MouseEvent('pointerdown', { clientY: 20 }),
        } as unknown as DragStartEvent));
        expect(t.result.current.zustand).toEqual({ aktivId: 'T0', ueberId: null, danach: false, zielBehaelter: null });
        act(() => t.result.current.handler.onDragEnd(ende({ aktiv: 'T0', ueber: 'C1', greifY: 20, deltaY: 120 })));
        expect(kinder(t.aendern.mock.calls[1][0].berechne({ blocks: bloecke().map(b => b.id === 'A' ? { ...b, children: DREI_KINDER } : b) } as DokumentStand).blocks!))
            .toEqual(['C1', 'T0', 'C2', 'C3']);
        expect(t.result.current.accessibility.announcements.onDragMove?.({ active: { id: 'T0' } as unknown as Active, over: null })).toBeUndefined();
    });

    it('Pfeile nach links und rechts bewegen nichts', () => {
        const t = tastatur();
        t.nimmAuf('C1');
        const sensor = t.result.current.sensors.find(s => typeof s.options.coordinateGetter === 'function');
        const links = new KeyboardEvent('keydown', { code: 'ArrowLeft', cancelable: true });
        let neu: unknown = 'offen';
        act(() => {
            neu = (sensor!.options.coordinateGetter as KeyboardCoordinateGetter)(links, {
                active: 'C1', currentCoordinates: { x: 40, y: 240 }, context: { droppableRects: new Map() },
            } as unknown as Parameters<KeyboardCoordinateGetter>[1]);
        });
        expect(neu).toBeUndefined();
        expect(links.defaultPrevented).toBe(true);
        expect(t.result.current.zustand.ueberId).toBeNull();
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
        lasseLos({ aktiv: 'C2', ueber: null, greifY: 20, deltaY: 0 });
        expect(result.current.zustand.aktivId).toBeNull();
    });
});
