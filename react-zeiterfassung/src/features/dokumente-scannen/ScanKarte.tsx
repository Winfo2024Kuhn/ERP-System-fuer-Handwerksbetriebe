import { AlertTriangle, Check, ChevronRight, Loader2, PackageCheck, XCircle } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { cn } from '../../lib/utils'
import { kontrollAdresse } from '../wareneingang/wareneingangWege'
import { kontrollierbareLieferung, lieferantText, scanTitel, standAnzeige, type Scan } from './scan'
import { datumText } from './anzeige'
import { ServerScanBild } from './ScanBild'

const RAND = {
    ruhig: 'border-slate-200 bg-white',
    gelb: 'border-amber-300 bg-amber-50',
    rot: 'border-red-300 bg-red-50',
}
const TEXT = { ruhig: 'text-slate-600', gelb: 'text-amber-900', rot: 'text-red-800' }

/** Ein Scan in der Liste. Farbig nur, wenn der Nutzer etwas tun kann. Antippen öffnet ihn. */
export function ScanKarte({ scan, onOeffnen }: { scan: Scan; onOeffnen: (scan: Scan) => void }) {
    const navigate = useNavigate()
    const { ton, text } = standAnzeige(scan)
    const lieferungId = kontrollierbareLieferung(scan)
    const Symbol = scan.stand === 'WIRD_GELESEN' ? Loader2 : ton === 'gelb' ? AlertTriangle : ton === 'rot' ? XCircle : Check
    const karte = (
        <button
            type="button"
            onClick={() => onOeffnen(scan)}
            className={cn(
                'flex min-h-20 w-full items-center gap-3 rounded-xl border p-3 text-left active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                RAND[ton],
                lieferungId !== null && 'rounded-b-none',
            )}
        >
            <ServerScanBild id={scan.id} hatVorschau={scan.hatVorschau} />
            <span className="min-w-0 flex-1">
                <span className="block break-words font-semibold text-slate-900">{scanTitel(scan)}</span>
                <span className="block break-words text-sm text-slate-600">
                    {[lieferantText(scan), datumText(scan.datum ?? scan.uploadDatum)].filter(Boolean).join(' · ')}
                </span>
                <span className={cn('mt-1 flex items-start gap-1.5 text-sm font-medium', TEXT[ton])}>
                    <Symbol aria-hidden="true" className={cn('mt-0.5 h-4 w-4 shrink-0', scan.stand === 'WIRD_GELESEN' && 'motion-safe:animate-spin')} />
                    <span>{text}</span>
                </span>
            </span>
            <ChevronRight aria-hidden="true" className="h-5 w-5 shrink-0 text-slate-400" />
        </button>
    )
    if (lieferungId === null) return karte
    // Eigener Knopf unter der Karte: Der Scan selbst bleibt mit einem Tipp erreichbar.
    return (
        <div>
            {karte}
            <button
                type="button"
                onClick={() => navigate(kontrollAdresse(lieferungId))}
                className="flex min-h-12 w-full items-center gap-2 rounded-b-xl border border-t-0 border-slate-200 bg-white px-4 text-left font-semibold text-rose-700 active:bg-rose-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
            >
                <PackageCheck aria-hidden="true" className="h-5 w-5 shrink-0" />
                <span className="flex-1">Ware kontrollieren</span>
                <ChevronRight aria-hidden="true" className="h-5 w-5 shrink-0" />
            </button>
        </div>
    )
}
