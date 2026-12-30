import { useSyncExternalStore } from 'react'
import { useNavigate } from 'react-router-dom'
import { CloudOff, ScanLine, XCircle } from 'lucide-react'
import { KachelKnopf, KachelRahmen, KachelZeile } from '../dashboard/StartKachel'
import { artenKurz } from './scan'
import { abonniereLokaleScans, lokaleScans } from './scanWarteschlange'
import { oeffneScanKamera, oeffneScanListe } from './scanWege'
import { useScanRechte } from './useScanRechte'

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
    const liste = () => oeffneScanListe(navigate)

    return (
        <KachelRahmen>
            {darf && <KachelKnopf icon={ScanLine} titel="Dokumente scannen" text={artenKurz(rechte.arten)} onClick={() => oeffneScanKamera(navigate)} />}
            {abgelehnt > 0 && <KachelZeile icon={XCircle} ton="rot" onClick={liste} text={scansText(abgelehnt, 'nicht angenommen', 'nicht angenommen')} />}
            {fehler > 0 && <KachelZeile icon={XCircle} ton="rot" onClick={liste} text={scansText(fehler, 'konnte nicht hochgeladen werden', 'konnten nicht hochgeladen werden')} />}
            {wartet > 0 && <KachelZeile icon={CloudOff} ton="ruhig" onClick={liste} text={scansText(wartet, 'wartet auf Netz', 'warten auf Netz')} />}
        </KachelRahmen>
    )
}
