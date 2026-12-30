import { useCallback, useEffect, useRef, useState } from 'react'
import { fehlerSatz } from '../../lib/apiAnfrage'
import { speichereEntwurf, type Entwurf } from './entwurfSpeicher'
import { legeFotoAb, loescheFoto } from './fotoWarteschlange'
import { istAbweichung, type PositionsEingabe } from './kontrolle'
import { ladeLage, type Lage } from './kontrolleLaden'
import { istAbsage, sendeKontrolle, type GesendeteKontrolle } from './kontrolleSenden'

/** Solange die KI den Lieferschein nachliest, fragt die Seite von selbst nach, gut zwei Minuten lang. */
const NACHFRAGE_ABSTAND_MS = 5_000
const NACHFRAGEN_HOECHSTENS = 30

/** Eine Lieferung kontrollieren: laden, eintragen (jeder Schritt gesichert), Fotos, speichern. */
export function useKontrolle(id: number) {
    const [lage, setLage] = useState<Lage | null>(null)
    const [fehler, setFehler] = useState<string | null>(null)
    const [sendet, setSendet] = useState(false)
    /** Fotos, die gerade erst aufs Handy geschrieben werden. Vorher darf die Kontrolle nicht weg. */
    const [sichert, setSichert] = useState(0)
    const [nachfragen, setNachfragen] = useState(0)
    /** Immer der neueste Entwurf, damit schnelle Änderungen hintereinander nichts überschreiben. */
    const entwurf = useRef<Entwurf | null>(null)
    const montiert = useRef(false)

    /** Liefert den Satz zum Fehler oder `null`. */
    const lade = useCallback((): Promise<string | null> => ladeLage(id, () => entwurf.current).then(
        neu => {
            if (montiert.current) {
                entwurf.current = neu.entwurf
                setFehler(null)
                // Schon gezeigte Bilder behalten, sonst flackern sie bei jedem Nachfragen.
                setLage(alt => ({ ...neu, fotos: neu.fotos.map(f => ({ ...f, bild: alt?.fotos.find(a => a.id === f.id)?.bild ?? f.bild })) }))
            }
            return null
        },
        (f: unknown) => {
            const satz = fehlerSatz(f, 'Die Lieferung konnte nicht geladen werden.')
            if (montiert.current) setFehler(satz)
            return satz
        },
    ), [id])

    useEffect(() => {
        montiert.current = true
        void lade()
        return () => { montiert.current = false }
    }, [lade])

    const wirdGelesen = !!lage && !lage.detail.kontrolle && lage.detail.positionenWerdenGelesen
    useEffect(() => {
        if (!wirdGelesen || nachfragen >= NACHFRAGEN_HOECHSTENS) return
        const uhr = setTimeout(() => void lade().then(() => setNachfragen(n => n + 1)), NACHFRAGE_ABSTAND_MS)
        return () => clearTimeout(uhr)
    }, [wirdGelesen, nachfragen, lade])

    const neuLaden = useCallback(() => {
        setNachfragen(0)
        return lade()
    }, [lade])

    const merke = useCallback((neu: Entwurf): Promise<void> => {
        entwurf.current = neu
        setLage(alt => alt && { ...alt, entwurf: neu })
        return speichereEntwurf(neu)
    }, [])

    /** Eingabe zu einer Position übernehmen. Ist sie wieder wie vorbelegt, fällt sie weg. */
    const uebernehme = useCallback((eingabe: PositionsEingabe) => {
        if (!entwurf.current || !lage) return
        const position = lage.detail.positionen.find(p => p.schluessel === eingabe.id) ?? null
        const andere = entwurf.current.eingaben
        const eingaben = !istAbweichung(eingabe, position) ? andere.filter(e => e.id !== eingabe.id)
            : andere.some(e => e.id === eingabe.id) ? andere.map(e => e.id === eingabe.id ? eingabe : e)
                : [...andere, eingabe]
        void merke({ ...entwurf.current, eingaben })
    }, [lage, merke])

    const entferneFotos = useCallback(async (ids: string[]) => {
        setLage(alt => alt && { ...alt, fotos: alt.fotos.filter(f => !ids.includes(f.id)) })
        for (const foto of ids) await loescheFoto(foto)
    }, [])

    const entfernePosition = useCallback((positionsId: string) => {
        if (!entwurf.current || !lage) return
        void merke({ ...entwurf.current, eingaben: entwurf.current.eingaben.filter(e => e.id !== positionsId) })
        return entferneFotos(lage.fotos.filter(f => f.position === positionsId).map(f => f.id))
    }, [lage, merke, entferneFotos])

    /** Sichert Fotos nacheinander auf dem Handy. Wirft beim ersten, das nicht mehr passt. */
    const fotografiere = useCallback(async (dateien: File[], position: string | null): Promise<string[]> => {
        const neue: string[] = []
        setSichert(n => n + 1)
        try {
            for (const datei of dateien) {
                const foto = await legeFotoAb(datei, id, position)
                neue.push(foto.id)
                setLage(alt => alt && { ...alt, fotos: [...alt.fotos.filter(f => f.id !== foto.id), foto] })
            }
        } finally {
            setSichert(n => n - 1)
        }
        return neue
    }, [id])

    /** Speichert die Kontrolle. Sagt der Server ab, hat er einen neueren Stand, der wird gleich geladen. */
    const speichere = useCallback(async (): Promise<GesendeteKontrolle> => {
        setSendet(true)
        try {
            const ergebnis = await sendeKontrolle(entwurf.current!, lage!.detail, merke)
            setLage(alt => alt && { ...alt, detail: { ...alt.detail, kontrolle: ergebnis.kontrolle }, fotos: [], hinweis: null })
            return ergebnis
        } catch (f) {
            if (istAbsage(f) && f.status !== 400) await lade()
            throw f
        } finally {
            setSendet(false)
        }
    }, [lage, merke, lade])

    return {
        lage, fehler, sendet, wirdGelesen, dauertLange: wirdGelesen && nachfragen >= NACHFRAGEN_HOECHSTENS, sichertFotos: sichert > 0,
        neuLaden, uebernehme, entfernePosition, fotografiere, entferneFotos, speichere,
    }
}
