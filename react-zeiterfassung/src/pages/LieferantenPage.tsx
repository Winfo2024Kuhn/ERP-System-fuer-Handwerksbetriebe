import { useNavigate, useSearchParams } from 'react-router-dom'
import { ArrowLeft, Loader2, RefreshCw, Search, Truck } from 'lucide-react'
import { LieferantDetail } from '../features/lieferanten/LieferantDetail'
import { LieferantenListe } from '../features/lieferanten/LieferantenListe'
import { useLieferantenSuche } from '../features/lieferanten/useLieferantenSuche'

interface LieferantenPageProps {
    mitarbeiter: { id: number; name: string } | null
    syncStatus?: 'syncing' | 'done' | 'error'
    onSync?: () => void
}

const KOPF_KNOPF = 'flex-shrink-0 flex h-11 w-11 items-center justify-center hover:bg-slate-100 active:bg-slate-200 rounded-lg transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500'

/**
 * Lieferanten in der Handy-App: Liste mit Suche, ein Tipp öffnet die
 * Detailansicht (`?id=…` in der Adresse, Zurück führt zur Liste).
 */
export default function LieferantenPage({ syncStatus, onSync }: LieferantenPageProps) {
    const navigate = useNavigate()
    const [searchParams, setSearchParams] = useSearchParams()
    const { lieferanten, laedt, suche, setSuche } = useLieferantenSuche()

    const idParam = searchParams.get('id')
    const ausgewaehlt = idParam ? lieferanten.find(l => l.id === Number(idParam)) ?? null : null

    return (
        <div className="h-full flex flex-col bg-slate-50">
            <header className="bg-white border-b border-slate-200 px-4 py-4 safe-area-top">
                {/* min-w-0 + break-words: Ein langer Lieferantenname bricht im Kopf um, statt ihn
                    breiter als den Bildschirm zu machen (sonst liess sich die Seite seitlich schieben). */}
                <div className="flex items-center gap-3">
                    <button
                        type="button"
                        onClick={() => ausgewaehlt ? setSearchParams({}) : navigate('/')}
                        aria-label="Zurück"
                        className={KOPF_KNOPF}
                    >
                        <ArrowLeft aria-hidden="true" className="w-5 h-5 text-slate-600" />
                    </button>
                    <div className="flex min-w-0 items-center gap-3">
                        <div className="w-10 h-10 flex-shrink-0 bg-rose-50 rounded-lg flex items-center justify-center">
                            <Truck aria-hidden="true" className="w-5 h-5 text-rose-600" />
                        </div>
                        <div className="min-w-0">
                            <h1 className="font-bold text-slate-900 break-words">
                                {ausgewaehlt ? ausgewaehlt.lieferantenname : 'Lieferanten'}
                            </h1>
                            {ausgewaehlt?.eigeneKundennummer && (
                                <p className="text-sm text-slate-500 break-words">Kd.-Nr. {ausgewaehlt.eigeneKundennummer}</p>
                            )}
                        </div>
                    </div>
                    {!ausgewaehlt && (
                        <button
                            type="button"
                            onClick={() => onSync?.()}
                            aria-label="Lieferanten aktualisieren"
                            className={`ml-auto ${KOPF_KNOPF}`}
                        >
                            <RefreshCw aria-hidden="true" className={`w-5 h-5 ${laedt || syncStatus === 'syncing' ? 'animate-sync-spin text-rose-600' : 'text-slate-500'}`} />
                        </button>
                    )}
                </div>
            </header>

            {!ausgewaehlt && (
                <div className="p-4 bg-white border-b border-slate-100">
                    <div className="relative">
                        <Search aria-hidden="true" className="absolute left-3 top-1/2 -translate-y-1/2 w-5 h-5 text-slate-400" />
                        <input
                            type="text"
                            value={suche}
                            onChange={(e) => setSuche(e.target.value)}
                            placeholder="Name oder zweiter Name..."
                            aria-label="Lieferant suchen"
                            className="w-full pl-10 pr-4 py-3 bg-slate-50 border border-slate-200 rounded-xl text-slate-900 placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-rose-500"
                        />
                    </div>
                </div>
            )}

            {/* break-words: lange Wörter brechen um, statt seitlich überzustehen */}
            <div className="flex-1 overflow-y-auto overflow-x-hidden break-words">
                {laedt ? (
                    <div className="flex justify-center py-12" role="status" aria-label="Lieferanten werden geladen">
                        <Loader2 aria-hidden="true" className="w-8 h-8 animate-spin text-rose-600" />
                    </div>
                ) : ausgewaehlt ? (
                    <LieferantDetail lieferant={ausgewaehlt} />
                ) : (
                    <LieferantenListe lieferanten={lieferanten} onWaehle={id => setSearchParams({ id: String(id) })} />
                )}
            </div>
        </div>
    )
}
