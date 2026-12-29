import { DAUERHAFT_HAENGEND_MS, DAUERHAFT_HAENGEND_VERSUCHE, istVoruebergehenderFehler } from '../../services/buchungsWarteschlange'
import { eigeneMitarbeiterId } from '../../services/meinCache'
import type { Scan } from './scan'
import { ladeHoch, ScanFehler, type ScanVorgabe } from './scanApi'
import { kleinesBild } from './kleinesBild'
import {
    aktualisiereScan, leseDatei, leseScans, loescheScan, speichereScan, type GespeicherterScan,
} from './scanSpeicher'

/**
 * Warteschlange für Scans: erst auf dem Handy sichern, dann nacheinander hochladen, erst nach der
 * Bestätigung vom Server löschen. Läuft unabhängig von der gerade offenen Seite.
 */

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
/** Abstände, in denen ein Scan ohne Netz von selbst neu versucht wird. */
const ABSTAENDE_MS = [5_000, 15_000, 30_000, 60_000]

let scans: LokalerScan[] = []
let laufend: Promise<void> | null = null
let nochmal = false
let fehlschlaege = 0
let wiederholung: ReturnType<typeof setTimeout> | undefined
/** Der letzte Versuch scheiterte am Netz oder an einer Störung. Das betrifft alle wartenden Scans. */
let stoerung = false
const beobachter = new Set<() => void>()
const empfaenger = new Set<(scan: Scan) => void>()

/** Für `useSyncExternalStore`: dieselbe Liste, solange sich nichts geändert hat. */
export const lokaleScans = (): LokalerScan[] => scans

export function abonniereLokaleScans(beiAenderung: () => void): () => void {
    beobachter.add(beiAenderung)
    return () => { beobachter.delete(beiAenderung) }
}

/** Meldet jeden Scan, den der Server angenommen hat. */
export function beiHochgeladen(empfange: (scan: Scan) => void): () => void {
    empfaenger.add(empfange)
    return () => { empfaenger.delete(empfange) }
}

function setze(neu: LokalerScan[]) {
    scans = neu
    beobachter.forEach(melde => melde())
}

function alsLokal(s: GespeicherterScan): LokalerScan {
    const { id, dateiname, status, fehler, art, lieferantId, lieferantName, vorschau } = s
    return {
        id, dateiname, status, fehler, art, lieferantId, lieferantName,
        ohneNetz: stoerung && status === 'wartet',
        vorschau: scans.find(alt => alt.id === id)?.vorschau ?? (vorschau ? new Blob([vorschau], { type: 'image/jpeg' }) : null),
    }
}

