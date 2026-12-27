import { useNavigate } from 'react-router-dom'
import { Settings } from 'lucide-react'
import NetworkStatusBadge from '../../components/NetworkStatusBadge'
import { NachrichtenGlocke } from '../nachrichten/NachrichtenGlocke'

interface DashboardKopfProps {
    name: string
    mitarbeiterId: number | null | undefined
    syncStatus?: 'syncing' | 'done' | 'error'
    abgleichNummer: number
    onSync?: () => void
}

const WOCHENTAGE = ['Sonntag', 'Montag', 'Dienstag', 'Mittwoch', 'Donnerstag', 'Freitag', 'Samstag']
const BEGRUESSUNGEN = ['Moin', 'Hey', 'Servus', 'Hallo', 'Hi', 'Grüß dich']

// Jeden Tag eine andere Begrüßung, über den Tag hinweg dieselbe.
const begruessung = (heute: Date) => {
    const jahresanfang = new Date(heute.getFullYear(), 0, 0)
    const tagImJahr = Math.floor((heute.getTime() - jahresanfang.getTime()) / (1000 * 60 * 60 * 24))
    return BEGRUESSUNGEN[tagImJahr % BEGRUESSUNGEN.length]
}

/**
 * Kopfzeile der Startseite. Glocke und Zahnrad hängen allein am rechten Rand, der
 * Verbindungsstand steht mit fester Breite in der Zeile darunter: Er wechselt von
 * selbst und darf dabei keinen Knopf unter dem Finger wegschieben.
 */
export function DashboardKopf({ name, mitarbeiterId, syncStatus, abgleichNummer, onSync }: DashboardKopfProps) {
    const navigate = useNavigate()
    const heute = new Date()

    return (
        <header className="bg-white border-b border-slate-200 px-4 pb-2 safe-area-top">
            {/* Fette Begrüßung zuerst, Datum darunter: iOS 26 legt unter der Statusleiste
                einen Weichzeichner über die obersten Zeilen – kleiner grauer Text wirkt dort
                unscharf, die fette Überschrift nicht. */}
            <div className="flex items-center justify-between gap-2">
                <h1 className="min-w-0 text-xl font-bold text-slate-900 [overflow-wrap:anywhere]">{begruessung(heute)}, {name}!</h1>
                <div className="flex shrink-0 items-center gap-1">
                    <NachrichtenGlocke mitarbeiterId={mitarbeiterId} neuLadenAusloeser={abgleichNummer} />
                    <button
                        onClick={() => navigate('/einstellungen')}
                        aria-label="Einstellungen"
                        className="flex min-h-11 min-w-11 items-center justify-center rounded-lg transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        <Settings className="w-5 h-5 text-slate-600" />
                    </button>
                </div>
            </div>
            <div className="flex items-center justify-between gap-2">
                <p className="min-w-0 text-sm text-slate-500">{WOCHENTAGE[heute.getDay()]}, {heute.toLocaleDateString('de-DE')}</p>
                <NetworkStatusBadge syncStatus={syncStatus} onSync={onSync} />
            </div>
        </header>
    )
}
