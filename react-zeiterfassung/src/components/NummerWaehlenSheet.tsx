import { Phone, Smartphone, X, type LucideIcon } from 'lucide-react'
import { Drawer, DrawerClose, DrawerContent, DrawerDescription, DrawerFooter, DrawerHeader, DrawerTitle } from './ui/drawer'

interface Props {
    offen: boolean
    onOffenChange: (offen: boolean) => void
    /** Nur anrufbare Nummern übergeben (`anrufbareNummer`), leere fallen weg. */
    festnetz?: string
    mobil?: string
}

/**
 * Bottom-Sheet „Nummer wählen“: Hat ein Lieferant, Kunde oder Projekt Festnetz
 * und Handy, tippt der Nutzer hier die gewünschte Nummer an. Jede Nummer ist ein
 * `tel:`-Link mit großer Tippfläche; danach schließt das Sheet.
 */
export function NummerWaehlenSheet({ offen, onOffenChange, festnetz, mobil }: Props) {
    const schliessen = () => onOffenChange(false)
    return (
        <Drawer open={offen} onOpenChange={onOffenChange}>
            <DrawerContent>
                <DrawerHeader className="flex-row items-center justify-between">
                    <DrawerTitle>Nummer wählen</DrawerTitle>
                    <DrawerDescription className="sr-only">Festnetz oder Handy anrufen</DrawerDescription>
                    <DrawerClose
                        aria-label="Schließen"
                        className="flex h-11 w-11 items-center justify-center rounded-full text-slate-500 transition-colors hover:bg-slate-100 active:bg-slate-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        <X aria-hidden="true" className="h-5 w-5" />
                    </DrawerClose>
                </DrawerHeader>
                <div className="space-y-3 px-5">
                    {festnetz && <NummerLink nummer={festnetz} art="Festnetz" icon={Phone} onGewaehlt={schliessen} />}
                    {mobil && <NummerLink nummer={mobil} art="Mobil" icon={Smartphone} onGewaehlt={schliessen} />}
                </div>
                <DrawerFooter className="pt-1">
                    <DrawerClose className="min-h-11 w-full rounded-xl py-3 font-medium text-slate-500 transition-colors hover:bg-slate-50 active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                        Abbrechen
                    </DrawerClose>
                </DrawerFooter>
            </DrawerContent>
        </Drawer>
    )
}

function NummerLink({ nummer, art, icon: Icon, onGewaehlt }: { nummer: string; art: string; icon: LucideIcon; onGewaehlt: () => void }) {
    return (
        <a
            href={`tel:${nummer}`}
            onClick={onGewaehlt}
            className="flex w-full items-center gap-4 rounded-xl border border-slate-200 bg-slate-50 p-4 transition-colors hover:bg-slate-100 active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
        >
            <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-rose-50">
                <Icon aria-hidden="true" className="h-6 w-6 text-rose-600" />
            </span>
            <span className="min-w-0 flex-1 text-left">
                <span className="block font-medium text-slate-900">{art}</span>
                <span className="block break-all text-slate-500">{nummer}</span>
            </span>
        </a>
    )
}
