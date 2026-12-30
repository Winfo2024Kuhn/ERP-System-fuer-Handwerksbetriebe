import { useId, useRef, useState } from 'react'
import { Camera, Images, Loader2, X } from 'lucide-react'
import { useToast } from '../../components/ui/toast'
import { ZWEITKNOPF } from '../../components/ui/knoepfe'
import { BlobBild } from '../dokumente-scannen/BlobBild'
import type { EntwurfsFoto } from './fotoWarteschlange'
import { MAX_FOTOS } from './kontrolle'

interface Props {
    fotos: EntwurfsFoto[]
    /** Wie viele Fotos die ganze Lieferung noch verträgt. */
    frei: number
    onNeu: (dateien: File[]) => Promise<unknown>
    onEntfernen: (id: string) => void
}

/** Fotos aufnehmen oder aus der Galerie wählen. Jedes ist sofort auf dem Handy gesichert. */
export function FotoAuswahl({ fotos, frei, onNeu, onEntfernen }: Props) {
    const toast = useToast()
    const kamera = useRef<HTMLInputElement>(null)
    const galerie = useRef<HTMLInputElement>(null)
    const [sichert, setSichert] = useState(false)
    const kameraId = useId()

    const gewaehlt = (e: React.ChangeEvent<HTMLInputElement>) => {
        const dateien = [...e.target.files ?? []]
        e.target.value = ''
        if (dateien.length === 0) return
        if (dateien.length > frei) toast.warning(`Höchstens ${MAX_FOTOS} Fotos je Lieferung. Nicht alle Fotos wurden hinzugefügt.`)
        setSichert(true)
        onNeu(dateien.slice(0, frei))
            .catch(() => toast.error('Das Foto konnte nicht gesichert werden. Mach auf deinem Handy Speicher frei und versuch es noch einmal.'))
            .finally(() => setSichert(false))
    }

    return (
        <div className="space-y-3">
            <label htmlFor={kameraId} className="sr-only">Foto aufnehmen</label>
            <input id={kameraId} ref={kamera} type="file" accept="image/*" capture="environment" onChange={gewaehlt} className="hidden" />
            <input ref={galerie} type="file" accept="image/*" multiple aria-label="Fotos aus der Galerie" onChange={gewaehlt} className="hidden" />
            {fotos.length > 0 && (
                <ul className="grid grid-cols-3 gap-2">
                    {fotos.map((foto, i) => (
                        <li key={foto.id} className="relative aspect-square">
                            <BlobBild blob={foto.bild} alt={`Foto ${i + 1}`} className="h-full w-full rounded-lg border border-slate-200 object-cover" />
                            <button
                                type="button"
                                onClick={() => onEntfernen(foto.id)}
                                aria-label={`Foto ${i + 1} entfernen`}
                                className="absolute right-0 top-0 flex h-12 w-12 items-start justify-end p-1.5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                            >
                                <span className="flex h-7 w-7 items-center justify-center rounded-full bg-slate-900/80 text-white"><X aria-hidden="true" className="h-4 w-4" /></span>
                            </button>
                        </li>
                    ))}
                </ul>
            )}
            <div className="flex gap-2">
                <button type="button" onClick={() => kamera.current?.click()} disabled={sichert || frei <= 0} className={ZWEITKNOPF}>
                    {sichert ? <Loader2 aria-hidden="true" className="h-5 w-5 shrink-0 motion-safe:animate-spin" /> : <Camera aria-hidden="true" className="h-5 w-5 shrink-0" />}
                    Foto aufnehmen
                </button>
                <button type="button" onClick={() => galerie.current?.click()} disabled={sichert || frei <= 0} aria-label="Aus Galerie wählen" className={`${ZWEITKNOPF} !w-14 shrink-0 !px-0`}>
                    <Images aria-hidden="true" className="h-5 w-5" />
                </button>
            </div>
            {frei <= 0 && <p className="text-sm text-slate-600">Mehr als {MAX_FOTOS} Fotos je Lieferung gehen nicht.</p>}
        </div>
    )
}
