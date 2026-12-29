import { useCallback } from 'react'

/** Bild aus dem Speicher des Handys. Die Adresse wird freigegeben, sobald das Bild verschwindet. */
export function BlobBild({ blob, alt, className }: { blob: Blob; alt: string; className?: string }) {
    const setzeBild = useCallback((bild: HTMLImageElement | null) => {
        if (!bild) return
        const adresse = URL.createObjectURL(blob)
        bild.src = adresse
        return () => URL.revokeObjectURL(adresse)
    }, [blob])
    return <img ref={setzeBild} alt={alt} className={className} />
}
