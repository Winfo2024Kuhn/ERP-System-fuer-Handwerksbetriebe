import { Building2, Calendar, User } from 'lucide-react';
import type { KeyboardEvent } from 'react';
import { Card } from '../../components/ui/card';
import { cn } from '../../lib/utils';
import { heuteIso } from '../../lib/datum';
import { austrittBis } from './austritt';
import type { Mitarbeiter } from './mitarbeiterTypen';

/**
 * Karte eines Mitarbeiters in der Übersicht; die ganze Karte öffnet ihn (Klick, Enter, Leertaste).
 * Nicht aktive Mitarbeiter stehen zurückgenommen in Slate und tragen das Kennzeichen „Nicht aktiv“ als Text.
 */
export function MitarbeiterKarte({ m, onOeffnen }: { m: Mitarbeiter; onOeffnen: () => void }) {
    const aktiv = m.aktiv !== false;
    const kennzeichen = aktiv ? austrittBis(m, heuteIso()) : 'Nicht aktiv';
    const taste = (e: KeyboardEvent) => {
        if (e.key !== 'Enter' && e.key !== ' ') return;
        e.preventDefault();
        onOeffnen();
    };
    return (
        <Card
            role="button"
            tabIndex={0}
            className={cn(
                'p-6 cursor-pointer transition-colors group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                aktiv ? 'hover:border-rose-200' : 'bg-slate-50 hover:border-slate-300',
            )}
            onClick={onOeffnen}
            onKeyDown={taste}
        >
            <div className="flex items-start justify-between gap-2 mb-4">
                <div className={cn(
                    'w-10 h-10 rounded-full flex items-center justify-center border transition-colors',
                    aktiv
                        ? 'bg-rose-100 text-rose-600 border-rose-200 group-hover:bg-rose-600 group-hover:text-white'
                        : 'bg-slate-100 text-slate-500 border-slate-200 group-hover:bg-slate-600 group-hover:text-white',
                )}>
                    <User aria-hidden className="w-5 h-5" />
                </div>
                {kennzeichen && (
                    <span className="rounded border border-slate-300 bg-white px-2 py-0.5 text-xs font-medium text-slate-700">
                        {kennzeichen}
                    </span>
                )}
            </div>
            {/* Nachname und Vorname als zwei Zeilen; das Leerzeichen dazwischen hält den Namen für Vorleser zusammen. */}
            <h3 className={cn('text-lg font-bold mb-1 break-words', aktiv ? 'text-slate-900' : 'text-slate-600')}>
                <span className="block">{m.nachname}</span>{' '}
                <span className="block">{m.vorname}</span>
            </h3>
            {m.abteilungNames && (
                <p className={cn('text-sm font-medium mb-2 flex items-center gap-1', aktiv ? 'text-rose-600' : 'text-slate-600')}>
                    <Building2 aria-hidden className="w-3 h-3 shrink-0" />
                    <span className="min-w-0 break-words">{m.abteilungNames}</span>
                </p>
            )}
            <div className="flex items-center gap-4 text-sm text-slate-600">
                {m.geburtstag && (
                    <span className="flex items-center gap-1">
                        <Calendar aria-hidden className="w-3 h-3" />
                        {new Date(m.geburtstag).toLocaleDateString()}
                    </span>
                )}
                {m.jahresUrlaub && (
                    <span className={cn(
                        'flex items-center gap-1 px-2 py-0.5 rounded text-xs font-medium border',
                        aktiv ? 'text-rose-600 bg-rose-50 border-rose-100' : 'text-slate-600 bg-white border-slate-200',
                    )}>
                        <Calendar aria-hidden className="w-3 h-3" />
                        {m.jahresUrlaub} Tage Urlaub
                    </span>
                )}
            </div>
        </Card>
    );
}
