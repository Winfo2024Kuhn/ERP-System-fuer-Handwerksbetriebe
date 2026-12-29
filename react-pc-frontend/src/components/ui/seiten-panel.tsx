import { useId, type ReactNode } from 'react';
import { Dialog } from './dialog';

interface SeitenPanelProps {
    offen: boolean;
    onOffenChange: (offen: boolean) => void;
    /** Überschrift und Name des Panels für Screenreader. */
    titel: string;
    /** Steht direkt neben dem Titel, z. B. ein Info-Knopf. */
    titelZusatz?: ReactNode;
    /** Kleine Zeile unter dem Titel, z. B. die Person oder das Datum. */
    untertitel?: ReactNode;
    /** Kleines Kennzeichen links neben dem Titel (z. B. Icon in Artfarbe). */
    kopfSymbol?: ReactNode;
    /** Aktionen unten (Bearbeiten, Löschen …); fehlt, gibt es keinen Fuß. */
    fuss?: ReactNode;
    children: ReactNode;
}

/**
 * Seitenpanel am rechten Rand für Details zu einem Eintrag, ohne die Seite zu
 * verlassen. Baut auf {@link Dialog} auf: Fokusfalle, Escape schließt, der
 * Fokus kehrt zum Auslöser zurück; dazu schließt ein Klick neben das Panel.
 * Kopf und Fuß bleiben stehen, nur der Inhalt scrollt.
 */
export function SeitenPanel({ offen, onOffenChange, titel, titelZusatz, untertitel, kopfSymbol, fuss, children }: SeitenPanelProps) {
    const titelId = useId();
    return (
        <Dialog open={offen} onOpenChange={onOffenChange} ausrichtung="rechts" aria-labelledby={titelId}>
            <div className="flex shrink-0 items-start gap-3 border-b border-slate-200 px-6 py-5 pr-14">
                {kopfSymbol}
                <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                        <h2 id={titelId} className="text-lg font-semibold leading-tight text-slate-900">{titel}</h2>
                        {titelZusatz}
                    </div>
                    {untertitel && <div className="mt-1 text-sm text-slate-500">{untertitel}</div>}
                </div>
            </div>
            <div className="min-h-0 flex-1 overflow-y-auto px-6 py-5">{children}</div>
            {fuss && <div className="flex shrink-0 flex-wrap items-center gap-2 border-t border-slate-200 bg-slate-50 px-6 py-4">{fuss}</div>}
        </Dialog>
    );
}
