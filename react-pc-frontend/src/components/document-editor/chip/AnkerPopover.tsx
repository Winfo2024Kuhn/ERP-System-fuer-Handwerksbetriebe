import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { X } from 'lucide-react';
import { CHIP_SELEKTOR } from './chipPlatzhalter';
import { ankerLage, type Anker } from './ankerLage';

interface AnkerPopoverProps {
    anker: Anker;
    titel: string;
    /** Breite in px. */
    breite: number;
    /** `daneben` = durch einen Klick außerhalb; er ist dann noch nicht fertig, die Maustaste ist erst gedrückt. */
    onSchliessen: (daneben?: boolean) => void;
    /** Info-Button neben dem Titel. */
    info?: ReactNode;
    children: ReactNode;
}

/**
 * Kleines Fenster an einem Chip im Text oder an der Summenzeile (Zahlungsziel,
 * Leistungsdatum). Schließt mit Escape, „Schließen“ oder einem Klick daneben;
 * danach steht der Fokus wieder dort, wo er vorher war.
 */
export function AnkerPopover({ anker, titel, breite, onSchliessen, info, children }: AnkerPopoverProps) {
    const titelId = useId();
    const fensterRef = useRef<HTMLDivElement>(null);
    // Beim ersten Rendern, also bevor ein Feld im Popover den Fokus holt.
    const [vorherFokussiert] = useState(() => document.activeElement);

    const schliessen = () => {
        if (vorherFokussiert instanceof HTMLElement) vorherFokussiert.focus();
        onSchliessen();
    };

    useEffect(() => {
        const fenster = fensterRef.current;
        if (fenster && !fenster.contains(document.activeElement)) fenster.focus();
    }, []);

    useEffect(() => {
        const daneben = (e: MouseEvent) => {
            const ziel = e.target as HTMLElement;
            // Ein Chip zählt nicht als „daneben“: Dasselbe mousedown öffnet das
            // Popover gerade und läuft danach bis hierher weiter, und ein zweiter
            // Chip setzt es nur um. Kalender und Info-Text hängen als eigene
            // Dialoge am body, gehören aber dazu.
            if (ziel.closest?.(`${CHIP_SELEKTOR},[role="dialog"]`)) return;
            onSchliessen(true);
        };
        document.addEventListener('mousedown', daneben);
        return () => document.removeEventListener('mousedown', daneben);
    }, [onSchliessen]);

    useEffect(() => {
        const taste = (e: KeyboardEvent) => { if (e.key === 'Escape') schliessen(); };
        document.addEventListener('keydown', taste);
        return () => document.removeEventListener('keydown', taste);
    });

    return (
        <div
            ref={fensterRef}
            role="dialog"
            aria-labelledby={titelId}
            tabIndex={-1}
            style={{ position: 'fixed', zIndex: 200, width: breite, ...ankerLage(anker, breite, { breite: window.innerWidth, hoehe: window.innerHeight }) }}
            className="overflow-y-auto rounded-lg border border-rose-200 bg-white p-3 shadow-xl focus:outline-none"
        >
            <div className="mb-2 flex items-center gap-1">
                <p id={titelId} className="text-sm font-semibold text-slate-700">{titel}</p>
                {info}
                <button
                    type="button"
                    onClick={schliessen}
                    aria-label="Schließen"
                    title="Schließen"
                    className="ml-auto rounded p-1 text-slate-400 transition-colors hover:bg-rose-50 hover:text-rose-600 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    <X className="h-4 w-4" aria-hidden="true" />
                </button>
            </div>
            {children}
        </div>
    );
}
