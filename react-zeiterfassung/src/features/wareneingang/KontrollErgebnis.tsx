import { AlertTriangle, CheckCircle, ChevronRight } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { ZWEITKNOPF } from '../../components/ui/knoepfe'
import { zeitpunktText } from './anzeige'
import type { Kontrolle } from './wareneingang'

/** Gespeicherte Kontrolle: Ergebnis, wer und wann. Ändern lässt sie sich am Handy nicht mehr. */
export function KontrollErgebnis({ kontrolle }: { kontrolle: Kontrolle }) {
    const navigate = useNavigate()
    const passt = kontrolle.ergebnis === 'PASST'
    const Symbol = passt ? CheckCircle : AlertTriangle
    return (
        <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-5">
            <div className="flex items-start gap-3">
                <Symbol aria-hidden="true" className={`h-8 w-8 shrink-0 ${passt ? 'text-emerald-600' : 'text-amber-600'}`} />
                <div className="min-w-0 space-y-1">
                    <h2 className="text-lg font-bold text-slate-900">{passt ? 'Alles passt' : 'Mangel gemeldet'}</h2>
                    <p className="break-words text-sm text-slate-600">Kontrolliert von {kontrolle.von} am {zeitpunktText(kontrolle.am)}</p>
                    {kontrolle.reklamationId !== null && <p className="text-sm text-slate-700">Das Büro hat daraus eine Reklamation bekommen.</p>}
                </div>
            </div>
            {kontrolle.reklamationId !== null && (
                <button type="button" onClick={() => navigate(`/reklamationen/${kontrolle.reklamationId}`)} className={ZWEITKNOPF}>
                    Reklamation ansehen
                    <ChevronRight aria-hidden="true" className="h-5 w-5" />
                </button>
            )}
        </section>
    )
}
