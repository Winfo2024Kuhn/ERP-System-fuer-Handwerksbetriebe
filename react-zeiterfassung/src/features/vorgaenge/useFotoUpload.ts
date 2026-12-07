import { useEffect, useRef, useState } from 'react'
import { useToast } from '../../components/ui/toast'
import { fotoErgebnisMeldung, fotoFehlerText, ladeFotosEinzelnHoch, sendeFoto } from '../../lib/fotoUpload'
import type { VorgemerktesFoto } from './bild'

interface Optionen {
    /** Offener Projekt- bzw. Anfrage-Eintrag; `null` nach dem Verlassen. */
    eintragId: number | null
    /** Zieladresse für ein Foto dieses Eintrags. */
    adresse: (id: number) => string
    mitarbeiterId?: number | null
    /** Nach mindestens einem angekommenen Foto, solange der Eintrag noch offen ist. */
    nachHochladen: () => Promise<void> | void
}

export type FotoUpload = ReturnType<typeof useFotoUpload>

/**
 * Fotos an Projekt oder Anfrage hängen: vormerken, einzeln hochladen (eine
 * Anfrage je Foto, sonst sprengen mehrere Fotos die 25-MB-Grenze), Fortschritt
 * und Fehler je Foto. Verlässt der Nutzer den Eintrag, läuft der Upload zu Ende,
 * damit keine Fotos verloren gehen; danach schaltet er nichts mehr um.
 */
export function useFotoUpload({ eintragId, adresse, mitarbeiterId, nachHochladen }: Optionen) {
    const toast = useToast()
    const [offen, setOffen] = useState(false)
    const [fotos, setFotos] = useState<VorgemerktesFoto[]>([])
    const [laeuft, setLaeuft] = useState(false)
    const [fortschritt, setFortschritt] = useState<{ nummer: number; gesamt: number } | null>(null)
    const fotosRef = useRef<VorgemerktesFoto[]>([])
    useEffect(() => { fotosRef.current = fotos }, [fotos])
    // Id des gerade offenen Eintrags (null nach dem Verlassen): Ein laufender Upload darf dann nichts mehr umschalten.
    const aktivIdRef = useRef<number | null>(null)
    useEffect(() => {
        aktivIdRef.current = eintragId
        return () => { aktivIdRef.current = null }
    }, [eintragId])

    // Vorgemerkte Fotos gehören zum offenen Eintrag: beim Wechsel verwerfen …
    const [fotosFuerId, setFotosFuerId] = useState(eintragId)
    if (fotosFuerId !== eintragId) {
        setFotosFuerId(eintragId)
        setFotos([])
    }
    // … und ihre Vorschau-Adressen freigeben, sobald der Eintrag wechselt oder die Seite schließt.
    // Die Aufräumfunktion läuft vor dem Abgleich des Refs, sieht also noch die alten Fotos.
    useEffect(() => () => {
        fotosRef.current.forEach(p => URL.revokeObjectURL(p.url))
    }, [eintragId])

    const hinzufuegen = (dateien: FileList | null) => {
        if (!dateien || dateien.length === 0) return
        const neu = Array.from(dateien).map(file => ({ file, url: URL.createObjectURL(file) }))
        setFotos(vorher => [...vorher, ...neu])
    }

    const entfernen = (index: number) => {
        setFotos(vorher => {
            const ziel = vorher[index]
            if (ziel) URL.revokeObjectURL(ziel.url)
            return vorher.filter((_, i) => i !== index)
        })
    }

    const schliessen = () => {
        setFotos(vorher => {
            vorher.forEach(p => URL.revokeObjectURL(p.url))
            return []
        })
        setOffen(false)
    }

    const hochladen = async () => {
        if (laeuft || fotos.length === 0 || eintragId === null) return
        const id = eintragId
        const headers: Record<string, string> = mitarbeiterId ? { 'X-Mitarbeiter-Id': String(mitarbeiterId) } : {}
        setLaeuft(true)
        setFotos(vorher => vorher.map(p => ({ ...p, fehler: undefined })))
        try {
            const ergebnis = await ladeFotosEinzelnHoch(fotos, {
                senden: p => sendeFoto(adresse(id), p.file, { headers }),
                beiStart: (nummer, gesamt) => setFortschritt({ nummer, gesamt }),
                // Gesendete Fotos sofort aus der Auswahl nehmen, damit sie nie doppelt hochgeladen werden.
                beiErfolg: p => {
                    URL.revokeObjectURL(p.url)
                    setFotos(vorher => vorher.filter(x => x.url !== p.url))
                },
                beiFehler: (p, fehler) => setFotos(vorher => vorher.map(x => x.url === p.url ? { ...x, fehler: fotoFehlerText(fehler.grund) } : x)),
            })
            const nochDa = aktivIdRef.current === id
            if (nochDa && ergebnis.erfolgreich.length > 0) await nachHochladen()
            const meldung = fotoErgebnisMeldung(ergebnis, nochDa)
            if (meldung) toast.error(meldung)
            // Hat der Nutzer den Eintrag verlassen, gibt es nichts mehr, wozu das Fenster gehören könnte.
            if (!nochDa || !meldung) setOffen(false)
        } finally {
            setFortschritt(null)
            setLaeuft(false)
        }
    }

    return { offen, oeffnen: () => setOffen(true), fotos, laeuft, fortschritt, hinzufuegen, entfernen, schliessen, hochladen }
}
