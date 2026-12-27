import { useState, useEffect } from 'react'
import { Wifi, WifiOff, RefreshCw, AlertCircle } from 'lucide-react'
import { cn } from '../lib/utils'

interface NetworkStatusBadgeProps {
    syncStatus?: 'syncing' | 'done' | 'error'
    onSync?: () => void
}

const ZUSTAENDE = {
    offline: { text: 'Offline', Icon: WifiOff, farbe: 'bg-red-100 text-red-700' },
    abgleich: { text: 'Abgleich…', Icon: RefreshCw, farbe: 'bg-amber-100 text-amber-700' },
    fehler: { text: 'Sync-Fehler', Icon: AlertCircle, farbe: 'bg-red-100 text-red-700 group-hover:bg-red-200' },
    online: { text: 'Online', Icon: Wifi, farbe: 'bg-green-100 text-green-700 group-hover:bg-green-200' },
}

// 44 px hohe Tippfläche um die schmalere Pille.
const FLAECHE = 'flex min-h-11 shrink-0 items-center'

/** In jedem Zustand gleich breit (Platz für „Sync-Fehler“), damit beim Wechsel daneben nichts verrutscht. */
function Pille({ art }: { art: keyof typeof ZUSTAENDE }) {
    const { text, Icon, farbe } = ZUSTAENDE[art]
    return (
        <span className={cn('flex min-w-34 items-center justify-center gap-2 whitespace-nowrap rounded-full px-3 py-1.5 text-sm font-medium transition-colors', farbe)}>
            <Icon aria-hidden="true" className={cn('h-4 w-4', art === 'abgleich' && 'motion-safe:animate-spin')} />
            <span>{text}</span>
        </span>
    )
}

export default function NetworkStatusBadge({ syncStatus, onSync }: NetworkStatusBadgeProps) {
    const [isOnline, setIsOnline] = useState(navigator.onLine)

    useEffect(() => {
        const handleOnline = () => setIsOnline(true)
        const handleOffline = () => setIsOnline(false)

        window.addEventListener('online', handleOnline)
        window.addEventListener('offline', handleOffline)

        return () => {
            window.removeEventListener('online', handleOnline)
            window.removeEventListener('offline', handleOffline)
        }
    }, [])

    // Offline und laufender Abgleich sind reine Anzeige, sonst startet ein Tipp den Abgleich.
    if (!isOnline) return <div className={FLAECHE}><Pille art="offline" /></div>
    if (syncStatus === 'syncing') return <div className={FLAECHE}><Pille art="abgleich" /></div>
    return (
        <button type="button" onClick={onSync} className={cn(FLAECHE, 'group')}>
            <Pille art={syncStatus === 'error' ? 'fehler' : 'online'} />
        </button>
    )
}
