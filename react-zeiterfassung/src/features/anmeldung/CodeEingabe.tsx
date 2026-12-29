import { useId } from 'react'
import { Eye, EyeOff } from 'lucide-react'
import { KNOPF_GEFUELLT } from './anmeldeKnopf'

interface Props {
    code: string
    onCodeChange: (code: string) => void
    sichtbar: boolean
    onSichtbarChange: (sichtbar: boolean) => void
    /** Restliche Wartezeit nach zu vielen Versuchen, 0 = frei. */
    wartezeit: number
    onAnmelden: () => void
}

/** Feld für den Anmelde-Code samt „Anmelden“, wenn das Scannen nicht klappt. */
export function CodeEingabe({ code, onCodeChange, sichtbar, onSichtbarChange, wartezeit, onAnmelden }: Props) {
    const feldId = useId()
    return (
        <div>
            <label htmlFor={feldId} className="mb-1 block text-sm font-medium text-slate-700">
                Persönlicher Anmelde-Code
            </label>
            {/* Der Code ist 36 Zeichen lang: Beim Abtippen muss man ihn sehen können, um Tippfehler zu finden. */}
            <div className="relative mb-3">
                <input
                    id={feldId}
                    type={sichtbar ? 'text' : 'password'}
                    autoComplete="off"
                    autoCapitalize="off"
                    autoCorrect="off"
                    spellCheck={false}
                    value={code}
                    onChange={(e) => onCodeChange(e.target.value)}
                    onKeyDown={(e) => e.key === 'Enter' && onAnmelden()}
                    placeholder="Code eingeben …"
                    className="w-full rounded-lg border border-slate-300 bg-white py-3 pl-4 pr-12 text-slate-900 placeholder-slate-500 focus:border-rose-500 focus:outline-none focus:ring-2 focus:ring-rose-500"
                />
                <button
                    type="button"
                    onClick={() => onSichtbarChange(!sichtbar)}
                    aria-label={sichtbar ? 'Code verbergen' : 'Code anzeigen'}
                    aria-pressed={sichtbar}
                    className="absolute inset-y-0 right-0 flex w-12 items-center justify-center rounded-r-lg text-slate-500 hover:text-rose-600 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
                >
                    {sichtbar ? <EyeOff className="h-5 w-5" /> : <Eye className="h-5 w-5" />}
                </button>
            </div>
            <button
                type="button"
                onClick={onAnmelden}
                disabled={!code.trim() || wartezeit > 0}
                title={wartezeit > 0 ? `Bitte noch ${wartezeit} Sekunden warten` : undefined}
                className={KNOPF_GEFUELLT}
            >
                Anmelden
            </button>
        </div>
    )
}
