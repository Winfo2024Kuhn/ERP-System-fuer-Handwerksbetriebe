import { CloudOff, Loader2, RefreshCw, Trash2, XCircle } from 'lucide-react'
import type { LokalerScan } from './scanWarteschlange'
import { ScanBild } from './ScanBild'

const KNOPF = 'flex min-h-12 flex-1 items-center justify-center gap-2 rounded-xl border px-3 text-sm font-semibold focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500'

interface Props {
    scan: LokalerScan
    onErneut: (scan: LokalerScan) => void
    onLoeschen: (scan: LokalerScan) => void
}

/** Ein Scan, der noch auf dem Handy liegt: gespeichert, wartet auf Netz oder wurde abgewiesen. */
export function LokaleKarte({ scan, onErneut, onLoeschen }: Props) {
    const fehler = scan.status === 'fehler'
    const Symbol = fehler ? XCircle : scan.ohneNetz ? CloudOff : Loader2
    return (
        <div className={`rounded-xl border p-3 ${fehler ? 'border-red-300 bg-red-50' : 'border-slate-200 bg-white'}`}>
            <div className="flex min-h-14 items-center gap-3">
                <ScanBild blob={scan.vorschau} />
                <div className="min-w-0 flex-1">
                    <p className="font-semibold text-slate-900">{fehler ? 'Nicht hochgeladen' : 'Neuer Scan'}</p>
                    {scan.lieferantName && <p className="break-words text-sm text-slate-600">{scan.lieferantName}</p>}
                    <p className={`mt-1 flex items-start gap-1.5 text-sm font-medium ${fehler ? 'text-red-800' : 'text-slate-600'}`}>
                        <Symbol aria-hidden="true" className={`mt-0.5 h-4 w-4 shrink-0 ${Symbol === Loader2 ? 'motion-safe:animate-spin' : ''}`} />
                        <span>
                            {fehler ? scan.fehler : scan.ohneNetz
                                ? 'Auf dem Handy gespeichert. Wird hochgeladen, sobald du Netz hast.'
                                : 'Wird hochgeladen …'}
                        </span>
                    </p>
                </div>
            </div>
            {fehler && (
                <div className="mt-3 flex flex-wrap gap-2">
                    <button type="button" onClick={() => onErneut(scan)} className={`${KNOPF} border-slate-300 bg-white text-slate-900 active:bg-slate-100`}>
                        <RefreshCw aria-hidden="true" className="h-4 w-4" />
                        Erneut versuchen
                    </button>
                    <button type="button" onClick={() => onLoeschen(scan)} className={`${KNOPF} border-red-300 bg-white text-red-700 active:bg-red-100`}>
                        <Trash2 aria-hidden="true" className="h-4 w-4" />
                        Löschen
                    </button>
                </div>
            )}
        </div>
    )
}
