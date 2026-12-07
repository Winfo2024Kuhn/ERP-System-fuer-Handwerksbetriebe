import type { ReactNode } from 'react'
import { MapPin, Navigation, type LucideIcon } from 'lucide-react'
import { adresseZeile, openExternalMap } from '../lib/karte'

/** Weiße Karte mit Symbol und Titel in den Detailansichten der Handy-App. */
export function DetailKarte({ titel, icon: Icon, children }: { titel: string; icon: LucideIcon; children: ReactNode }) {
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

interface AdressKarteProps {
    titel: string
    strasse?: string | null
    plz?: string | null
    ort?: string | null
    /** Ohne Adresse statt der Zeilen anzeigen (z. B. „Keine Adresse hinterlegt“). */
    leerText?: string
    /** Steht da, wenn nur die Straße fehlt (z. B. „-“). */
    fehlendeStrasse?: string
}

/** Adresse mit „Karte“ und „Navigation“ (öffnet die Karten-App über `openExternalMap`). */
export function AdressKarte({ titel, strasse, plz, ort, leerText, fehlendeStrasse }: AdressKarteProps) {
    const adresse = adresseZeile(strasse, plz, ort)
    return (
        <DetailKarte titel={titel} icon={MapPin}>
            <div className="space-y-2 mb-4">
                {!adresse && leerText ? (
                    <p className="text-slate-400 text-sm">{leerText}</p>
                ) : (
                    <>
                        <p className="text-slate-900 font-medium">{strasse || fehlendeStrasse}</p>
                        <p className="text-slate-600">{plz} {ort}</p>
                    </>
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
        </DetailKarte>
    )
}

interface KundenAngabenProps {
    kundennummer?: string | null
    ansprechpartner?: string | null
    className?: string
}

/** Kundennummer und Ansprechpartner als Beschriftung und Wert; ohne beides nichts. */
export function KundenAngaben({ kundennummer, ansprechpartner, className = 'space-y-3' }: KundenAngabenProps) {
    if (!kundennummer && !ansprechpartner) return null
    return (
        <div className={className}>
            {kundennummer && <Angabe beschriftung="Kundennummer" wert={kundennummer} />}
            {ansprechpartner && <Angabe beschriftung="Ansprechpartner" wert={ansprechpartner} />}
        </div>
    )
}

function Angabe({ beschriftung, wert }: { beschriftung: string; wert: string }) {
    return (
        <div>
            <p className="text-xs text-slate-500">{beschriftung}</p>
            <p className="text-slate-900 font-medium">{wert}</p>
        </div>
    )
}
