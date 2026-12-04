import { useCallback, useMemo, useState, type MutableRefObject } from 'react';
import {
    closestCenter,
    pointerWithin,
    rectIntersection,
    KeyboardSensor,
    PointerSensor,
    useSensor,
    useSensors,
} from '@dnd-kit/core';
import type { CollisionDetection, DragEndEvent, DragMoveEvent, DragStartEvent } from '@dnd-kit/core';
import { sortableKeyboardCoordinates } from '@dnd-kit/sortable';
import {
    abschnittAusAbwurfId,
    blockName,
    darfInBauabschnitt,
    findeBlockTief,
    verschiebeBlock,
    zielBehaelterVon,
} from './blockVerschieben';
import { KEIN_ZIEHEN, type ZiehZustand } from './ziehZustand';
import { ZIEH_ANLEITUNG, ziehAnsagen } from './ziehAnsagen';
import type { AenderungsAuftrag } from './useDokumentVerlauf';
import type { DocBlock } from './types';

const MELDUNGEN = {
    NICHT_IM_BAUABSCHNITT: 'In einen Bauabschnitt passen nur Leistungen und eigene Textbausteine.',
    SERVICE_AFTER_CLOSURE: 'Leistungen und Bauabschnitte müssen vor dem Abschluss bleiben.',
    CLOSURE_BEFORE_LAST_SERVICE: 'Der Abschluss muss nach allen Leistungen und Bauabschnitten stehen.',
} as const;

interface Optionen {
    blocks: DocBlock[];
    blocksRef: MutableRefObject<DocBlock[]>;
    isLocked: boolean;
    aendern: (auftrag: AenderungsAuftrag) => boolean;
    warnen: (meldung: string) => void;
}

/** Höhe des Zeigers beim Ziehen mit Maus oder Finger, bei Tastatur `null`. */
function zeigerY(event: DragMoveEvent | DragEndEvent): number | null {
    const ausloeser = event.activatorEvent;
    if (ausloeser && 'clientY' in ausloeser && typeof ausloeser.clientY === 'number') return ausloeser.clientY + event.delta.y;
    return null;
}

/** Alle Karten in Anzeige-Reihenfolge (Bauabschnitt, dann seine Karten). */
function anzeigeReihenfolge(blocks: readonly DocBlock[]): string[] {
    return blocks.flatMap(b => [b.id, ...(b.type === 'SECTION_HEADER' ? (b.children ?? []).map(c => c.id) : [])]);
}

/**
 * Landet die Karte hinter (`true`) oder vor dem Ziel? Maus: untere bzw. obere
 * Hälfte des Ziels. Tastatur: Die Pfeiltasten richten die Karte an Unter- bzw.
 * Oberkante des Ziels aus, und scrollt die Liste mit, bleibt die Strecke 0 –
 * deshalb zählt dort, ob das Ziel unter (dahinter) oder über der Karte steht.
 */
function danachVon(event: DragMoveEvent | DragEndEvent, blocks: readonly DocBlock[]): boolean {
    const ziel = event.over;
    if (!ziel) return false;
    const y = zeigerY(event);
    if (y !== null) return y > ziel.rect.top + ziel.rect.height / 2;
    const reihenfolge = anzeigeReihenfolge(blocks);
    return reihenfolge.indexOf(String(ziel.id)) > reihenfolge.indexOf(String(event.active.id));
}

/**
 * Ziehen und Ablegen im Dokumenteditor: Sensoren (Maus ab 8 px, Tastatur),
 * Treffer-Ermittlung (im aufgeklappten Bauabschnitt dessen Karten, sonst die
 * oberste Ebene), Einfügelinie und das Verschieben als ein Verlaufsschritt.
 */
