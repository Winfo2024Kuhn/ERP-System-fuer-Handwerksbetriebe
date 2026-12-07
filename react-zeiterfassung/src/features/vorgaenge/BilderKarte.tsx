import { useState } from 'react'
import { Camera, Image, Loader2, Plus } from 'lucide-react'
import { ImageViewer } from '../../components/ui/image-viewer'
import { bildUnterschrift, type Bild } from './bild'

/** Grauer Platzhalter, wenn ein Vorschaubild nicht lädt. */
const ERSATZBILD = 'data:image/svg+xml,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><rect fill="%23f1f5f9" width="100" height="100"/><text x="50" y="55" text-anchor="middle" fill="%2394a3b8" font-size="12">Bild</text></svg>'

interface Props {
    titel: string
    bilder: Bild[]
    laeuftHoch: boolean
    onHinzufuegen: () => void
    leerHinweis: string
    /** Alternativtext der Vollansicht, z. B. „Projektbild Vollansicht“. */
    vollansichtAlt: string
}

/**
 * Bilder an Projekt oder Anfrage: Kacheln mit Datum und Kürzel, ein Tipp öffnet
 * die Vollansicht (`ImageViewer`), „+“ öffnet den Foto-Dialog.
 */
export function BilderKarte({ titel, bilder, laeuftHoch, onHinzufuegen, leerHinweis, vollansichtAlt }: Props) {
    const [vollansicht, setVollansicht] = useState<number | null>(null)
    return (
        <div className="bg-white rounded-2xl p-4 border border-slate-200">
            <div className="flex items-center justify-between mb-3">
                <div className="flex items-center gap-2">
                    <Image aria-hidden="true" className="w-4 h-4 text-rose-600" />
                    <span className="font-medium text-slate-700">{titel}</span>
                    <span className="text-xs text-slate-400">({bilder.length})</span>
                </div>
                <button
                    type="button"
                    onClick={onHinzufuegen}
                    aria-label="Fotos hinzufügen"
                    disabled={laeuftHoch}
                    className="flex items-center gap-1 px-3 py-1.5 bg-rose-600 hover:bg-rose-700 text-white text-sm rounded-lg transition-colors disabled:opacity-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2"
                >
                    {laeuftHoch ? (
                        <Loader2 aria-hidden="true" className="w-4 h-4 animate-spin" />
                    ) : (
                        <>
                            <Camera aria-hidden="true" className="w-4 h-4" />
                            <Plus aria-hidden="true" className="w-3 h-3" />
                        </>
                    )}
                </button>
            </div>
            {bilder.length > 0 ? (
                <div className="grid grid-cols-3 gap-2">
                    {bilder.map((bild, idx) => (
                        <BildKachel key={bild.id} bild={bild} nummer={idx + 1} onOeffnen={() => setVollansicht(idx)} />
                    ))}
                </div>
            ) : (
                <div className="text-center py-8 text-slate-400">
                    <Image aria-hidden="true" className="w-10 h-10 mx-auto mb-2 opacity-40" />
                    <p className="text-sm">Noch keine Bilder</p>
                    <p className="text-xs mt-1">{leerHinweis}</p>
                </div>
            )}
            {vollansicht !== null && (
                <ImageViewer
                    src={bilder[vollansicht]?.url ?? null}
                    alt={vollansichtAlt}
                    onClose={() => setVollansicht(null)}
                    images={bilder.map(b => ({ url: b.url, name: b.name }))}
                    startIndex={vollansicht}
                />
            )}
        </div>
    )
}

function BildKachel({ bild, nummer, onOeffnen }: { bild: Bild; nummer: number; onOeffnen: () => void }) {
    const { datum, von } = bildUnterschrift(bild)
    return (
        <div className="flex flex-col">
            <button
                type="button"
                onClick={onOeffnen}
                className="aspect-square rounded-lg overflow-hidden bg-slate-100 ring-rose-500 hover:ring-2 focus-visible:outline-none focus-visible:ring-2 transition-colors touch-manipulation"
            >
                <img
                    src={bild.thumbnailUrl || bild.url}
                    alt={bild.name || `Bild ${nummer}`}
                    className="w-full h-full object-cover pointer-events-none"
                    loading="lazy"
                    onError={(e) => { (e.target as HTMLImageElement).src = ERSATZBILD }}
                />
            </button>
            {/* Kürzung gewollt: Die Kachel ist schmal, Datum und Kürzel sind nur ein Hinweis. */}
            <p className="text-[10px] text-slate-500 mt-1 text-center truncate" data-kuerzung-erlaubt>
                {datum}
                {von && <span className="text-slate-400"> • {von}</span>}
            </p>
        </div>
    )
}
