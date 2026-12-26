import { useCallback, useEffect, useRef, useState } from 'react'
import { useConfirm } from '../../components/ui/confirm-dialog'
import { useToast } from '../../components/ui/toast'
import { leseFehlermeldung } from '../../lib/apiFehler'
import { rueckzugFrage, zurueckziehenFrage } from '../../lib/urlaubsantrag'
import { ladeMeineAntraege, zieheZurueck, type AntragFilter, type MeinAntrag } from './meineAntraegeApi'

const LADEFEHLER = 'Anträge konnten nicht geladen werden.'
const OHNE_NETZ = 'Zurückziehen braucht Verbindung. Versuch es noch einmal, sobald du wieder Netz hast.'

/**
 * Die eigenen Anträge seitenweise, nach Stand gefiltert, samt Zurückziehen.
 * Scheitert das Laden (Funkloch), bleibt stehen, was schon da ist.
 */
export function useMeineAntraege(onGeaendert: () => void) {
    const toast = useToast()
    const confirm = useConfirm()
    const [filter, setFilter] = useState<AntragFilter>('ALLE')
    const [eintraege, setEintraege] = useState<MeinAntrag[]>([])
    const [gesamt, setGesamt] = useState(0)
    const [seite, setSeite] = useState(0)
    const [laedt, setLaedt] = useState(true)
    const [fehler, setFehler] = useState(false)
    const [laeuftId, setLaeuftId] = useState<number | null>(null)
    // Nur die jüngste Abfrage zählt: Eine späte Antwort zum alten Filter wird verworfen.
    const abfrage = useRef(0)

    const hole = useCallback((welcher: AntragFilter, welcheSeite: number) => {
        const nummer = ++abfrage.current
        return ladeMeineAntraege(welcher, welcheSeite)
            .then(daten => {
                if (nummer !== abfrage.current) return
                // Kam inzwischen ein Antrag dazu, rutscht einer doppelt herein.
                setEintraege(alt => welcheSeite === 0 ? daten.eintraege : [...alt, ...daten.eintraege.filter(neu => !alt.some(a => a.id === neu.id))])
                setGesamt(daten.gesamt)
                setSeite(welcheSeite)
                setFehler(false)
            })
            .catch(err => {
                if (nummer !== abfrage.current) return
                console.error('Anträge nicht geladen', err)
                setFehler(true)
                toast.error(LADEFEHLER)
            })
            .finally(() => { if (nummer === abfrage.current) setLaedt(false) })
    }, [toast])

    useEffect(() => { void hole(filter, 0) }, [filter, hole])

    const lade = (welcheSeite: number) => {
        setLaedt(true)
        return hole(filter, welcheSeite)
    }

    const waehleFilter = (neu: AntragFilter) => {
        if (neu === filter) return
        setLaedt(true)
        setFehler(false)
        setEintraege([])
        setGesamt(0)
        setFilter(neu)
    }

    const zurueckziehen = async (antrag: MeinAntrag) => {
        const mitAdmin = antrag.rueckzug === 'MIT_GENEHMIGUNG'
        const danach = antrag.status === 'GENEHMIGT'
            ? 'Er wird sofort storniert, eingetragene Tage verschwinden aus dem Kalender.'
            : 'Du kannst danach jederzeit neu beantragen.'
        const bestaetigt = await confirm({
            title: mitAdmin ? 'Zurückziehen beantragen?' : 'Antrag zurückziehen?',
            message: mitAdmin ? rueckzugFrage(antrag) : `${zurueckziehenFrage(antrag)} ${danach}`,
            confirmLabel: mitAdmin ? 'Zurückziehen beantragen' : 'Zurückziehen',
            cancelLabel: 'Abbrechen',
            variant: 'warning',
        })
        if (!bestaetigt) return
        setLaeuftId(antrag.id)
        try {
            const res = await zieheZurueck(antrag.id)
            if (!res.ok) {
                toast.error(await leseFehlermeldung(res, 'Der Antrag konnte nicht zurückgezogen werden.'))
                // Meist hat inzwischen jemand entschieden: den aktuellen Stand zeigen.
                void lade(0)
                return
            }
            const neu = await res.json() as MeinAntrag
            if (filter === 'ALLE' || filter === neu.status) setEintraege(alt => alt.map(a => a.id === neu.id ? neu : a))
            else void lade(0)
            toast.success(neu.status === 'STORNIERT' ? 'Antrag zurückgezogen.' : 'Zurückziehen beantragt. Ein Admin entscheidet darüber.')
            onGeaendert()
        } catch (err) {
            console.error('Zurückziehen fehlgeschlagen', err)
            toast.error(OHNE_NETZ)
        } finally {
            setLaeuftId(null)
        }
    }

    return {
        filter, waehleFilter, eintraege, laedt, fehler, laeuftId, zurueckziehen,
        gibtMehr: gesamt > eintraege.length, mehrLaden: () => lade(seite + 1), neuLaden: () => lade(0),
    }
}