export function useBlockZiehen({ blocks, blocksRef, isLocked, aendern, warnen }: Optionen) {
    const [zustand, setZustand] = useState<ZiehZustand>(KEIN_ZIEHEN);

    const sensors = useSensors(
        useSensor(PointerSensor, { activationConstraint: { distance: 8 } }),
        useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
    );

    const kollision: CollisionDetection = useCallback((args) => {
        const aktiv = findeBlockTief(blocks, String(args.active.id));
        // Tastatur hat keinen Zeiger: dann zählt die Fläche der gezogenen Karte.
        const treffer = args.pointerCoordinates ? pointerWithin(args) : rectIntersection(args);
        const abwurf = aktiv && darfInBauabschnitt(aktiv)
            ? treffer.find(t => abschnittAusAbwurfId(String(t.id)) !== null)
            : undefined;
        if (abwurf) {
            const abschnitt = blocks.find(b => b.id === abschnittAusAbwurfId(String(abwurf.id)));
            const kinder = new Set((abschnitt?.children ?? []).map(c => c.id));
            // Die gezogene Karte selbst ist nie Ziel: sonst bliebe sie bei der Tastatur an sich selbst hängen.
            const karten = args.droppableContainers.filter(c => kinder.has(String(c.id)) && c.id !== args.active.id);
            return karten.length > 0 ? closestCenter({ ...args, droppableContainers: karten }) : [abwurf];
        }
        const oben = new Set(blocks.map(b => b.id));
        return closestCenter({ ...args, droppableContainers: args.droppableContainers.filter(c => oben.has(String(c.id)) && c.id !== args.active.id) });
    }, [blocks]);

    const onDragStart = useCallback((event: DragStartEvent) => {
        setZustand({ ...KEIN_ZIEHEN, aktivId: String(event.active.id) });
    }, []);

    const onDragMove = useCallback((event: DragMoveEvent) => {
        const ueberId = event.over ? String(event.over.id) : null;
        const danach = danachVon(event, blocksRef.current);
        setZustand(vorher => (vorher.ueberId === ueberId && vorher.danach === danach)
            ? vorher
            : {
                aktivId: String(event.active.id),
                ueberId,
                danach,
                zielBehaelter: ueberId ? zielBehaelterVon(blocksRef.current, ueberId) : null,
            });
    }, [blocksRef]);

    const onDragCancel = useCallback(() => setZustand(KEIN_ZIEHEN), []);

    const onDragEnd = useCallback((event: DragEndEvent) => {
        setZustand(KEIN_ZIEHEN);
        if (isLocked || !event.over) return;
        const aktivId = String(event.active.id);
        // Stand ref-first lesen und das Ergebnis vor dem Schreiben prüfen:
        // Ungültiges ergibt nur eine Meldung, keinen Verlaufsschritt.
        const aktuell = blocksRef.current;
        const ergebnis = verschiebeBlock(aktuell, aktivId, String(event.over.id), danachVon(event, aktuell));
        if (!ergebnis.ok) {
            if (ergebnis.grund !== 'UNVERAENDERT') warnen(MELDUNGEN[ergebnis.grund]);
            return;
        }
        const behaelter = zielBehaelterVon(ergebnis.blocks, aktivId);
        aendern({
            bezeichnung: `${blockName(findeBlockTief(aktuell, aktivId))} verschoben`,
            berechne: () => ({ blocks: ergebnis.blocks }),
            buendelSchluessel: null,
            ziel: behaelter && behaelter !== 'root' ? { blockId: aktivId, sectionId: behaelter } : { blockId: aktivId },
        });
    }, [isLocked, blocksRef, aendern, warnen]);

    const accessibility = useMemo(() => ({
        announcements: ziehAnsagen(id => findeBlockTief(blocks, id)),
        screenReaderInstructions: ZIEH_ANLEITUNG,
    }), [blocks]);

    return {
        sensors,
        accessibility,
        kollision,
        zustand,
        aktivBlock: zustand.aktivId ? findeBlockTief(blocks, zustand.aktivId) ?? null : null,
        handler: { onDragStart, onDragMove, onDragOver: onDragMove, onDragEnd, onDragCancel },
    };
}
