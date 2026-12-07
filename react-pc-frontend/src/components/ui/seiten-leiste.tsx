import { ChevronLeft, ChevronRight } from 'lucide-react';
import { cn } from '../../lib/utils';
import { seitenAnzahl } from '../../lib/seitenAnzahl';
import { Button } from './button';

interface Props {
    /** Aktuelle Seite, ab 0. */
    seite: number;
    seitenGroesse: number;
    /** Gesamtzahl laut Server (zur Suche passend). */
    gesamt: number;
    /** Wort hinter der Gesamtzahl, z. B. „Mitarbeiter“. */
    einheit: string;
    laedt?: boolean;
    onSeite: (seite: number) => void;
    className?: string;
}

/**
 * Fußzeile einer Tabelle mit Seiten: „Seite 2 von 3 · 57 Mitarbeiter“ und Zurück/Weiter.
 * Beim Laden sind beide Knöpfe gesperrt; passt alles auf eine Seite, gibt es keine Knöpfe.
 */
export function SeitenLeiste({ seite, seitenGroesse, gesamt, einheit, laedt = false, onSeite, className }: Props) {
    const seiten = seitenAnzahl(gesamt, seitenGroesse);
    return (
        <div className={cn('flex flex-wrap items-center justify-between gap-3 text-sm text-slate-600', className)}>
            <span className="tabular-nums" aria-live="polite">Seite {seite + 1} von {seiten} · {gesamt} {einheit}</span>
            {seiten > 1 && (
                <div className="flex gap-2">
                    <Button variant="outline" size="sm" disabled={laedt || seite <= 0} onClick={() => onSeite(seite - 1)}>
                        <ChevronLeft aria-hidden className="h-4 w-4" />
                        Zurück
                    </Button>
                    <Button variant="outline" size="sm" disabled={laedt || seite >= seiten - 1} onClick={() => onSeite(seite + 1)}>
                        Weiter
                        <ChevronRight aria-hidden className="h-4 w-4" />
                    </Button>
                </div>
            )}
        </div>
    );
}
