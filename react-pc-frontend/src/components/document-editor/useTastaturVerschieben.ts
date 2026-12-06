import { useCallback, useRef, useState, type MutableRefObject } from 'react';
import type { CollisionDetection, KeyboardCoordinateGetter } from '@dnd-kit/core';
import { abschnittAusAbwurfId } from './blockVerschieben';
import { naechsterIndex, tastaturStellen, type Ablagestelle } from './tastaturStellen';
import type { TastaturStand } from './ziehAnsagen';
import type { DocBlock } from './types';

const PFEILE = ['ArrowDown', 'ArrowUp', 'ArrowLeft', 'ArrowRight'];

interface Sitzung {
    aktivId: string;
    /** Entsteht beim ersten Pfeil: erst dann sind die Ablageflächen gemessen. */
    stellen: (Ablagestelle | null)[] | null;
    index: number;
    bewegt: boolean;
    beendet: boolean;
}

type Rechteck = { top: number; bottom: number };

/** Abstand der Vorschau zur Einfügelinie, damit die Linie sichtbar bleibt. */
const ABSTAND = 8;

/**
 * Oberkante der Vorschau: knapp unter der Einfügelinie (Oberkante des Ziels bei
 * „davor“, Unterkante bei „dahinter“). Bei der Ablagefläche eines Bauabschnitts
 * hängt sie an deren Unterkante, damit „Hier ablegen“ lesbar bleibt.
 */
function vorschauY(stelle: Ablagestelle, rechteck: Rechteck): number {
    if (abschnittAusAbwurfId(stelle.ueberId) !== null) return rechteck.bottom - ABSTAND;
    return (stelle.danach ? rechteck.bottom : rechteck.top) + ABSTAND;
}

/**
 * Verschieben per Tastatur im Dokumenteditor: Jeder Pfeil geht genau eine
 * Stelle weiter (`tastaturStellen`). Die gewählte Stelle wird hier gemerkt und
 * ist das Ziel, nicht die Lage der Vorschau über den Karten. So hängt das
 * Ergebnis weder von Kartenhöhen noch vom Scrollen ab, und eine Leertaste
 * direkt nach dem Pfeil legt an der gewählten Stelle ab.
 */
export function useTastaturVerschieben(blocksRef: MutableRefObject<DocBlock[]>) {
    const sitzung = useRef<Sitzung | null>(null);
    // Als State, damit dnd-kit die Treffer neu ermittelt und die Einfügelinie mitgeht.
    const [stelle, setStelle] = useState<Ablagestelle | null>(null);

    /** Beim Aufnehmen: `aktivId` bei der Tastatur, `null` bei der Maus. */
    const starten = useCallback((aktivId: string | null) => {
        sitzung.current = aktivId === null ? null : { aktivId, stellen: null, index: 0, bewegt: false, beendet: false };
        setStelle(null);
    }, []);

    /** Nach Ablegen oder Abbrechen. Der Stand bleibt bis zum nächsten Aufnehmen lesbar (Ansage beim Ablegen). */
    const beenden = useCallback(() => {
        if (sitzung.current) sitzung.current.beendet = true;
        setStelle(null);
    }, []);

    /** Stand für Ansagen und Ablegen; `null`, wenn nicht per Tastatur verschoben wird. */
    const stand = useCallback((): TastaturStand | null => {
        const s = sitzung.current;
        return s ? { stelle: s.stellen?.[s.index] ?? null, bewegt: s.bewegt, beendet: s.beendet } : null;
    }, []);

    const koordinaten: KeyboardCoordinateGetter = useCallback((event, { context, currentCoordinates }) => {
        const s = sitzung.current;
        if (!s || s.beendet || !PFEILE.includes(event.code)) return undefined;
        event.preventDefault();
        if (event.code !== 'ArrowDown' && event.code !== 'ArrowUp') return undefined;
        if (!s.stellen) {
            const liste = tastaturStellen(blocksRef.current, s.aktivId, id => context.droppableRects.has(id));
            s.stellen = liste.stellen;
            s.index = liste.start;
        }
        s.index = naechsterIndex(s.stellen, s.index, event.code === 'ArrowDown' ? 'runter' : 'hoch');
        s.bewegt = true;
        const neu = s.stellen[s.index];
        setStelle(neu);

        // Vorschau an die Einfügelinie setzen, am eigenen Platz genau zurück. Waagerecht bleibt sie stehen.
        const rechteck = context.droppableRects.get(neu?.ueberId ?? s.aktivId);
        if (!rechteck) return undefined;
        return { x: currentCoordinates.x, y: neu ? vorschauY(neu, rechteck) : rechteck.top };
    }, [blocksRef]);

    /** Treffer für dnd-kit: die gewählte Stelle, sonst die Karte selbst (eigener Platz). */
    const treffer: CollisionDetection = useCallback((args) => {
        const id = stelle?.ueberId ?? args.active.id;
        const flaeche = args.droppableContainers.find(c => c.id === id);
        return flaeche ? [{ id: flaeche.id, data: { droppableContainer: flaeche, value: 0 } }] : [];
    }, [stelle]);

    return { starten, beenden, stand, stelle, koordinaten, treffer };
}
