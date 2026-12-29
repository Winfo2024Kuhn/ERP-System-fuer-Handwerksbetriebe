import { useEffect, useRef, useState } from 'react'
import { FileText } from 'lucide-react'
import { cn } from '../../lib/utils'
import { BlobBild } from './BlobBild'
import { kleineVorschau } from './vorschauLader'

const RAHMEN = 'flex h-16 w-12 shrink-0 items-center justify-center overflow-hidden rounded-lg border border-slate-200 bg-slate-50'

/** Kleines Bild der ersten Seite; ohne Bild ein Blatt-Symbol. Schmuck, daher ohne Vorlesetext. */
export function ScanBild({ blob, className }: { blob: Blob | null; className?: string }) {
    return (
        <span className={cn(RAHMEN, className)}>
            {blob
                ? <BlobBild blob={blob} alt="" className="h-full w-full object-cover object-top" />
                : <FileText aria-hidden="true" className="h-6 w-6 text-slate-400" />}
        </span>
    )
}

/** Dasselbe für einen Scan auf dem Server. Lädt erst, wenn die Karte in Sicht kommt. */
export function ServerScanBild({ id, hatVorschau, className }: { id: number; hatVorschau: boolean; className?: string }) {
    const platz = useRef<HTMLSpanElement>(null)
    const [bild, setBild] = useState<Blob | null>(null)
    const [fertig, setFertig] = useState(false)

    useEffect(() => {
        if (!hatVorschau || !platz.current) return
        let gebraucht = true
        const lade = () => {
            kleineVorschau(id, () => gebraucht)
                .then(blob => { if (gebraucht) setBild(blob) })
                // Ohne Bild bleibt das Blatt-Symbol. Die Karte sagt auch so alles Nötige.
                .catch(() => undefined)
                .finally(() => { if (gebraucht) setFertig(true) })
        }
        if (typeof IntersectionObserver !== 'function') {
            lade()
            return () => { gebraucht = false }
        }
        const beobachter = new IntersectionObserver(eintraege => {
            if (!eintraege.some(e => e.isIntersecting)) return
            beobachter.disconnect()
            lade()
        }, { rootMargin: '200px' })
        beobachter.observe(platz.current)
        return () => {
            gebraucht = false
            beobachter.disconnect()
        }
    }, [id, hatVorschau])

    return (
        <span ref={platz} className="shrink-0">
            {hatVorschau && !fertig
                ? <span aria-hidden="true" className={cn(RAHMEN, 'bg-slate-100 motion-safe:animate-pulse', className)} />
                : <ScanBild blob={bild} className={className} />}
        </span>
    )
}
