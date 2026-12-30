import { useSyncExternalStore } from 'react'
import { useNavigate } from 'react-router-dom'
import { CloudOff, PackageCheck, XCircle } from 'lucide-react'
import { KachelKnopf, KachelRahmen, KachelZeile } from '../dashboard/StartKachel'
import { useGemerkterStand } from '../../hooks/useGemerkterStand'
import { abonniereWartendeFotos, wartendeFotos } from './fotoWarteschlange'
import { ladeStand } from './wareneingangApi'
import { WARENEINGANG_SEITE } from './wareneingangWege'

const offenText = (offen: number) => offen === 0 ? 'Lieferschein scannen und Ware prüfen' : offen === 1 ? '1 Lieferung offen' : `${offen} Lieferungen offen`

/**
 * Kachel „Ware angekommen“ auf der Startseite. Nur da, wenn der Betrieb die erweiterte Kontrolle
 * nutzt und der Nutzer Lieferscheine scannen darf, oder solange Fotos auf dem Handy liegen.
 */
export function WareneingangKachel() {
    const navigate = useNavigate()
    const { stand } = useGemerkterStand('wareneingang_stand', ladeStand)
    const fotos = useSyncExternalStore(abonniereWartendeFotos, wartendeFotos)
    const fehler = fotos.filter(f => f.status === 'fehler').length
    const wartet = fotos.filter(f => f.status === 'wartet' && f.ohneNetz).length
    const darf = !!stand?.erweitert && stand.darfKontrollieren
    if (!darf && fehler + wartet === 0) return null
    const oeffne = () => navigate(WARENEINGANG_SEITE)

    return (
        <KachelRahmen>
            {darf && <KachelKnopf icon={PackageCheck} titel="Ware angekommen" text={offenText(stand.offen)} onClick={oeffne} />}
            {fehler > 0 && <KachelZeile icon={XCircle} ton="rot" onClick={oeffne} text={fehler === 1 ? '1 Foto konnte nicht hochgeladen werden' : `${fehler} Fotos konnten nicht hochgeladen werden`} />}
            {wartet > 0 && <KachelZeile icon={CloudOff} ton="ruhig" onClick={oeffne} text={wartet === 1 ? '1 Foto wartet auf Netz' : `${wartet} Fotos warten auf Netz`} />}
        </KachelRahmen>
    )
}
