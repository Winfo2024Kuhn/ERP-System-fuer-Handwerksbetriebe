import { useState } from 'react'
import { FileQuestion, Loader2, RefreshCw } from 'lucide-react'
import { ZWEITKNOPF } from '../../components/ui/knoepfe'
import { useToast } from '../../components/ui/toast'
import type { useKontrolle } from './useKontrolle'

/** Statt der Positionen: Die KI liest noch, oder auf dem Lieferschein war nichts zu lesen. */
export function NochKeinePositionen({ stand: { wirdGelesen, dauertLange, neuLaden } }: { stand: ReturnType<typeof useKontrolle> }) {
    const toast = useToast()
    const [laedt, setLaedt] = useState(false)
    const lade = async () => {
        setLaedt(true)
        const fehler = await neuLaden()
        setLaedt(false)
        if (fehler) toast.error(fehler)
    }
    const text = !wirdGelesen ? 'Trag selbst ein, was angekommen ist, oder geh ohne Kontrolle zurück. Die Lieferung bleibt dann in der Liste.'
        : dauertLange ? 'Das dauert länger als sonst. Lade später neu oder geh zurück, die Lieferung bleibt in der Liste.'
            : 'Sie erscheinen gleich von selbst.'
    const Symbol = wirdGelesen ? Loader2 : FileQuestion
    return (
        <div className="rounded-xl border border-slate-200 bg-white p-5 text-center">
            <Symbol aria-hidden="true" className={`mx-auto mb-3 h-10 w-10 text-slate-400 ${wirdGelesen && !dauertLange ? 'motion-safe:animate-spin' : ''}`} />
            <div role="status">
                <p className="font-semibold text-slate-900">{wirdGelesen ? 'Die Positionen werden noch gelesen.' : 'Auf dem Lieferschein waren keine Positionen zu lesen.'}</p>
                <p className="mt-1 text-sm text-slate-600">{text}</p>
            </div>
            <button type="button" onClick={() => void lade()} disabled={laedt} className={`${ZWEITKNOPF} mt-4`}>
                <RefreshCw aria-hidden="true" className={`h-4 w-4 ${laedt ? 'motion-safe:animate-spin' : ''}`} />
                Neu laden
            </button>
        </div>
    )
}
