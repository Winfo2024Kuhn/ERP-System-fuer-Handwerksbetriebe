import { useState } from 'react'
import { CheckCircle2, XCircle } from 'lucide-react'
import { Drawer, DrawerContent, DrawerDescription, DrawerFooter, DrawerHeader, DrawerTitle } from '../../components/ui/drawer'
import { useToast } from '../../components/ui/toast'
import { artSatz, istAufteilbar, type Scan, type ScanArt } from './scan'
import { ApiFehler } from '../../lib/apiAnfrage'
import { markiereGesehen, speichereAenderung } from './scanApi'
import { ServerScanBild } from './ScanBild'

interface Props {
    scan: Scan
    arten: ScanArt[]
    onGesehen: (id: number) => void
    onAngenommen: (scan: Scan) => void
    /** Weggewischt, ohne zu entscheiden: Die rote Karte bleibt in der Liste. */
    onSpaeter: (id: number) => void
    /** Der Server kennt einen neueren Stand: Scan neu holen. */
    onVeraltet: (id: number) => void
}

const ZWEITKNOPF = 'min-h-12 w-full rounded-xl border border-slate-300 bg-white px-4 py-3 text-base font-semibold text-slate-900 active:bg-slate-100 disabled:opacity-60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500'

/** Sagt sofort, warum ein Scan nicht angenommen wurde, und bietet den Ausweg bei falscher Erkennung. */
export function NichtErlaubtDialog({ scan, arten, onGesehen, onAngenommen, onSpaeter, onVeraltet }: Props) {
    const toast = useToast()
    // Was gerade abgelehnt wurde, ist kein Ausweg, auch wenn der Server es als erlaubt nennt.
    const auswege = arten.filter(art => art.typ !== scan.art)
    const jetztErlaubt = scan.nachtraeglichErlaubt ? scan.art : null
    const [laeuft, setLaeuft] = useState(false)
    const [waehlt, setWaehlt] = useState(false)

    const fuehreAus = async (arbeit: () => Promise<void>) => {
        setLaeuft(true)
        try {
            await arbeit()
        } catch (fehler) {
            toast.error(fehler instanceof ApiFehler ? fehler.message : 'Das hat nicht geklappt. Bitte versuch es noch einmal.')
            if (fehler instanceof ApiFehler && [404, 409].includes(fehler.status)) onVeraltet(scan.id)
            setLaeuft(false)
        }
    }
    const verstanden = () => fuehreAus(async () => {
        await markiereGesehen(scan.id)
        onGesehen(scan.id)
    })
    const nimmAn = (art: string) => fuehreAus(async () => {
        onAngenommen(await speichereAenderung(scan.id, {
            art, lieferantId: null, aufteilung: istAufteilbar(art) ? scan.aufteilung : 'VOLLSTAENDIG', version: scan.version,
        }))
        toast.success('Scan gespeichert.')
    })

    return (
        <Drawer open onOpenChange={offen => { if (!offen) onSpaeter(scan.id) }}>
            <DrawerContent>
                <div className="overflow-y-auto">
                    <DrawerHeader>
                        <DrawerTitle className="flex items-center gap-2">
                            {jetztErlaubt
                                ? <CheckCircle2 aria-hidden="true" className="h-5 w-5 shrink-0 text-emerald-600" />
                                : <XCircle aria-hidden="true" className="h-5 w-5 shrink-0 text-red-600" />}
                            {jetztErlaubt ? 'Jetzt erlaubt' : 'Nicht angenommen'}
                        </DrawerTitle>
                    </DrawerHeader>
                    <div className="flex items-start gap-4 px-5">
                        <ServerScanBild id={scan.id} hatVorschau={scan.hatVorschau} className="h-24 w-[4.5rem]" />
                        <DrawerDescription className="text-base text-slate-700">
                            {scan.meldung ?? 'Dieses Dokument darfst du nicht scannen. Wende dich an deinen Administrator.'}
                        </DrawerDescription>
                    </div>
                    <DrawerFooter className="pt-5">
                        <button
                            type="button"
                            onClick={() => void (jetztErlaubt ? nimmAn(jetztErlaubt) : verstanden())}
                            disabled={laeuft}
                            className="min-h-12 w-full rounded-xl bg-rose-600 px-4 py-3 text-base font-semibold text-white active:bg-rose-700 disabled:opacity-60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2"
                        >
                            {jetztErlaubt ? 'Jetzt annehmen' : 'Verstanden'}
                        </button>
                        {jetztErlaubt && (
                            <button type="button" onClick={() => void verstanden()} disabled={laeuft} className={ZWEITKNOPF}>
                                Nicht annehmen
                            </button>
                        )}
                        {auswege.length === 1 && (
                            <button type="button" onClick={() => void nimmAn(auswege[0].typ)} disabled={laeuft} className={ZWEITKNOPF}>
                                Falsch erkannt? {artSatz(auswege[0])}
                            </button>
                        )}
                        {auswege.length > 1 && (
                            <button type="button" onClick={() => setWaehlt(w => !w)} aria-expanded={waehlt} disabled={laeuft} className={ZWEITKNOPF}>
                                Falsch erkannt? Art auswählen
                            </button>
                        )}
                        {waehlt && auswege.map(art => (
                            <button key={art.typ} type="button" onClick={() => void nimmAn(art.typ)} disabled={laeuft} className={`${ZWEITKNOPF} text-left font-medium`}>
                                {artSatz(art)}
                            </button>
                        ))}
                    </DrawerFooter>
                </div>
            </DrawerContent>
        </Drawer>
    )
}
