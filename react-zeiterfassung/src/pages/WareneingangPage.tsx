import { PackageCheck, ScanLine } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { ListenKopf } from '../components/ListenKopf'
import { HAUPTKNOPF } from '../components/ui/knoepfe'
import { oeffneScanKamera } from '../features/dokumente-scannen/scanWege'
import { LieferungsListe } from '../features/wareneingang/LieferungsListe'
import { ladeStand } from '../features/wareneingang/wareneingangApi'
import { WartendeFotos } from '../features/wareneingang/WartendeFotos'
import { useGemerkterStand } from '../hooks/useGemerkterStand'
import { zurueck } from '../lib/zurueck'

/** „Ware angekommen“: Lieferschein scannen oder, wenn er per E-Mail kam, die Lieferung auswählen. */
export default function WareneingangPage() {
    const navigate = useNavigate()
    const { stand } = useGemerkterStand('wareneingang_stand', ladeStand)
    const grund = stand && !stand.erweitert ? 'Die Wareneingangskontrolle ist ausgeschaltet.'
        : stand && !stand.darfKontrollieren ? 'Du darfst keine Lieferscheine scannen. Wende dich an deinen Administrator.' : null

    return (
        <div className="flex h-full flex-col bg-slate-50">
            <ListenKopf icon={PackageCheck} titel="Ware angekommen" untertitel="Lieferung prüfen und annehmen" onZurueck={() => zurueck(navigate, '/')} />
            <main className="min-h-0 flex-1 space-y-6 overflow-y-auto overflow-x-hidden p-4">
                <WartendeFotos />
                {grund ? <p className="rounded-xl border border-slate-200 bg-white p-4 text-slate-700">{grund}</p> : (
                    <>
                        <button type="button" onClick={() => oeffneScanKamera(navigate, { art: 'LIEFERSCHEIN' })} className={HAUPTKNOPF}>
                            <ScanLine aria-hidden="true" className="h-6 w-6" />
                            Lieferschein scannen
                        </button>
                        <LieferungsListe />
                    </>
                )}
            </main>
        </div>
    )
}
