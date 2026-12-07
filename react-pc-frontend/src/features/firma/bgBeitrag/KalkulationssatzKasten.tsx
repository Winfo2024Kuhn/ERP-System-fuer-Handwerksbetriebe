import { RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { bgSatzQuelleText, type BgSatzInfo } from '../../../lib/bgSatz';
import { formatProzent } from '../../../lib/dezimalZahl';
import { KalkulationssatzInfo } from './bgInfos';

interface Props {
    satz: BgSatzInfo | null;
    laedt: boolean;
    fehler: string | null;
    onErneut: () => void;
}

/** Kasten „Satz für die Kalkulation“: der Satz, mit dem Jahre ohne Bescheid hochgerechnet werden, groß und mit Herkunft in Worten. */
export function KalkulationssatzKasten(props: Props) {
    return (
        <section aria-labelledby="bg-kalkulationssatz" className="rounded-lg border border-slate-200 bg-slate-50 p-4">
            <div className="flex items-center gap-1">
                <h4 id="bg-kalkulationssatz" className="text-sm font-semibold text-slate-700">Satz für die Kalkulation</h4>
                <KalkulationssatzInfo />
            </div>
            <SatzAnzeige {...props} />
        </section>
    );
}

function SatzAnzeige({ satz, laedt, fehler, onErneut }: Props) {
    if (satz) {
        return (
            <div className="mt-1">
                <p className="text-3xl font-semibold tabular-nums text-slate-900">{formatProzent(satz.prozent)}</p>
                <p className="text-sm text-slate-700">{bgSatzQuelleText(satz)}</p>
            </div>
        );
    }
    if (laedt) {
        return (
            <div role="status" aria-label="Satz wird geladen" className="mt-2 space-y-2">
                <div className="h-8 w-28 rounded bg-slate-200 motion-safe:animate-pulse" />
                <div className="h-4 w-56 rounded bg-slate-200 motion-safe:animate-pulse" />
            </div>
        );
    }
    return (
        <div className="mt-2 flex flex-wrap items-center gap-2">
            <p role="alert" className="text-sm text-rose-700">{fehler ?? 'Der Satz konnte nicht geladen werden.'}</p>
            <Button variant="outline" size="sm" onClick={onErneut}>
                <RefreshCw aria-hidden className="h-4 w-4" />
                Erneut versuchen
            </Button>
        </div>
    );
}
