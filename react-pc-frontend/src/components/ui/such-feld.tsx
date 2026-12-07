import { useEffect, useRef, useState } from 'react';
import { Search } from 'lucide-react';
import { Input } from './input';

/** So lange wartet die Suche nach dem letzten Tastendruck, bevor sie den Server fragt. */
export const SUCHE_ENTPRELLT_MS = 400;

interface Props {
    /** Der geltende Suchbegriff (aus der Adresse). */
    wert: string;
    /** Wird erst gerufen, wenn `SUCHE_ENTPRELLT_MS` lang nicht mehr getippt wurde. */
    onSuche: (text: string) => void;
    beschriftung: string;
    platzhalter?: string;
    /** Längste erlaubte Eingabe (z. B. die Grenze des Servers). */
    maxLaenge?: number;
    className?: string;
}

/**
 * Suchfeld für serverseitige Suche (Kostenstellen-Buchungen, Belege & Kasse): zeigt sofort, was getippt wird, meldet den Begriff aber entprellt.
 * Ändert sich `wert` von außen (z. B. „Filter zurücksetzen“), übernimmt das Feld ihn.
 */
export function SuchFeld({ wert, onSuche, beschriftung, platzhalter, maxLaenge, className }: Props) {
    const [text, setText] = useState(wert);
    const [gemeldet, setGemeldet] = useState(wert);
    const [gesehen, setGesehen] = useState(wert);
    // Neuer Wert von außen, den das Feld nicht selbst gemeldet hat: übernehmen.
    if (wert !== gesehen) {
        setGesehen(wert);
        if (wert !== gemeldet) {
            setText(wert);
            setGemeldet(wert);
        }
    }

    const aktuellerText = useRef(text);
    const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
    useEffect(() => { aktuellerText.current = text; }, [text]);
    useEffect(() => () => clearTimeout(timer.current), []);

    const tippen = (neu: string) => {
        setText(neu);
        aktuellerText.current = neu;
        clearTimeout(timer.current);
        timer.current = setTimeout(() => {
            // Inzwischen von außen geleert oder weitergetippt: diese Meldung ist überholt.
            if (aktuellerText.current !== neu) return;
            setGemeldet(neu);
            onSuche(neu);
        }, SUCHE_ENTPRELLT_MS);
    };

    return (
        <div className={className}>
            <div className="relative">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
                <Input
                    type="search"
                    value={text}
                    onChange={e => tippen(e.target.value)}
                    aria-label={beschriftung}
                    placeholder={platzhalter}
                    maxLength={maxLaenge}
                    className="pl-9"
                />
            </div>
        </div>
    );
}
