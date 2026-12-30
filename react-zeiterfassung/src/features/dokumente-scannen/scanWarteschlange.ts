import { ApiFehler } from '../../lib/apiAnfrage'
import { istVoruebergehenderFehler } from '../../services/buchungsWarteschlange'
import { aufnahmeZeit, neueKennung } from '../../services/dateiSpeicher'
import { eigeneMitarbeiterId } from '../../services/meinCache'
import { uploadSchlange } from '../../services/uploadSchlange'
import type { Scan } from './scan'
import { ladeHoch, type ScanVorgabe } from './scanApi'
import { kleinesBild } from './kleinesBild'
import { aktualisiereScan, leseDatei, leseScans, loescheScan, speichereScan, type GespeicherterScan } from './scanSpeicher'

/** Scans: erst auf dem Handy sichern, dann über die gemeinsame Warteschlange hochladen. */

/** Ein Scan auf dem Handy, wie ihn die Liste zeigt. */
export interface LokalerScan extends ScanVorgabe {
    id: string
    dateiname: string
    status: 'wartet' | 'fehler'
    fehler?: string
    /** Der letzte Versuch kam nicht durch: Die Karte sagt „sobald du Netz hast“. */
    ohneNetz: boolean
    vorschau: Blob | null
}

/** Der Scan ist nicht gesichert. Der Aufrufer muss Foto oder Datei behalten und die Meldung zeigen. */
export class ScanNichtGespeichert extends Error {
    constructor(message: string) {
        super(message)
        this.name = 'ScanNichtGespeichert'
    }
}

/** Grenze des Servers (`BelegUpload`) und des Handy-Zugangs von außen. */
const MAX_BYTES = 25 * 1024 * 1024

const empfaenger = new Set<(scan: Scan) => void>()

const schlange = uploadSchlange<GespeicherterScan, LokalerScan, Scan>({
    name: 'Scan',
    speicher: { lese: leseScans, leseDatei, aktualisiere: aktualisiereScan, loesche: loescheScan },
    hochladen: ladeHoch,
    alsAnzeige({ id, dateiname, status, fehler, art, lieferantId, lieferantName, vorschau }, stoerung, alt) {
        return {
            id, dateiname, status, fehler, art, lieferantId, lieferantName,
            ohneNetz: stoerung && status === 'wartet',
            vorschau: alt?.vorschau ?? (vorschau ? new Blob([vorschau], { type: 'image/jpeg' }) : null),
        }
    },
    beiErfolg: (_, scan) => empfaenger.forEach(empfange => empfange(scan)),
    texte: {
        dateiFehlt: 'Das Foto ist auf dem Handy nicht mehr da. Bitte scanne es neu.',
        serverfehler: 'Der Server konnte den Scan nicht speichern. Bitte versuch es später erneut.',
    },
})

export const lokaleScans = schlange.stand
export const abonniereLokaleScans = schlange.abonniere
export const uebertrageScans = schlange.uebertrage
export const starteScanUebertragung = schlange.starte
export const beendeScanUebertragung = schlange.beende
export const erneutVersuchen = schlange.erneutVersuchen
export const loescheLokalenScan = schlange.loesche

/** Meldet jeden Scan, den der Server angenommen hat. */
export function beiHochgeladen(empfange: (scan: Scan) => void): () => void {
    empfaenger.add(empfange)
    return () => { empfaenger.delete(empfange) }
}

/** Sichert einen Scan auf dem Handy und stößt das Hochladen an. Wirft {@link ScanNichtGespeichert}. */
export async function legeScanAb(datei: File, vorschau: Blob | null, vorgabe: ScanVorgabe): Promise<void> {
    const mitarbeiterId = eigeneMitarbeiterId()
    if (mitarbeiterId === null) throw new ScanNichtGespeichert('Du bist nicht angemeldet. Scanne bitte zuerst deinen QR-Code.')
    if (datei.size > MAX_BYTES) throw new ScanNichtGespeichert(`„${datei.name}“ ist zu groß. Erlaubt sind 25 MB.`)
    const klein = await kleinesBild(vorschau)
    const { art, lieferantId, lieferantName } = vorgabe
    try {
        await speichereScan({
            id: neueKennung(),
            mitarbeiterId, erstelltAm: aufnahmeZeit(), dateiname: datei.name, typ: datei.type || 'application/pdf',
            art, lieferantId, lieferantName, status: 'wartet', versuche: 0,
            vorschau: klein ? await klein.arrayBuffer() : undefined,
        }, await datei.arrayBuffer())
    } catch (fehler) {
        console.error('[Scan] Sichern auf dem Handy fehlgeschlagen:', fehler instanceof Error ? fehler.name : 'unbekannt')
        await direktHochladen(datei, vorgabe, mitarbeiterId)
        return
    }
    await schlange.zeigeStand()
    void schlange.uebertrage()
}

/** Kein Platz auf dem Handy: Der Scan muss sofort zum Server, solange das Foto noch im Scanner liegt. */
async function direktHochladen(datei: File, vorgabe: ScanVorgabe, mitarbeiterId: number) {
    try {
        const scan = await ladeHoch(datei, vorgabe)
        if (eigeneMitarbeiterId() === mitarbeiterId) empfaenger.forEach(empfange => empfange(scan))
    } catch (fehler) {
        if (fehler instanceof ApiFehler && fehler.status !== 0 && !istVoruebergehenderFehler(fehler.status)) {
            throw new ScanNichtGespeichert(fehler.message)
        }
        throw new ScanNichtGespeichert('Der Speicher auf deinem Handy ist voll, und Hochladen ging gerade auch nicht. Mach Speicher frei oder such dir Netz und versuch es noch einmal.')
    }
}
