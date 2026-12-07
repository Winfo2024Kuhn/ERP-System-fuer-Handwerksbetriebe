import { useState } from 'react';
import { ChevronDown, Eye, History, Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { formatDatumUhrzeit } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import { ladeLohnFassungen } from './lohnabrechnungApi';
import type { LohnFassung } from './mitarbeiterTypen';

interface Props {
    lohnabrechnungId: number;
    anzahl: number;
    /** Fassung, deren PDF gerade rechts steht. */
    angezeigtId: number | null;
    onAnsehen: (fassung: LohnFassung) => void;
}

/**
 * „Frühere Fassungen (n)“ im Bearbeiten-Dialog: Stände vor jeder Änderung von Bruttolohn oder PDF.
 * Lädt erst beim Aufklappen; „PDF ansehen“ zeigt die alte PDF rechts in der Vorschau.
 */
export function FruehereFassungen({ lohnabrechnungId, anzahl, angezeigtId, onAnsehen }: Props) {
    const [offen, setOffen] = useState(false);
    const zeigeFehler = useToast().error;
    const geladen = useGeladeneDaten(offen ? `fassungen-${lohnabrechnungId}` : null,
        signal => ladeLohnFassungen(lohnabrechnungId, signal), zeigeFehler, 'Die früheren Fassungen konnten nicht geladen werden.');
    const listeId = `fruehere-fassungen-${lohnabrechnungId}`;
    if (anzahl <= 0) return null;

    return (
        <div className="border-t border-slate-200 pt-3">
            <button type="button" aria-expanded={offen} aria-controls={offen ? listeId : undefined} onClick={() => setOffen(o => !o)}
                className="flex w-full items-center gap-2 rounded text-sm font-medium text-slate-700 hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                <History aria-hidden className="h-4 w-4 text-slate-500" />
                Frühere Fassungen ({anzahl})
                <ChevronDown aria-hidden className={cn('ml-auto h-4 w-4 text-slate-500', offen && 'rotate-180')} />
            </button>
            {offen && geladen.laedt && (
                <p role="status" className="mt-2 flex items-center gap-2 text-sm text-slate-600">
                    <Loader2 aria-hidden className="h-4 w-4 motion-safe:animate-spin" />
                    Frühere Fassungen werden geladen …
                </p>
            )}
            {offen && geladen.fehler && (
                <p role="alert" className="mt-2 text-sm text-rose-700">{geladen.fehler}</p>
            )}
            {offen && geladen.daten && (
                <ul id={listeId} aria-label="Frühere Fassungen" className="mt-2 space-y-2">
                    {geladen.daten.map(f => (
                        <FassungEintrag key={f.id} fassung={f} angezeigt={f.id === angezeigtId} onAnsehen={() => onAnsehen(f)} />
                    ))}
                </ul>
            )}
        </div>
    );
}

function FassungEintrag({ fassung: f, angezeigt, onAnsehen }: { fassung: LohnFassung; angezeigt: boolean; onAnsehen: () => void }) {
    return (
        <li className={cn('flex items-center gap-3 rounded-lg border px-3 py-2 text-sm',
            angezeigt ? 'border-rose-200 bg-rose-50' : 'border-slate-200 bg-white')}>
            <div className="min-w-0 flex-1">
                <p className="font-medium text-slate-800 tabular-nums">{formatDatumUhrzeit(f.ersetztAm)}</p>
                <p className="break-words text-xs text-slate-600">
                    {f.ersetztVon && <>{f.ersetztVon} · </>}
                    <span className="tabular-nums">{f.bruttolohn != null ? `Brutto ${formatEur(f.bruttolohn)}` : 'ohne Bruttolohn'}</span>
                </p>
            </div>
            {f.hatPdf && f.downloadUrl && (
                <Button variant="ghost" size="sm" onClick={onAnsehen} disabled={angezeigt}>
                    <Eye aria-hidden className="h-4 w-4" />
                    PDF ansehen
                </Button>
            )}
        </li>
    );
}
