import { Plane } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { formatUrlaubstage, vorjahresHinweis } from '../../lib/urlaubstage';
import type { MeinUrlaub } from './meinUrlaubApi';

/** Die eine Zahl, die jeder zuerst sucht. */
export function ResturlaubKarte({ konto }: { konto: MeinUrlaub }) {
    const vorjahr = vorjahresHinweis(konto);
    return (
        <Card role="group" aria-label="Resturlaub" className="p-6">
            <p className="flex items-center gap-2 text-sm font-medium text-slate-700"><Plane aria-hidden="true" className="h-4 w-4 text-slate-500" />Resturlaub {konto.jahr}</p>
            {konto.verbleibend === null ? <p className="mt-3 text-sm text-slate-700">Für dich ist kein Urlaubskonto hinterlegt.</p> : (
                <p className="mt-2 flex items-baseline gap-2 text-slate-900">
                    <span className="text-5xl font-semibold tabular-nums">{formatUrlaubstage(konto.verbleibend)}</span>
                    <span className="text-lg">{konto.verbleibend === 1 ? 'Tag' : 'Tage'}</span>
                </p>
            )}
            {vorjahr && <p className="mt-3 border-t border-slate-200 pt-3 text-sm text-slate-700">{vorjahr}</p>}
        </Card>
    );
}
