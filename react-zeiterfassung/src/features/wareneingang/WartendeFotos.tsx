import { useSyncExternalStore } from 'react'
import { CloudOff, Loader2, RefreshCw, Trash2, XCircle } from 'lucide-react'
import { useConfirm } from '../../components/ui/confirm-dialog'
import { GEFAHRKNOPF, ZWEITKNOPF } from '../../components/ui/knoepfe'
import { useToast } from '../../components/ui/toast'
import { abonniereWartendeFotos, fotoErneutVersuchen, loescheFoto, wartendeFotos } from './fotoWarteschlange'

/** Fotos gespeicherter Kontrollen, die noch auf dem Handy liegen. Ohne solche Fotos ist nichts zu sehen. */
export function WartendeFotos() {
    const toast = useToast()
    const confirm = useConfirm()
    const fotos = useSyncExternalStore(abonniereWartendeFotos, wartendeFotos)
    if (fotos.length === 0) return null
    const wartend = fotos.filter(f => f.status === 'wartet')
    const ohneNetz = wartend.some(f => f.ohneNetz)
    const Symbol = ohneNetz ? CloudOff : Loader2
    const anzahl = wartend.length === 1 ? '1 Foto wird' : `${wartend.length} Fotos werden`

    const erneut = (id: string) => void fotoErneutVersuchen(id).catch(() => toast.error('Das Foto konnte nicht hochgeladen werden.'))
    const loesche = async (id: string) => {
        const ok = await confirm({ title: 'Foto löschen?', message: 'Das Foto liegt nur auf deinem Handy. Es ist danach weg.', confirmLabel: 'Löschen', variant: 'danger' })
        if (!ok) return
        await loescheFoto(id).then(() => toast.success('Foto gelöscht.'), () => toast.error('Das Foto konnte nicht gelöscht werden.'))
    }

    return (
        <section aria-label="Fotos auf dem Handy" className="space-y-3">
            {wartend.length > 0 && (
                <p className="flex items-start gap-2 rounded-xl border border-slate-200 bg-white p-4 text-sm font-medium text-slate-700">
                    <Symbol aria-hidden="true" className={`mt-0.5 h-4 w-4 shrink-0 text-slate-500 ${ohneNetz ? '' : 'motion-safe:animate-spin'}`} />
                    <span>{ohneNetz ? `${anzahl} hochgeladen, sobald du Netz hast.` : `${anzahl} hochgeladen …`}</span>
                </p>
            )}
            {fotos.filter(f => f.status === 'fehler').map(f => (
                <div key={f.id} className="space-y-3 rounded-xl border border-red-300 bg-red-50 p-4">
                    <p className="flex items-start gap-2 text-sm font-medium text-red-800">
                        <XCircle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                        <span><span className="block font-semibold">Ein Foto wurde nicht hochgeladen</span><span className="block">{f.fehler}</span></span>
                    </p>
                    <div className="flex gap-2">
                        <button type="button" onClick={() => erneut(f.id)} className={`${ZWEITKNOPF} text-sm`}><RefreshCw aria-hidden="true" className="h-4 w-4 shrink-0" />Erneut versuchen</button>
                        <button type="button" onClick={() => void loesche(f.id)} className={`${GEFAHRKNOPF} text-sm`}><Trash2 aria-hidden="true" className="h-4 w-4 shrink-0" />Löschen</button>
                    </div>
                </div>
            ))}
        </section>
    )
}
