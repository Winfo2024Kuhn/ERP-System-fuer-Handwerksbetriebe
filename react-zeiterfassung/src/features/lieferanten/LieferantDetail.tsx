import { useNavigate } from 'react-router-dom'
import { AlertTriangle, FileText, Truck } from 'lucide-react'
import { AnrufKnopf } from '../../components/AnrufKnopf'
import { AdressKarte, DetailKarte } from '../../components/DetailKarte'
import { AnsprechpartnerKarte } from './AnsprechpartnerKarte'
import type { Lieferant } from './lieferant'

/**
 * Detailansicht eines Lieferanten in der Handy-App: Aktionen (Lieferscheine,
 * Reklamation), Adresse mit Karte/Navigation, Kontakt mit Anruf und die
 * Ansprechpartner.
 */
export function LieferantDetail({ lieferant }: { lieferant: Lieferant }) {
    return (
        <div className="p-4 space-y-4">
            <AktionenKarte lieferantId={lieferant.id} />
            <AdresseKarte lieferant={lieferant} />
            <KontaktKarte lieferant={lieferant} />
            <AnsprechpartnerKarte ansprechpartner={lieferant.ansprechpartner ?? []} />
        </div>
    )
}

const FOKUS = 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2'

function AktionenKarte({ lieferantId }: { lieferantId: number }) {
    const navigate = useNavigate()
    return (
        <DetailKarte titel="Aktionen" icon={AlertTriangle}>
            <div className="grid grid-cols-2 gap-3">
                <button
                    type="button"
                    onClick={() => navigate(`/lieferanten/${lieferantId}/lieferscheine`)}
                    className={`bg-slate-900 hover:bg-slate-800 text-white font-semibold py-4 rounded-xl flex flex-col items-center justify-center gap-2 transition-colors ${FOKUS}`}
                >
                    <FileText aria-hidden="true" className="w-6 h-6" />
                    <span className="text-sm">Lieferscheine</span>
                </button>
                <button
                    type="button"
                    onClick={() => navigate(`/lieferanten/${lieferantId}/reklamationen`)}
                    className={`bg-rose-600 hover:bg-rose-700 text-white font-semibold py-4 rounded-xl flex flex-col items-center justify-center gap-2 transition-colors ${FOKUS}`}
                >
                    <AlertTriangle aria-hidden="true" className="w-6 h-6" />
                    <span className="text-sm">Reklamation</span>
                </button>
            </div>
        </DetailKarte>
    )
}

function AdresseKarte({ lieferant }: { lieferant: Lieferant }) {
    return (
        <AdressKarte
            titel="Adresse"
            strasse={lieferant.strasse}
            plz={lieferant.plz}
            ort={lieferant.ort}
            fehlendeStrasse="-"
            leerText="Keine Adresse hinterlegt"
        />
    )
}

function KontaktKarte({ lieferant }: { lieferant: Lieferant }) {
    return (
        <DetailKarte titel="Kontakt" icon={Truck}>
            <p className="text-lg font-semibold text-slate-900 mb-3">{lieferant.lieferantenname}</p>
            <AnrufKnopf festnetz={lieferant.telefon} mobil={lieferant.mobiltelefon} />
        </DetailKarte>
    )
}
