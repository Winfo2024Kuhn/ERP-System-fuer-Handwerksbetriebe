import { useSyncExternalStore } from 'react'
import { Info, Loader2, ScanLine } from 'lucide-react'
import { LadeFehler } from '../../components/LadeFehler'
import { useConfirm } from '../../components/ui/confirm-dialog'
import { ZWEITKNOPF } from '../../components/ui/knoepfe'
import { useToast } from '../../components/ui/toast'
import type { Scan } from './scan'
import { ApiFehler } from '../../lib/apiAnfrage'
import { LokaleKarte } from './LokaleKarte'
import { ScanKarte } from './ScanKarte'
import { abonniereLokaleScans, erneutVersuchen, lokaleScans, loescheLokalenScan, type LokalerScan } from './scanWarteschlange'
import type { useScanListe } from './useScanListe'

/** Oben, was noch auf dem Handy liegt, darunter die Scans vom Server, neueste zuerst. */
export function ScanListe({ liste, onOeffnen }: { liste: ReturnType<typeof useScanListe>; onOeffnen: (scan: Scan) => void }) {
    const toast = useToast()
    const confirm = useConfirm()
    const lokal = useSyncExternalStore(abonniereLokaleScans, lokaleScans)
    const laeuft = lokal.some(s => s.status === 'wartet' && !s.ohneNetz) || liste.scans.some(s => s.stand === 'WIRD_GELESEN')
    const leer = lokal.length === 0 && liste.scans.length === 0

    const loesche = async (scan: LokalerScan) => {
        const ok = await confirm({
            title: 'Scan löschen?',
            message: 'Das Foto liegt nur auf deinem Handy. Es ist danach weg.',
            confirmLabel: 'Löschen',
            variant: 'danger',
        })
        if (!ok) return
        await loescheLokalenScan(scan.id)
            .then(() => toast.success('Scan gelöscht.'))
            .catch(() => toast.error('Scan konnte nicht gelöscht werden.'))
    }
    const erneut = (scan: LokalerScan) => {
        erneutVersuchen(scan.id).catch(() => toast.error('Scan konnte nicht hochgeladen werden.'))
    }
    const mehr = () => {
        liste.mehrLaden().catch((f: unknown) => toast.error(f instanceof ApiFehler ? f.message : 'Weitere Scans konnten nicht geladen werden.'))
    }

    return (
        <div className="space-y-3">
            {laeuft && (
                <p className="flex items-start gap-2 px-1 text-sm text-slate-700">
                    <Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                    <span>Du kannst weiterarbeiten. Wir sagen dir Bescheid, wenn der Scan gelesen ist.</span>
                </p>
            )}
            {lokal.map(scan => <LokaleKarte key={scan.id} scan={scan} onErneut={erneut} onLoeschen={s => void loesche(s)} />)}

            {liste.fehler && <LadeFehler text={liste.fehler} onNeuLaden={() => void liste.neuLaden()} />}

            {!liste.geladen && (
                <div role="status" aria-label="Scans werden geladen" className="space-y-3">
                    {[0, 1, 2].map(i => <div key={i} className="h-[5.5rem] rounded-xl bg-slate-200 motion-safe:animate-pulse" />)}
                </div>
            )}

            {liste.geladen && !liste.fehler && leer && (
                <div className="px-4 py-14 text-center">
                    <ScanLine aria-hidden="true" className="mx-auto mb-3 h-10 w-10 text-slate-400" />
                    <p className="font-semibold text-slate-900">Du hast noch nichts gescannt</p>
                    <p className="mt-1 text-sm text-slate-600">Tippe unten auf „Scannen“ und halte das Handy über das Blatt.</p>
                </div>
            )}

            {liste.scans.map(scan => <ScanKarte key={scan.id} scan={scan} onOeffnen={onOeffnen} />)}

            {liste.hatMehr && (
                <button type="button" onClick={mehr} disabled={liste.laedtMehr} className={ZWEITKNOPF}>
                    {liste.laedtMehr && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />}
                    Mehr laden
                </button>
            )}
        </div>
    )
}
