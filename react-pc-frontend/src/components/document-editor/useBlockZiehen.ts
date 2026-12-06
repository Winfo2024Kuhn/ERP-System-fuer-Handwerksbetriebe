import { useCallback, useMemo, useState, type MutableRefObject } from 'react';
import {
    closestCenter,
    pointerWithin,
    KeyboardSensor,
    PointerSensor,
    useSensor,
    useSensors,
} from '@dnd-kit/core';
import type { CollisionDetection, DragEndEvent, DragMoveEvent, DragStartEvent } from '@dnd-kit/core';
import {
    abschnittAusAbwurfId,
    blockName,
    darfInBauabschnitt,
    findeBlockTief,
    VERBOTS_MELDUNGEN,
    verschiebeBlock,
    zielBehaelterVon,
} from './blockVerschieben';
import { KEIN_ZIEHEN, type ZiehZustand } from './ziehZustand';
import { ZIEH_ANLEITUNG, ziehAnsagen } from './ziehAnsagen';
import { useTastaturVerschieben } from './useTastaturVerschieben';
import type { AenderungsAuftrag } from './useDokumentVerlauf';
import type { DocBlock } from './types';

interface Optionen {
    blocks: DocBlock[];
    blocksRef: MutableRefObject<DocBlock[]>;
    isLocked: boolean;
    aendern: (auftrag: AenderungsAuftrag) => boolean;
    warnen: (meldung: string) => void;
}

/** Höhe des Zeigers beim Ziehen mit Maus oder Finger. */
function zeigerY(event: DragMoveEvent | DragEndEvent): number | null {
    const ausloeser = event.activatorEvent;
    if (ausloeser && 'clientY' in ausloeser && typeof ausloeser.clientY === 'number') return ausloeser.clientY + event.delta.y;
    return null;
}

/** Maus oder Finger: Landet die Karte hinter (`true`, untere Hälfte des Ziels) oder vor dem Ziel? */
function danachVon(event: DragMoveEvent | DragEndEvent): boolean {
    const ziel = event.over;
    const y = zeigerY(event);
    return ziel !== null && y !== null && y > ziel.rect.top + ziel.rect.height / 2;
}

/**
 * Ziehen und Ablegen im Dokumenteditor: Sensoren (Maus ab 8 px, Tastatur),
 * Treffer-Ermittlung (im aufgeklappten Bauabschnitt dessen Karten, sonst die
 * oberste Ebene), Einfügelinie und das Verschieben als ein Verlaufsschritt.
 * Per Tastatur bestimmt `useTastaturVerschieben` die Stelle (ein Pfeil, ein Platz).
 */