/** Anzeige mit dem Speicher abgleichen. In der Liste steht der neueste oben. */
async function zeigeStand() {
    const nutzer = eigeneMitarbeiterId()
    const gespeichert = nutzer === null ? [] : await leseScans(nutzer)
    // Während des Lesens kann sich jemand abgemeldet haben.
    if (eigeneMitarbeiterId() === nutzer) setze(gespeichert.map(alsLokal).reverse())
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
            id: crypto.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(36).slice(2)}`,
            mitarbeiterId, erstelltAm: Date.now(), dateiname: datei.name, typ: datei.type || 'application/pdf',
            art, lieferantId, lieferantName, status: 'wartet', versuche: 0,
            vorschau: klein ? await klein.arrayBuffer() : undefined,
        }, await datei.arrayBuffer())
    } catch (fehler) {
        console.error('[Scan] Sichern auf dem Handy fehlgeschlagen:', fehler instanceof Error ? fehler.name : 'unbekannt')
        await direktHochladen(datei, vorgabe, mitarbeiterId)
        return
    }
    await zeigeStand()
    void uebertrageScans()
}

/** Kein Platz auf dem Handy: Der Scan muss sofort zum Server, solange das Foto noch im Scanner liegt. */
async function direktHochladen(datei: File, vorgabe: ScanVorgabe, mitarbeiterId: number) {
    try {
        const scan = await ladeHoch(datei, vorgabe)
        if (eigeneMitarbeiterId() === mitarbeiterId) empfaenger.forEach(empfange => empfange(scan))
    } catch (fehler) {
        if (fehler instanceof ScanFehler && fehler.status !== 0 && !istVoruebergehenderFehler(fehler.status)) {
            throw new ScanNichtGespeichert(fehler.message)
        }
        throw new ScanNichtGespeichert('Der Speicher auf deinem Handy ist voll, und Hochladen ging gerade auch nicht. Mach Speicher frei oder such dir Netz und versuch es noch einmal.')
    }
}

/**
 * Lädt alle wartenden Scans nacheinander hoch. Läuft schon ein Durchgang, wird dessen Ende
 * abgewartet und danach noch einmal nachgesehen, damit kein neuer Scan liegen bleibt.
 */
export function uebertrageScans(): Promise<void> {
    if (laufend) {
        nochmal = true
        return laufend
    }
    clearTimeout(wiederholung)
    laufend = (async () => {
        do {
            nochmal = false
            await durchgang()
        } while (nochmal)
    })()
        .catch(fehler => console.error('[Scan] Hochladen unterbrochen:', fehler instanceof Error ? fehler.name : 'unbekannt'))
        .finally(() => {
            laufend = null
            planeWiederholung()
        })
    return laufend
}

async function durchgang() {
    const nutzer = eigeneMitarbeiterId()
    if (nutzer === null) return
    const schonVersucht = new Set<string>()
    for (;;) {
        const naechster = (await leseScans(nutzer)).find(s => s.status === 'wartet' && !schonVersucht.has(s.id))
        if (!naechster) return
        schonVersucht.add(naechster.id)
        const daten = await leseDatei(naechster.id)
        // Direkt vor dem Senden prüfen: Der Anmelde-Code gehört immer zum gerade Angemeldeten.
        if (eigeneMitarbeiterId() !== nutzer) return
        const weiter = await sende(naechster, daten)
        await zeigeStand()
        if (!weiter) return
    }
}

/** @returns false, wenn auch die übrigen Scans gerade nicht durchkommen */
async function sende(eintrag: GespeicherterScan, daten: ArrayBuffer | undefined): Promise<boolean> {
    if (!daten) {
        await aktualisiereScan({ ...eintrag, status: 'fehler', fehler: 'Das Foto ist auf dem Handy nicht mehr da. Bitte scanne es neu.' })
        return true
    }
    try {
        const scan = await ladeHoch(new File([daten], eintrag.dateiname, { type: eintrag.typ }), eintrag)
        await loescheScan(eintrag.id)
        // Das Hochladen dauert. Meldet sich dabei jemand anders an, geht ihn dieser Scan nichts an.
        if (eigeneMitarbeiterId() !== eintrag.mitarbeiterId) return false
        stoerung = false
        fehlschlaege = 0
        // Karte vom Handy raus und Karte vom Server rein im selben Zug, damit nichts flackert.
        setze(scans.filter(s => s.id !== eintrag.id))
        empfaenger.forEach(empfange => empfange(scan))
        return true
    } catch (fehler) {
        // Auch ein Fehler gehört dann niemandem mehr: Der Scan wartet, bis sein Besitzer wieder da ist.
        if (eigeneMitarbeiterId() !== eintrag.mitarbeiterId) return false
        const status = fehler instanceof ScanFehler ? fehler.status : 0
        // Nur ein 500 kann an diesem Scan liegen. Gateway-Fehler (502 bis 504) und „zu viele Anfragen“
        // treffen jeden und zählen wie kein Netz, z. B. während das Büro das Programm aktualisiert.
        if (status === 500) {
            stoerung = true
            await zaehleServerfehler(eintrag)
            return true
        }
        if (status === 0 || status === 401 || istVoruebergehenderFehler(status)) {
            stoerung = true
            return false
        }
        await aktualisiereScan({ ...eintrag, status: 'fehler', fehler: (fehler as ScanFehler).message })
        return true
    }
}

/** Dieselbe Grenze wie bei wartenden Buchungen: viele Versuche UND über einen Tag. */
async function zaehleServerfehler(eintrag: GespeicherterScan) {
    const versuche = eintrag.versuche + 1
    const ersterServerfehlerAm = eintrag.ersterServerfehlerAm ?? Date.now()
    const haengt = versuche >= DAUERHAFT_HAENGEND_VERSUCHE && Date.now() - ersterServerfehlerAm >= DAUERHAFT_HAENGEND_MS
    await aktualisiereScan({
        ...eintrag, versuche, ersterServerfehlerAm,
        ...(haengt && { status: 'fehler', fehler: 'Der Server konnte den Scan nicht speichern. Bitte versuch es später erneut.' }),
    })
}

function planeWiederholung() {
    clearTimeout(wiederholung)
    if (!scans.some(s => s.status === 'wartet')) return
    const abstand = ABSTAENDE_MS[Math.min(fehlschlaege, ABSTAENDE_MS.length - 1)]
    fehlschlaege++
    wiederholung = setTimeout(() => {
        // Im Hintergrund ruht der Versuch; beim Zurückkehren stößt die App ihn selbst an.
        if (document.visibilityState === 'visible') void uebertrageScans()
    }, abstand)
}

/** App geöffnet oder angemeldet: gespeicherte Scans zeigen und hochladen. */
export async function starteScanUebertragung(): Promise<void> {
    try {
        await zeigeStand()
    } catch (fehler) {
        console.error('[Scan] Gespeicherte Scans nicht lesbar:', fehler instanceof Error ? fehler.name : 'unbekannt')
        return
    }
    if (scans.length > 0) await uebertrageScans()
}

/** Abgemeldet: Anzeige leeren. Die Scans bleiben wie wartende Buchungen auf dem Handy liegen. */
export function beendeScanUebertragung(): void {
    clearTimeout(wiederholung)
    fehlschlaege = 0
    stoerung = false
    setze([])
}

export async function erneutVersuchen(id: string): Promise<void> {
    const nutzer = eigeneMitarbeiterId()
    const eintrag = nutzer === null ? undefined : (await leseScans(nutzer)).find(s => s.id === id)
    if (!eintrag) return
    await aktualisiereScan({ ...eintrag, status: 'wartet', fehler: undefined, versuche: 0, ersterServerfehlerAm: undefined })
    stoerung = false
    await zeigeStand()
    await uebertrageScans()
}

export async function loescheLokalenScan(id: string): Promise<void> {
    await loescheScan(id)
    await zeigeStand()
}
