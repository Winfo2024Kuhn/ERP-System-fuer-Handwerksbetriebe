import { AlertTriangle, RefreshCw } from 'lucide-react';
import { BearbeitenLeiste } from '../../../components/lock/BearbeitenLeiste';
import { GesperrtHinweis } from '../../../components/lock/GesperrtHinweis';
import { LOCK_FEHLER_TEXT, type DokumentSperre } from './useDokumentSperre';

/** Sperr-Status links, Bearbeiten/Fertig rechts. */
export function DokumentSperrLeiste({ sperre }: { sperre: DokumentSperre }) {
    const { lock } = sperre;
    return (
        <div className="flex shrink-0 flex-wrap items-center justify-between gap-3 border-b border-slate-200 bg-slate-50 px-6 py-3">
            <div className="min-w-0 flex-1">
                {lock.status === 'locked-by-other' && <GesperrtHinweis halterName={lock.halterName} seit={lock.seit} />}
                {lock.status === 'loading' && (
                    <div className="flex items-center gap-2 text-sm text-slate-500">
                        <RefreshCw className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />
                        Sperre wird geprüft…
                    </div>
                )}
                {lock.status === 'error' && (
                    <div role="alert" className="flex items-center gap-2 rounded-lg border border-red-300 bg-red-50 px-3 py-2 text-sm font-semibold text-red-700">
                        <AlertTriangle className="h-4 w-4 shrink-0 text-red-600" aria-hidden="true" />
                        {LOCK_FEHLER_TEXT}
                    </div>
                )}
            </div>
            <BearbeitenLeiste
                modus={lock.modus}
                kannBearbeiten={lock.kannBearbeiten}
                verbleibendeSekunden={sperre.idleTimer.verbleibendeSekunden}
                verbindungWeg={lock.verbindungWeg}
                bearbeitenGesperrtGrund={sperre.bearbeitenGesperrtGrund}
                zeigeNurLesenHinweis={sperre.zeigeNurLesenHinweis}
                onBearbeiten={lock.onBearbeiten}
                onFertig={lock.onFertig}
            />
        </div>
    );
}
