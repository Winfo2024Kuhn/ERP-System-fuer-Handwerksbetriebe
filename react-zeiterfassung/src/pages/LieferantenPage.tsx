import { useNavigate, useSearchParams } from 'react-router-dom'
import { Truck } from 'lucide-react'
import { LadeKreis } from '../components/ListenKarte'
import { ListenKopf } from '../components/ListenKopf'
import { SuchFeld } from '../components/SuchFeld'
import { LieferantDetail } from '../features/lieferanten/LieferantDetail'
import { LieferantenListe } from '../features/lieferanten/LieferantenListe'
import { useLieferantenSuche } from '../features/lieferanten/useLieferantenSuche'

interface LieferantenPageProps {
    mitarbeiter: { id: number; name: string } | null
    syncStatus?: 'syncing' | 'done' | 'error'
    onSync?: () => void
}

/**
 * Lieferanten in der Handy-App: Liste mit Suche, ein Tipp öffnet die
 * Detailansicht (`?id=…` in der Adresse, Zurück führt zur Liste).
 */
export default function LieferantenPage({ syncStatus, onSync }: LieferantenPageProps) {
    const navigate = useNavigate()
    const [searchParams, setSearchParams] = useSearchParams()
    const { lieferanten, laedt, suche, setSuche } = useLieferantenSuche()

    const idParam = searchParams.get('id')
    const ausgewaehlt = idParam ? lieferanten.find(l => l.id === Number(idParam)) ?? null : null

    return (
        <div className="h-full flex flex-col bg-slate-50">
            <ListenKopf
                icon={Truck}
                titel={ausgewaehlt ? ausgewaehlt.lieferantenname : 'Lieferanten'}
                untertitel={ausgewaehlt?.eigeneKundennummer ? `Kd.-Nr. ${ausgewaehlt.eigeneKundennummer}` : null}
                onZurueck={() => ausgewaehlt ? setSearchParams({}) : navigate('/')}
                aktualisieren={ausgewaehlt ? undefined : {
                    label: 'Lieferanten aktualisieren',
                    onClick: () => onSync?.(),
                    dreht: laedt || syncStatus === 'syncing',
                }}
            />

            {!ausgewaehlt && (
                <SuchFeld wert={suche} onAendern={setSuche} platzhalter="Name oder zweiter Name..." label="Lieferant suchen" />
            )}

            {/* break-words: lange Wörter brechen um, statt seitlich überzustehen */}
            <div className="flex-1 overflow-y-auto overflow-x-hidden break-words">
                {laedt ? (
                    <LadeKreis label="Lieferanten werden geladen" />
                ) : ausgewaehlt ? (
                    <LieferantDetail lieferant={ausgewaehlt} />
                ) : (
                    <LieferantenListe lieferanten={lieferanten} onWaehle={id => setSearchParams({ id: String(id) })} />
                )}
            </div>
        </div>
    )
}
