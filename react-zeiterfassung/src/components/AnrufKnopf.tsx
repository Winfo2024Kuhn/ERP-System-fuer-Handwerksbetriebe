import { useState } from 'react'
import { Phone, Smartphone, type LucideIcon } from 'lucide-react'
import { anrufbareNummer } from '../lib/telefon'
import { NummerWaehlenSheet } from './NummerWaehlenSheet'
import { KONTAKT_KNOPF as KNOPF, KONTAKT_LEER } from './kontaktKnopf'

interface Props {
    /** Rohwerte genügen: eine reine Ortsvorwahl oder ein leeres Feld zählt nicht als Nummer. */
    festnetz?: string | null
    mobil?: string | null
}

/**
 * „Anrufen“ in Kontaktkarten der Handy-App (Lieferant, Kunde, Projekt, Anfrage):
 * eine Nummer ruft direkt an (`tel:`), zwei öffnen das Sheet „Nummer wählen“,
 * ohne Nummer steht ein Hinweis.
 */
export function AnrufKnopf({ festnetz: festnetzRoh, mobil: mobilRoh }: Props) {
    const [auswahlOffen, setAuswahlOffen] = useState(false)
    const festnetz = anrufbareNummer(festnetzRoh)
    const mobil = anrufbareNummer(mobilRoh)

    if (festnetz && mobil) {
        return (
            <>
                <button type="button" onClick={() => setAuswahlOffen(true)} className={KNOPF}>
                    <AnrufInhalt icon={Phone} art="Telefon" text="2 Nummern verfügbar" />
                </button>
                <NummerWaehlenSheet offen={auswahlOffen} onOffenChange={setAuswahlOffen} festnetz={festnetz} mobil={mobil} />
            </>
        )
    }
    const einzige = festnetz || mobil
    if (einzige) {
        return (
            <a href={`tel:${einzige}`} className={KNOPF}>
                <AnrufInhalt icon={festnetz ? Phone : Smartphone} art={festnetz ? 'Telefon' : 'Mobil'} text={einzige} />
            </a>
        )
    }
    return <p className={KONTAKT_LEER}>Keine Telefonnummer hinterlegt</p>
}

function AnrufInhalt({ icon: Icon, art, text }: { icon: LucideIcon; art: string; text: string }) {
    return (
        <>
            <span className="w-10 h-10 flex-shrink-0 bg-rose-50 rounded-lg flex items-center justify-center">
                <Icon aria-hidden="true" className="w-5 h-5 text-rose-600" />
            </span>
            <span className="min-w-0 flex-1 text-left">
                <span className="block text-xs text-slate-500">{art}</span>
                <span className="block text-slate-900 font-medium break-all">{text}</span>
            </span>
            <span className="text-rose-600 text-sm font-medium">Anrufen</span>
        </>
    )
}
