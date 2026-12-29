import { useState } from 'react'
import { ChevronRight, Info, Smartphone, X } from 'lucide-react'
import { Drawer, DrawerClose, DrawerContent, DrawerDescription, DrawerHeader, DrawerTitle, DrawerTrigger } from '../../components/ui/drawer'
import { cn } from '../../lib/utils'
import { ABLEGEN_SCHRITTE } from './appAblegenSchritte'
import { anleitungFuerGeraet, istInstallierteApp, type AnleitungsGeraet } from './geraet'
import { SchrittListe } from './SchrittListe'

const GERAETE: { wert: AnleitungsGeraet; name: string }[] = [
    { wert: 'iphone', name: 'iPhone' },
    { wert: 'android', name: 'Android' },
]

/**
 * Zeile „Als App aufs Handy legen“ mit der Anleitung für iPhone und Android im
 * Bottom-Sheet. Läuft die Seite schon als App, gibt es nichts mehr abzulegen.
 */
export function AppAblegen() {
    const [geraet, setGeraet] = useState(() => anleitungFuerGeraet(window.navigator.userAgent))
    if (istInstallierteApp()) return null

    return (
        <Drawer>
            <DrawerTrigger className="flex w-full items-center gap-3 rounded-lg border border-slate-200 bg-white p-4 text-left shadow-sm transition-colors hover:bg-slate-50 active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                <span aria-hidden="true" className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-rose-50 text-rose-600">
                    <Smartphone className="h-5 w-5" />
                </span>
                <span className="min-w-0 flex-1">
                    <span className="block font-semibold text-slate-900">Als App aufs Handy legen</span>
                    <span className="block text-sm text-slate-600">Anleitung für iPhone und Android</span>
                </span>
                <ChevronRight aria-hidden="true" className="h-5 w-5 shrink-0 text-slate-400" />
            </DrawerTrigger>
            <DrawerContent className="mx-auto max-w-md">
                <DrawerHeader className="flex-row items-center justify-between">
                    <DrawerTitle>Als App aufs Handy legen</DrawerTitle>
                    <DrawerDescription className="sr-only">Schritt für Schritt für iPhone und Android</DrawerDescription>
                    <DrawerClose
                        aria-label="Schließen"
                        className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full text-slate-500 transition-colors hover:bg-slate-100 active:bg-slate-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        <X aria-hidden="true" className="h-5 w-5" />
                    </DrawerClose>
                </DrawerHeader>
                <div role="group" aria-label="Welches Handy hast du?" className="mx-5 mb-4 flex shrink-0 gap-1 rounded-lg bg-slate-100 p-1">
                    {GERAETE.map(({ wert, name }) => (
                        <button
                            key={wert}
                            type="button"
                            aria-pressed={geraet === wert}
                            onClick={() => setGeraet(wert)}
                            className={cn(
                                'min-h-11 flex-1 rounded-md text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                                geraet === wert ? 'bg-white text-rose-700 shadow-sm' : 'text-slate-600 hover:text-slate-900',
                            )}
                        >
                            {name}
                        </button>
                    ))}
                </div>
                <div className="min-h-0 overflow-y-auto overscroll-contain px-5 pb-6">
                    {geraet === 'iphone' && (
                        <p className="mb-5 flex items-start gap-3 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
                            <Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                            <span>
                                <strong className="font-semibold text-slate-900">Erst ablegen, dann anmelden.</strong>{' '}
                                Auf dem iPhone merkt sich die App die Anmeldung getrennt von Safari.
                            </span>
                        </p>
                    )}
                    <SchrittListe schritte={ABLEGEN_SCHRITTE[geraet]} />
                </div>
            </DrawerContent>
        </Drawer>
    )
}
