import type { ReactNode } from 'react'
import { ArrowLeft, RefreshCw, type LucideIcon } from 'lucide-react'

/** Kopf-Knöpfe: 44 px Tippfläche, nur Farbrückmeldung. */
const KOPF_KNOPF = 'flex-shrink-0 flex h-11 w-11 items-center justify-center hover:bg-slate-100 active:bg-slate-200 rounded-lg transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500'

interface Props {
    icon: LucideIcon
    titel: string
    untertitel?: string | null
    onZurueck: () => void
    /** (i) neben dem Titel, ein `InfoButton`. */
    info?: ReactNode
    /** Nur in der Liste: Knopf zum Abgleichen, dreht sich beim Laden. */
    aktualisieren?: { label: string; onClick: () => void; dreht: boolean }
}

/**
 * Seitenkopf der Listen-Seiten der Handy-App (Projekte, Anfragen, Kunden,
 * Lieferanten): Zurück, Symbol, Titel mit Untertitel und in der Liste
 * „aktualisieren“. Lange Titel brechen um, statt den Kopf zu verbreitern.
 */
export function ListenKopf({ icon: Icon, titel, untertitel, onZurueck, info, aktualisieren }: Props) {
    return (
        <header className="bg-white border-b border-slate-200 px-4 py-4 safe-area-top">
            {/* min-w-0 + break-words: Ein langer Name bricht im Kopf um, statt ihn breiter als
                den Bildschirm zu machen (sonst liess sich die Seite seitlich schieben). */}
            <div className="flex items-center gap-3">
                <button type="button" onClick={onZurueck} aria-label="Zurück" className={KOPF_KNOPF}>
                    <ArrowLeft aria-hidden="true" className="w-5 h-5 text-slate-600" />
                </button>
                <div className="flex min-w-0 items-center gap-3">
                    <div className="w-10 h-10 flex-shrink-0 bg-rose-50 rounded-lg flex items-center justify-center">
                        <Icon aria-hidden="true" className="w-5 h-5 text-rose-600" />
                    </div>
                    <div className="min-w-0">
                        <h1 className="font-bold text-slate-900 break-words">{titel}</h1>
                        {untertitel && <p className="text-sm text-slate-500 break-words">{untertitel}</p>}
                    </div>
                </div>
                {info && <div className="ml-auto shrink-0">{info}</div>}
                {aktualisieren && (
                    <button
                        type="button"
                        onClick={aktualisieren.onClick}
                        aria-label={aktualisieren.label}
                        className={`${info ? '' : 'ml-auto'} ${KOPF_KNOPF}`}
                    >
                        <RefreshCw aria-hidden="true" className={`w-5 h-5 ${aktualisieren.dreht ? 'animate-sync-spin text-rose-600' : 'text-slate-500'}`} />
                    </button>
                )}
            </div>
        </header>
    )
}
