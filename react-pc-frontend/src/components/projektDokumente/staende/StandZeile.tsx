import { CheckCircle2, Download, Loader2, RotateCcw } from 'lucide-react';
import { Button } from '../../ui/button';
import { StatusChip } from '../../ui/status-chip';
import { formatBytes } from '../../../lib/dateiGroesse';
import { formatDatumUhrzeit } from '../../../lib/datum';
import { anlassText, type DateiStand } from './dateiStaende';
import type { StaendeVorgang } from './useDateiStaende';

interface Props {
    stand: DateiStand;
    vorgang: StaendeVorgang | null;
    /** Warum Wiederherstellen gerade nicht geht, sonst `null`. */
    sperrgrund: string | null;
    onHerunterladen: () => void;
    onWiederherstellen: () => void;
}

/** Ein Stand in der Liste: wann, wie groß, warum, dazu Herunterladen und Wiederherstellen. */
export function StandZeile({ stand, vorgang, sperrgrund, onHerunterladen, onWiederherstellen }: Props) {
    const zeit = formatDatumUhrzeit(stand.gespeichertAm);
    const laeuft = (art: StaendeVorgang['art']) => vorgang?.art === art && vorgang.standId === stand.id;
    const symbol = (art: StaendeVorgang['art'], Symbol: typeof Download) => (laeuft(art)
        ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />
        : <Symbol className="h-4 w-4" aria-hidden="true" />);

    return (
        <li className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
            <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="font-semibold tabular-nums text-slate-900">{zeit}</p>
                {stand.aktuell && <StatusChip art="gut" symbol={CheckCircle2}>Aktuell</StatusChip>}
            </div>
            <p className="mt-0.5 flex flex-wrap justify-between gap-x-4 text-sm text-slate-600">
                <span>{anlassText(stand.anlass)}</span>
                <span className="tabular-nums">{formatBytes(stand.dateigroesse)}</span>
            </p>
            <div className="mt-3 flex flex-wrap gap-2">
                <Button size="sm" variant="outline" disabled={vorgang !== null} onClick={onHerunterladen} aria-label={`Stand vom ${zeit} herunterladen`}>
                    {symbol('herunterladen', Download)}
                    Herunterladen
                </Button>
                {!stand.aktuell && (
                    <Button
                        size="sm"
                        variant="outline"
                        disabled={vorgang !== null || sperrgrund !== null}
                        title={sperrgrund ?? undefined}
                        onClick={onWiederherstellen}
                        aria-label={`Stand vom ${zeit} wiederherstellen`}
                    >
                        {symbol('wiederherstellen', RotateCcw)}
                        Wiederherstellen
                    </Button>
                )}
            </div>
        </li>
    );
}