export function useBlockZiehen({ blocks, blocksRef, isLocked, aendern, warnen }: Optionen) {
    const [zustand, setZustand] = useState<ZiehZustand>(KEIN_ZIEHEN);
    const {
        starten: tastaturStarten,
        beenden: tastaturBeenden,
        stand: tastaturStand,
        stelle: tastaturStelle,
        koordinaten: tastaturKoordinaten,
        treffer: tastaturTreffer,
    } = useTastaturVerschieben(blocksRef);

    const sensors = useSensors(
        useSensor(PointerSensor, { activationConstraint: { distance: 8 } }),
        useSensor(KeyboardSensor, { coordinateGetter: tastaturKoordinaten }),
    );

    const kollision: CollisionDetection = useCallback((args) => {
        // Tastatur hat keinen Zeiger: Dort ist die mit den Pfeiltasten gewählte Stelle das Ziel.
        if (!args.pointerCoordinates) return tastaturTreffer(args);
        const aktiv = findeBlockTief(blocks, String(args.active.id));
        const treffer = pointerWithin(args);
        const abwurf = aktiv && darfInBauabschnitt(aktiv)
            ? treffer.find(t => abschnittAusAbwurfId(String(t.id)) !== null)
            : undefined;
        if (abwurf) {
            const abschnitt = blocks.find(b => b.id === abschnittAusAbwurfId(String(abwurf.id)));
            const kinder = new Set((abschnitt?.children ?? []).map(c => c.id));
            // Die gezogene Karte selbst ist nie Ziel.
            const karten = args.droppableContainers.filter(c => kinder.has(String(c.id)) && c.id !== args.active.id);
            return karten.length > 0 ? closestCenter({ ...args, droppableContainers: karten }) : [abwurf];
        }
        const oben = new Set(blocks.map(b => b.id));
        return closestCenter({ ...args, droppableContainers: args.droppableContainers.filter(c => oben.has(String(c.id)) && c.id !== args.active.id) });
    }, [blocks, tastaturTreffer]);

    const onDragStart = useCallback((event: DragStartEvent) => {
        const aktivId = String(event.active.id);
        tastaturStarten(event.activatorEvent instanceof KeyboardEvent ? aktivId : null);
        setZustand({ ...KEIN_ZIEHEN, aktivId });
    }, [tastaturStarten]);

    const onDragMove = useCallback((event: DragMoveEvent) => {
        if (tastaturStand()) return;
        const ueberId = event.over ? String(event.over.id) : null;
        const danach = danachVon(event);
        setZustand(vorher => (vorher.ueberId === ueberId && vorher.danach === danach)
            ? vorher
            : {
                aktivId: String(event.active.id),
                ueberId,
                danach,
                zielBehaelter: ueberId ? zielBehaelterVon(blocksRef.current, ueberId) : null,
            });
    }, [blocksRef, tastaturStand]);

    const onDragCancel = useCallback(() => {
        tastaturBeenden();
        setZustand(KEIN_ZIEHEN);
    }, [tastaturBeenden]);

    const onDragEnd = useCallback((event: DragEndEvent) => {
        const tastatur = tastaturStand();
        tastaturBeenden();
        setZustand(KEIN_ZIEHEN);
        // Tastatur: die gewählte Stelle. Maus: die Karte unter dem Zeiger, obere oder untere Hälfte.
        const ziel = tastatur
            ? tastatur.stelle
            : event.over && { ueberId: String(event.over.id), danach: danachVon(event) };
        if (isLocked || !ziel) return;
        const aktivId = String(event.active.id);
        // Stand ref-first lesen und das Ergebnis vor dem Schreiben prüfen:
        // Ungültiges ergibt nur eine Meldung, keinen Verlaufsschritt.
        const aktuell = blocksRef.current;
        const ergebnis = verschiebeBlock(aktuell, aktivId, ziel.ueberId, ziel.danach);
        if (!ergebnis.ok) {
            if (ergebnis.grund !== 'UNVERAENDERT') warnen(VERBOTS_MELDUNGEN[ergebnis.grund]);
            return;
        }
        const behaelter = zielBehaelterVon(ergebnis.blocks, aktivId);
        aendern({
            bezeichnung: `${blockName(findeBlockTief(aktuell, aktivId))} verschoben`,
            berechne: () => ({ blocks: ergebnis.blocks }),
            buendelSchluessel: null,
            ziel: behaelter && behaelter !== 'root' ? { blockId: aktivId, sectionId: behaelter } : { blockId: aktivId },
        });
    }, [isLocked, blocksRef, aendern, warnen, tastaturStand, tastaturBeenden]);

    const accessibility = useMemo(() => ({
        announcements: ziehAnsagen(id => findeBlockTief(blocks, id), tastaturStand),
        screenReaderInstructions: ZIEH_ANLEITUNG,
    }), [blocks, tastaturStand]);

    // Einfügelinie und Ziel-Abschnitt: per Tastatur aus der gewählten Stelle.
    const anzeige = useMemo<ZiehZustand>(() => (tastaturStelle && zustand.aktivId !== null
        ? {
            aktivId: zustand.aktivId,
            ueberId: tastaturStelle.ueberId,
            danach: tastaturStelle.danach,
            zielBehaelter: zielBehaelterVon(blocks, tastaturStelle.ueberId),
        }
        : zustand), [zustand, tastaturStelle, blocks]);

    return {
        sensors,
        accessibility,
        kollision,
        zustand: anzeige,
        aktivBlock: zustand.aktivId ? findeBlockTief(blocks, zustand.aktivId) ?? null : null,
        handler: { onDragStart, onDragMove, onDragOver: onDragMove, onDragEnd, onDragCancel },
    };
}
