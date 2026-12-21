import { Button } from '../ui/button';

interface EinfuegenFussProps {
    anzahl: number;
    ansage: string;
    onFertig: () => void;
}

/** Fußleiste der Auswahlfenster: wie viel schon eingefügt ist und „Schließen“. */
export function EinfuegenFuss({ anzahl, ansage, onFertig }: EinfuegenFussProps) {
    return (
        <div role="group" aria-label="Auswahl abschließen" className="flex items-center justify-between gap-3 px-5 py-3 border-t border-slate-100 flex-shrink-0">
            <span className="text-xs text-slate-500">
                {anzahl === 0 ? 'Ein Klick fügt ein, das Fenster bleibt offen.' : `${anzahl} eingefügt`}
            </span>
            <span className="sr-only" aria-live="polite">{ansage}</span>
            <Button type="button" size="sm" onClick={onFertig}>Schließen</Button>
        </div>
    );
}
