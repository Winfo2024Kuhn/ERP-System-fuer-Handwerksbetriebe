import { Compass, Download, EllipsisVertical, Globe, QrCode, Share, Smartphone, SquarePlus, ToggleRight } from 'lucide-react'
import type { AnleitungsGeraet } from './geraet'
import type { Schritt } from './SchrittListe'

/** Menüpunkte im Wortlaut der Apple- und Google-Hilfe (Stand 12/2026). */
export const ABLEGEN_SCHRITTE: Record<AnleitungsGeraet, Schritt[]> = {
    iphone: [
        { titel: 'Diese Seite in Safari öffnen', symbol: Compass },
        {
            titel: '„Teilen“ antippen',
            text: 'Das Quadrat mit dem Pfeil nach oben. Siehst du es nicht, tippe zuerst auf das Seitenmenü in der Adressleiste oder auf „…“ und wähle dort „Teilen“.',
            symbol: Share,
        },
        {
            titel: '„Zu Home-Bildschirm hinzufügen“ antippen',
            text: 'Dafür nach unten scrollen. Auf manchen iPhones heißt es „Zum Home-Bildschirm“. Fehlt der Eintrag, tippe ganz unten auf „Aktionen bearbeiten“.',
            symbol: SquarePlus,
        },
        {
            titel: '„Hinzufügen“ antippen',
            text: '„Als Web-App öffnen“ dabei eingeschaltet lassen.',
            symbol: ToggleRight,
        },
        {
            titel: '„Handwerkerprogramm“ vom Home-Bildschirm öffnen',
            text: 'Bist du dort nicht angemeldet, scanne deinen QR-Code.',
            symbol: QrCode,
        },
    ],
    android: [
        { titel: 'Diese Seite in Chrome öffnen', symbol: Globe },
        { titel: 'Oben rechts die drei Punkte antippen', symbol: EllipsisVertical },
        {
            titel: '„Installieren und Verknüpfung erstellen“ antippen, dann „Installieren“',
            text: 'In manchen Versionen heißt es „App installieren“ oder „Zum Startbildschirm hinzufügen“.',
            symbol: Download,
        },
        {
            titel: '„Handwerkerprogramm“ vom Startbildschirm öffnen',
            text: 'Bist du dort nicht angemeldet, scanne deinen QR-Code.',
            symbol: Smartphone,
        },
    ],
}
