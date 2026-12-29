import { useRef, type ChangeEvent } from 'react'
import { FileUp, ScanLine } from 'lucide-react'

/** Fest unten in der Daumenzone: groß „Scannen“, daneben ruhig „PDF auswählen“. */
export function ScanLeiste({ onScannen, onPdf }: { onScannen: () => void; onPdf: (dateien: File[]) => void }) {
    const eingabe = useRef<HTMLInputElement>(null)
    const gewaehlt = (event: ChangeEvent<HTMLInputElement>) => {
        const dateien = Array.from(event.target.files ?? [])
        // Sonst löst dieselbe Datei beim zweiten Mal nichts aus.
        event.target.value = ''
        if (dateien.length > 0) onPdf(dateien)
    }
    return (
        <footer className="flex items-stretch gap-3 border-t border-slate-200 bg-white p-3">
            <button
                type="button"
                onClick={() => eingabe.current?.click()}
                className="flex min-h-14 w-24 shrink-0 flex-col items-center justify-center gap-0.5 rounded-xl text-xs font-medium text-slate-700 active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
            >
                <FileUp aria-hidden="true" className="h-5 w-5" />
                PDF auswählen
            </button>
            <input ref={eingabe} type="file" accept="application/pdf" multiple onChange={gewaehlt} aria-label="PDF-Datei" className="hidden" tabIndex={-1} />
            <button
                type="button"
                onClick={onScannen}
                className="flex min-h-14 flex-1 items-center justify-center gap-2 rounded-xl bg-rose-600 text-lg font-bold text-white active:bg-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2"
            >
                <ScanLine aria-hidden="true" className="h-6 w-6" />
                Scannen
            </button>
        </footer>
    )
}
