import { AlertTriangle, RefreshCw } from 'lucide-react'
import { ZWEITKNOPF } from './ui/knoepfe'

/** Etwas konnte nicht geladen werden: Satz dazu und „Neu laden“, klar verschieden von einer leeren Liste. */
export function LadeFehler({ text, onNeuLaden }: { text: string; onNeuLaden: () => void }) {
    return (
        <div className="space-y-3 rounded-xl border border-amber-300 bg-amber-50 p-4">
            <p className="flex items-start gap-2 text-sm font-medium text-amber-900">
                <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                {/* Eigenes Element, damit der Satz allein vorgelesen wird. */}
                <span>{text}</span>
            </p>
            <button type="button" onClick={onNeuLaden} className={ZWEITKNOPF}>
                <RefreshCw aria-hidden="true" className="h-4 w-4" />
                Neu laden
            </button>
        </div>
    )
}
