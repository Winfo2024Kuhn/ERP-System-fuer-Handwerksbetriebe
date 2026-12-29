import { useSyncExternalStore } from 'react'
import { useNavigate } from 'react-router-dom'
import { ChevronRight, CloudOff, ScanLine, XCircle, type LucideIcon } from 'lucide-react'
import { artenKurz } from './scan'
import { abonniereLokaleScans, lokaleScans } from './scanWarteschlange'
import { oeffneScanKamera, oeffneScanListe } from './scanWege'
import { useScanRechte } from './useScanRechte'

const TON = {
    rot: 'border-red-200 bg-red-50 text-red-800 active:bg-red-100',
    ruhig: 'border-slate-200 bg-slate-50 text-slate-700 active:bg-slate-100',
}
const scansText = (anzahl: number, einer: string, mehrere: string) => anzahl === 1 ? `1 Scan ${einer}` : `${anzahl} Scans ${mehrere}`

/**
 * Kachel auf der Startseite, öffnet gleich die Kamera. Nur da, wenn der Nutzer etwas scannen darf
 * oder noch Scans auf dem Handy liegen, die sonst niemand bemerken würde.
 */
export function ScanKachel() {
    const navigate = useNavigate()
    const rechte = useScanRechte()
    const lokal = useSyncExternalStore(abonniereLokaleScans, lokaleScans)
    const fehler = lokal.filter(s => s.status === 'fehler').length
    const wartet = lokal.filter(s => s.status === 'wartet' && s.ohneNetz).length
    const darf = !!rechte?.darfScannen
    const abgelehnt = darf ? rechte.nichtAngenommen : 0
    if (!darf && fehler + wartet === 0) return null
    // Führt in die Liste statt in die Kamera: Hier will jemand nachsehen, nicht scannen.
    const zeile = (Symbol: LucideIcon, text: string, ton: keyof typeof TON) => (
        <button
            type="button"
            onClick={() => oeffneScanListe(navigate)}
            className={`flex min-h-12 w-full items-center gap-2 border-t px-4 text-left text-sm font-medium first:border-t-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500 ${TON[ton]}`}
        >
            <Symbol aria-hidden="true" className="h-4 w-4 shrink-0" />
            <span className="flex-1">{text}</span>
            <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0" />
        </button>
    )

    return (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white">
            {darf && <button
                type="button"
                onClick={() => oeffneScanKamera(navigate)}
                className="flex w-full items-center gap-4 p-4 text-left active:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
            >
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-rose-50">
                    <ScanLine aria-hidden="true" className="h-5 w-5 text-rose-600" />
                </span>
                <span className="min-w-0 flex-1">
                    <span className="block font-semibold text-slate-900">Dokumente scannen</span>
                    <span className="block text-sm text-slate-500">{artenKurz(rechte.arten)}</span>
                </span>
                <ChevronRight aria-hidden="true" className="h-5 w-5 shrink-0 text-slate-400" />
            </button>}
            {abgelehnt > 0 && zeile(XCircle, scansText(abgelehnt, 'nicht angenommen', 'nicht angenommen'), 'rot')}
            {fehler > 0 && zeile(XCircle, scansText(fehler, 'konnte nicht hochgeladen werden', 'konnten nicht hochgeladen werden'), 'rot')}
            {wartet > 0 && zeile(CloudOff, scansText(wartet, 'wartet auf Netz', 'warten auf Netz'), 'ruhig')}
        </div>
    )
}
