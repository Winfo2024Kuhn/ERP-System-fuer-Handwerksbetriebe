import type { ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import { AlertTriangle, FileText, MapPin, Navigation, Truck, type LucideIcon } from 'lucide-react'
import { AnrufKnopf } from '../../components/AnrufKnopf'
import { adresseZeile, openExternalMap } from '../../lib/karte'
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

function Karte({ titel, icon: Icon, children }: { titel: string; icon: LucideIcon; children: ReactNode }) {
    return (
        <div className="bg-white rounded-2xl p-4 border border-slate-200">
            <div className="flex items-center gap-2 mb-4">
                <Icon aria-hidden="true" className="w-4 h-4 text-rose-600" />
                <span className="font-medium text-slate-700">{titel}</span>
            </div>
            {children}
        </div>
    )
}

const FOKUS = 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2'

function AktionenKarte({ lieferantId }: { lieferantId: number }) {
    const navigate = useNavigate()
    return (
        <Karte titel="Aktionen" icon={AlertTriangle}>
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
        </Karte>
    )
}

function AdresseKarte({ lieferant }: { lieferant: Lieferant }) {
    const adresse = adresseZeile(lieferant.strasse, lieferant.plz, lieferant.ort)
    return (
        <Karte titel="Adresse" icon={MapPin}>
            <div className="space-y-2 mb-4">
                {adresse ? (
                    <>
                        <p className="text-slate-900 font-medium">{lieferant.strasse || '-'}</p>
                        <p className="text-slate-600">{lieferant.plz || ''} {lieferant.ort || ''}</p>
                    </>
                ) : (
                    <p className="text-slate-400 text-sm">Keine Adresse hinterlegt</p>
                )}
            </div>
            <div className="grid grid-cols-2 gap-3">
                <button
                    type="button"
                    onClick={() => openExternalMap(adresse, false)}
                    className={`bg-slate-100 hover:bg-slate-200 text-slate-700 font-medium py-3 rounded-xl flex items-center justify-center gap-2 transition-colors ${FOKUS}`}
                >
                    <MapPin aria-hidden="true" className="w-4 h-4" />
                    Karte
                </button>
                <button
                    type="button"
                    onClick={() => openExternalMap(adresse, true)}
                    className={`bg-rose-600 hover:bg-rose-700 text-white font-medium py-3 rounded-xl flex items-center justify-center gap-2 transition-colors ${FOKUS}`}
                >
                    <Navigation aria-hidden="true" className="w-4 h-4" />
                    Navigation
                </button>
            </div>
        </Karte>
    )
}

function KontaktKarte({ lieferant }: { lieferant: Lieferant }) {
    return (
        <Karte titel="Kontakt" icon={Truck}>
            <p className="text-lg font-semibold text-slate-900 mb-3">{lieferant.lieferantenname}</p>
            <AnrufKnopf festnetz={lieferant.telefon} mobil={lieferant.mobiltelefon} />
        </Karte>
    )
}
