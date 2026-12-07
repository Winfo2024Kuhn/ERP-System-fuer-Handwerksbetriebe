import { useCallback, useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useToast } from '../../components/ui/toast'
import type { Bild } from './bild'

interface Optionen<T> {
    liste: T[]
    listeLaedt: boolean
    /** Einzelabruf für Einträge außerhalb der Liste (abgeschlossen, Link aus dem Kalender); `null`, wenn es ihn nicht gibt. */
    ladeEinzeln: (id: number) => Promise<T | null>
    ladeBilder: (id: number) => Promise<Bild[]>
    /** Toast, wenn der Eintrag aus der Adresse nicht zu laden ist. */
    nichtGefunden: string
}

/**
 * Offener Eintrag (Projekt oder Anfrage) in der Handy-App: steht als `?id=…` in
 * der Adresse (Zurück führt zur Liste, Links aus dem Kalender öffnen ihn direkt),
 * lädt seine Bilder und verwirft späte Antworten eines vorher geöffneten Eintrags.
 * `ladeEinzeln` und `ladeBilder` müssen stabil sein (Modulfunktionen).
 */
export function useVorgangAuswahl<T extends { id: number }>({ liste, listeLaedt, ladeEinzeln, ladeBilder, nichtGefunden }: Optionen<T>) {
    const toast = useToast()
    const [searchParams, setSearchParams] = useSearchParams()
    const [ausgewaehlt, setAusgewaehlt] = useState<T | null>(null)
    const [bilder, setBilder] = useState<Bild[]>([])
    const [detailLaedt, setDetailLaedt] = useState(false)
    const abrufNr = useRef(0)

    const oeffne = useCallback((eintrag: T) => {
        const nr = ++abrufNr.current
        setAusgewaehlt(eintrag)
        setDetailLaedt(true)
        setBilder([])
        return ladeBilder(eintrag.id)
            .then(daten => { if (nr === abrufNr.current) setBilder(daten) })
            .catch(() => { if (nr === abrufNr.current) toast.error('Bilder konnten nicht geladen werden. Bitte Verbindung prüfen und erneut öffnen.') })
            .finally(() => { if (nr === abrufNr.current) setDetailLaedt(false) })
    }, [ladeBilder, toast])

    useEffect(() => {
        const idParam = searchParams.get('id')
        if (idParam) {
            if (listeLaedt) return
            const id = parseInt(idParam, 10)
            if (Number.isNaN(id) || id === ausgewaehlt?.id) return
            const gefunden = liste.find(e => e.id === id)
            let abgebrochen = false
            const timeoutId = window.setTimeout(() => {
                if (gefunden) {
                    void oeffne(gefunden)
                    return
                }
                // Nicht in der Liste (abgeschlossen oder außerhalb des Limits) -> direkt laden
                void ladeEinzeln(id).then(direkt => {
                    if (abgebrochen) return
                    if (direkt) {
                        void oeffne(direkt)
                    } else {
                        toast.error(nichtGefunden)
                        setSearchParams({}, { replace: true })
                    }
                })
            }, 0)
            return () => {
                abgebrochen = true
                window.clearTimeout(timeoutId)
            }
        } else if (ausgewaehlt) {
            const timeoutId = window.setTimeout(() => {
                abrufNr.current++
                setAusgewaehlt(null)
                setBilder([])
            }, 0)
            return () => window.clearTimeout(timeoutId)
        }
    // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [searchParams, liste, listeLaedt])

    return {
        ausgewaehlt,
        bilder,
        detailLaedt,
        waehle: (id: number) => setSearchParams({ id: String(id) }),
        zurueck: () => setSearchParams({}),
        bilderNeuLaden: () => ausgewaehlt ? oeffne(ausgewaehlt) : Promise.resolve(),
    }
}
