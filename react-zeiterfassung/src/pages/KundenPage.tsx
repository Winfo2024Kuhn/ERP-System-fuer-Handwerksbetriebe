import { useNavigate, useSearchParams } from 'react-router-dom'
import { Users } from 'lucide-react'
import { LadeKreis } from '../components/ListenKarte'
import { ListenKopf } from '../components/ListenKopf'
import { SuchFeld } from '../components/SuchFeld'
import { KundeDetail } from '../features/kunden/KundeDetail'
import { KundenListe } from '../features/kunden/KundenListe'
import { ladeKunden } from '../features/kunden/kundenApi'
import { useSuchListe } from '../hooks/useSuchListe'

interface KundenPageProps {
    syncStatus?: 'syncing' | 'done' | 'error'
    onSync?: () => void
}

/**
 * Kunden in der Handy-App: Liste mit Suche, ein Tipp öffnet die Detailansicht
 * (`?id=…` in der Adresse, Zurück führt zur Liste).
 */
export default function KundenPage({ syncStatus, onSync }: KundenPageProps) {
    const navigate = useNavigate()
    const [searchParams, setSearchParams] = useSearchParams()
    const liste = useSuchListe(ladeKunden, 'Kunden konnten nicht geladen werden. Bitte Verbindung prüfen und erneut öffnen.')

    const idParam = searchParams.get('id')
    const kunde = idParam ? liste.eintraege.find(k => k.id === Number(idParam)) ?? null : null

    return (
        <div className="h-full flex flex-col bg-slate-50">
            <ListenKopf
                icon={Users}
                titel={kunde ? kunde.name : 'Kunden'}
                untertitel={kunde?.kundennummer ? `Nr. ${kunde.kundennummer}` : null}
                onZurueck={() => kunde ? setSearchParams({}) : navigate('/')}
                aktualisieren={kunde ? undefined : {
                    label: 'Kunden aktualisieren',
                    onClick: () => onSync?.(),
                    dreht: liste.laedt || syncStatus === 'syncing',
                }}
            />

            {!kunde && (
                <SuchFeld wert={liste.suche} onAendern={liste.setSuche} platzhalter="Kunde suchen..." label="Kunde suchen" />
            )}

            {/* break-words: lange Woerter brechen um, statt seitlich ueberzustehen */}
            <div className="flex-1 overflow-y-auto overflow-x-hidden break-words">
                {liste.laedt ? (
                    <LadeKreis label="Kunden werden geladen" />
                ) : kunde ? (
                    <KundeDetail kunde={kunde} />
                ) : (
                    <KundenListe kunden={liste.eintraege} onWaehle={id => setSearchParams({ id: String(id) })} />
                )}
            </div>
        </div>
    )
}
