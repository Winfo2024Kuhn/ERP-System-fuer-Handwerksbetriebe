import { useEffect, useRef, useState } from 'react'
import { ImageOff, ZoomIn } from 'lucide-react'
import { ImageViewer } from '../../components/ui/image-viewer'
import { ladeVorschau } from './scanApi'
import { BlobBild } from './BlobBild'

/** Erste Seite in lesbarer Größe. Antippen zeigt sie bildschirmfüllend zum Zoomen. Nie das PDF selbst. */
export function ScanVorschau({ id }: { id: number }) {
    const [bild, setBild] = useState<Blob | null>(null)
    const [fehlt, setFehlt] = useState(false)
    const [gross, setGross] = useState<string | null>(null)
    const adresse = useRef<string | null>(null)

    useEffect(() => {
        let gebraucht = true
        ladeVorschau(id)
            .then(blob => { if (gebraucht) setBild(blob) })
            .catch(() => { if (gebraucht) setFehlt(true) })
        return () => { gebraucht = false }
    }, [id])

    const freigeben = () => {
        if (adresse.current) URL.revokeObjectURL(adresse.current)
        adresse.current = null
    }
    useEffect(() => freigeben, [])

    const oeffne = () => {
        if (!bild) return
        adresse.current = URL.createObjectURL(bild)
        setGross(adresse.current)
    }

    if (fehlt) {
        return (
            <p className="flex h-32 flex-col items-center justify-center gap-2 rounded-xl bg-slate-100 text-sm text-slate-600">
                <ImageOff aria-hidden="true" className="h-6 w-6" />
                Bild nicht verfügbar
            </p>
        )
    }
    if (!bild) return <div role="status" aria-label="Bild wird geladen" className="h-40 rounded-xl bg-slate-200 motion-safe:animate-pulse" />
    return (
        <>
            <button
                type="button"
                onClick={oeffne}
                aria-label="Bild vergrößern"
                className="relative block w-full overflow-hidden rounded-xl border border-slate-200 bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
            >
                <BlobBild blob={bild} alt="Erste Seite des Scans" className="h-40 w-full object-contain" />
                <span aria-hidden="true" className="absolute bottom-2 right-2 flex h-10 w-10 items-center justify-center rounded-full bg-white text-slate-700 shadow-sm">
                    <ZoomIn className="h-5 w-5" />
                </span>
            </button>
            <ImageViewer src={gross} alt="Erste Seite des Scans" onClose={() => { setGross(null); freigeben() }} />
        </>
    )
}
