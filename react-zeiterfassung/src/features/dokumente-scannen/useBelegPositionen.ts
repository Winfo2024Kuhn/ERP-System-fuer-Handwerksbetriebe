import { useCallback, useEffect, useState } from 'react'
import { istVoruebergehenderFehler } from '../../services/buchungsWarteschlange'
import type { BelegPositionen } from './positionen'
import { ApiFehler } from '../../lib/apiAnfrage'
import { ladePositionen } from './scanApi'

const ABSTAENDE_MS = [1500, 3000, 5000, 10_000]

/** Lädt die Positionen eines Kassenbons und fragt nach, solange sie noch gelesen werden. */
export function useBelegPositionen(id: number) {
    const [beleg, setBeleg] = useState<BelegPositionen | null>(null)
    const [fehler, setFehler] = useState<{ text: string; endgueltig: boolean } | null>(null)
    const [gewaehlt, setGewaehlt] = useState<ReadonlySet<number>>(new Set())

    useEffect(() => {
        let aktiv = true
        let timer: ReturnType<typeof setTimeout>
        let runde = 0
        const lade = () => {
            ladePositionen(id).then(daten => {
                if (!aktiv) return true
                setFehler(null)
                setBeleg(daten)
                if (daten.kiAnalyseStatus !== 'DONE' && daten.kiAnalyseStatus !== 'FAILED') return false
                setGewaehlt(new Set(daten.positionen.filter(p => p.istFuerFirma).map(p => p.id)))
                return true
            }, (f: unknown) => {
                const status = f instanceof ApiFehler ? f.status : 0
                const endgueltig = status !== 0 && !istVoruebergehenderFehler(status)
                if (aktiv) setFehler({ text: f instanceof ApiFehler ? f.message : 'Die Positionen konnten nicht geladen werden.', endgueltig })
                return endgueltig
            }).then(fertig => {
                if (aktiv && !fertig) timer = setTimeout(lade, ABSTAENDE_MS[Math.min(runde++, ABSTAENDE_MS.length - 1)])
            })
        }
        lade()
        return () => {
            aktiv = false
            clearTimeout(timer)
        }
    }, [id])

    const schalte = useCallback((position: number) => setGewaehlt(alt => {
        const neu = new Set(alt)
        if (!neu.delete(position)) neu.add(position)
        return neu
    }), [])

    return { beleg, fehler, gewaehlt, setGewaehlt, schalte }
}
