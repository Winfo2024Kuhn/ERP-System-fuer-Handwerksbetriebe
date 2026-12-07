import { useRef } from 'react'
import { Camera, FolderOpen, Loader2, X, type LucideIcon } from 'lucide-react'
import { fortschrittText } from '../../lib/fotoUpload'
import type { FotoUpload } from './useFotoUpload'

/**
 * Bottom-Sheet „Fotos hochladen“ für Projekt und Anfrage: Foto aufnehmen oder
 * aus der Galerie wählen, vorgemerkte Fotos mit Fehlergrund, Fortschritt und
 * „Hochladen“. Zustand und Ablauf kommen aus `useFotoUpload`.
 */
export function FotoUploadSheet({ upload }: { upload: FotoUpload }) {
    const kameraRef = useRef<HTMLInputElement>(null)
    const galerieRef = useRef<HTMLInputElement>(null)
    const { offen, fotos, laeuft, fortschritt } = upload
    if (!offen) return null

    const dateienGewaehlt = (e: React.ChangeEvent<HTMLInputElement>) => {
        upload.hinzufuegen(e.target.files)
        e.target.value = ''
    }

    return (
        <div role="dialog" aria-modal="true" aria-label="Fotos hochladen" className="fixed inset-0 bg-black/50 z-50 flex items-end justify-center">
            <input ref={kameraRef} type="file" accept="image/*" capture="environment" onChange={dateienGewaehlt} className="hidden" />
            <input ref={galerieRef} type="file" accept="image/*" multiple onChange={dateienGewaehlt} className="hidden" />
            <div className="bg-white w-full max-w-md rounded-t-2xl p-6 pb-8 animate-slide-up">
                <div className="flex items-center justify-between mb-6">
                    <h3 className="text-lg font-bold text-slate-900">
                        {fotos.length > 0 ? `${fotos.length} Bild${fotos.length === 1 ? '' : 'er'} bereit` : 'Bild hinzufügen'}
                    </h3>
                    <button
                        type="button"
                        onClick={upload.schliessen}
                        disabled={laeuft}
                        aria-label="Schließen"
                        className="p-2 hover:bg-slate-100 rounded-full transition-colors disabled:opacity-50"
                    >
                        <X aria-hidden="true" className="w-5 h-5 text-slate-500" />
                    </button>
                </div>

                {fotos.length > 0 && (
                    <div className="grid grid-cols-3 gap-2 mb-4 max-h-56 overflow-auto">
                        {fotos.map((p, idx) => (
                            <div key={p.url} className="relative aspect-square">
                                <img src={p.url} alt={`Bild ${idx + 1}`} className={`w-full h-full object-cover rounded-lg ${p.fehler ? 'border-2 border-rose-500' : ''}`} />
                                {p.fehler && (
                                    <p className="absolute inset-x-0 bottom-0 rounded-b-lg bg-rose-600 px-1 py-0.5 text-center text-xs font-medium leading-tight text-white">
                                        {p.fehler}
                                    </p>
                                )}
                                <button
                                    type="button"
                                    onClick={() => upload.entfernen(idx)}
                                    disabled={laeuft}
                                    aria-label="Bild entfernen"
                                    className="absolute top-1 right-1 p-1 bg-rose-600 hover:bg-rose-700 text-white rounded-full shadow transition-colors disabled:opacity-50"
                                >
                                    <X aria-hidden="true" className="w-3 h-3" />
                                </button>
                            </div>
                        ))}
                    </div>
                )}

                <div className="space-y-3">
                    <QuelleKnopf
                        icon={Camera}
                        symbolFlaeche="bg-rose-100 text-rose-600"
                        titel={fotos.length > 0 ? 'Weiteres Foto aufnehmen' : 'Foto aufnehmen'}
                        text="Kamera öffnen"
                        gesperrt={laeuft}
                        onClick={() => kameraRef.current?.click()}
                    />
                    <QuelleKnopf
                        icon={FolderOpen}
                        symbolFlaeche="bg-slate-100 text-slate-600"
                        titel="Aus Galerie wählen"
                        text="Vorhandene Bilder auswählen"
                        gesperrt={laeuft}
                        onClick={() => galerieRef.current?.click()}
                    />
                </div>

                {fortschritt && (
                    <div role="status" aria-live="polite" className="mt-4">
                        <p className="flex items-center gap-2 text-sm font-medium text-slate-700">
                            <Loader2 className="w-4 h-4 animate-spin text-rose-600" aria-hidden="true" />
                            {fortschrittText(fortschritt.nummer, fortschritt.gesamt)}
                        </p>
                        <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-slate-100">
                            <div
                                className="h-full rounded-full bg-rose-600 motion-safe:transition-[width]"
                                style={{ width: `${((fortschritt.nummer - 1) / fortschritt.gesamt) * 100}%` }}
                            />
                        </div>
                    </div>
                )}

                {fotos.length > 0 && (
                    <button
                        type="button"
                        onClick={() => void upload.hochladen()}
                        disabled={laeuft}
                        className="w-full mt-4 py-3 bg-rose-600 hover:bg-rose-700 disabled:bg-slate-300 text-white font-medium rounded-xl flex items-center justify-center gap-2 transition-colors"
                    >
                        {laeuft ? (
                            <Loader2 aria-hidden="true" className="w-5 h-5 animate-spin" />
                        ) : fotos.some(p => p.fehler) ? (
                            <>Erneut versuchen ({fotos.length})</>
                        ) : (
                            <>Hochladen ({fotos.length})</>
                        )}
                    </button>
                )}

                <button
                    type="button"
                    onClick={upload.schliessen}
                    disabled={laeuft}
                    className="w-full mt-4 py-3 text-slate-500 font-medium disabled:opacity-50"
                >
                    Abbrechen
                </button>
            </div>
        </div>
    )
}

interface QuelleProps {
    icon: LucideIcon
    symbolFlaeche: string
    titel: string
    text: string
    gesperrt: boolean
    onClick: () => void
}

function QuelleKnopf({ icon: Icon, symbolFlaeche, titel, text, gesperrt, onClick }: QuelleProps) {
    return (
        <button
            type="button"
            onClick={onClick}
            disabled={gesperrt}
            className="w-full bg-slate-50 hover:bg-slate-100 border border-slate-200 rounded-xl p-4 flex items-center gap-4 transition-colors disabled:opacity-50"
        >
            <span className={`w-12 h-12 flex-shrink-0 rounded-full flex items-center justify-center ${symbolFlaeche}`}>
                <Icon aria-hidden="true" className="w-6 h-6" />
            </span>
            <span className="flex-1 text-left">
                <span className="block font-medium text-slate-900">{titel}</span>
                <span className="block text-sm text-slate-500">{text}</span>
            </span>
        </button>
    )
}
