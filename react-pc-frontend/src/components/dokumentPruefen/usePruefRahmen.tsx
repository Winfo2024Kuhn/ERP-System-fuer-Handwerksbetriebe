import { useRef, useState, type ReactNode } from 'react';
import { WechselSperre } from '../WechselSperre';
import { useVerwerfenFrage, type FrageTexte } from '../../hooks/useVerwerfenFrage';

export interface PruefRahmenStand {
    /** Ungespeichertes merken: `true` fragt nach den Eingaben, eigene Texte nennen mehr (Rest einer Sammel-PDF). */
    merke: (ungespeichert: boolean | FrageTexte) => void;
    /** Fragt bei Ungespeichertem nach und macht dann weiter. */
    erstFragen: (danach: () => void) => Promise<void>;
    schliesse: () => void;
    /** Hält „Zurück“ im Browser an, solange etwas ungespeichert ist. */
    sperre: ReactNode;
}

/** Schutz vor Datenverlust für ein Prüffenster, gleich für Rechnungen und Belege. */
export function usePruefRahmen(onClose: () => void): PruefRahmenStand {
    const frage = useVerwerfenFrage();
    const [ungespeichert, setUngespeichert] = useState(false);
    /** Gilt sofort, auch bevor React neu zeichnet: Sonst hielte die Sperre das eigene Schließen auf. */
    const offen = useRef<boolean | FrageTexte>(false);
    const merke = (wert: boolean | FrageTexte) => { offen.current = wert; setUngespeichert(wert !== false); };
    const frageOffenes = () => frage(typeof offen.current === 'object' ? offen.current : undefined);
    const erstFragen = async (danach: () => void) => {
        if (offen.current && !await frageOffenes()) return;
        merke(false);
        danach();
    };
    return {
        merke, erstFragen,
        schliesse: () => void erstFragen(onClose),
        sperre: ungespeichert ? <WechselSperre aktiv={() => offen.current !== false} frage={frageOffenes} /> : null,
    };
}
