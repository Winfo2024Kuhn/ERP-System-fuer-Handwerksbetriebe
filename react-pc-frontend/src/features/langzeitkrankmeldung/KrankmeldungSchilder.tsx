import { AlertTriangle } from 'lucide-react';
import { PHASEN_BADGE } from '../../components/langzeitkrankmeldung/phasen';
import { StatusChip } from '../../components/ui/status-chip';
import type { Krankmeldung } from './krankmeldung';

const SCHILD = 'inline-flex items-center rounded px-2 py-0.5 text-xs font-medium';

/** Schilder oben auf der Karte: laufender Abschnitt bzw. „Lohnfortzahlung vorbei“, bei beendeten Krankmeldungen der Stand. */
export function KrankmeldungSchilder({ meldung }: { meldung: Krankmeldung }) {
    return (
        <div data-testid="schilder" className="mb-1 flex flex-wrap items-center gap-2">
            {meldung.umstellungFaellig && <StatusChip art="achtung" symbol={AlertTriangle}>Lohnfortzahlung vorbei</StatusChip>}
            {meldung.aktuellePhaseTyp && (
                <span className={`${SCHILD} ${PHASEN_BADGE[meldung.aktuellePhaseTyp]}`}>{meldung.aktuellePhaseLabel}</span>
            )}
            {meldung.status !== 'LAUFEND' && <span className={`${SCHILD} bg-slate-100 text-slate-700`}>{meldung.statusLabel}</span>}
        </div>
    );
}
