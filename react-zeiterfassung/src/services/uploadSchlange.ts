import { ApiFehler } from '../lib/apiAnfrage'
import { DAUERHAFT_HAENGEND_MS, DAUERHAFT_HAENGEND_VERSUCHE, istVoruebergehenderFehler } from './buchungsWarteschlange'
import type { WartendeDatei } from './dateiSpeicher'
import { eigeneMitarbeiterId } from './meinCache'

/** Abstände, in denen eine Datei ohne Netz von selbst neu versucht wird. */
const ABSTAENDE_MS = [5_000, 15_000, 30_000, 60_000]

interface Anzeige {
    id: string
    status: 'wartet' | 'fehler'
}

interface Optionen<E extends WartendeDatei, A extends Anzeige, Antwort> {
    /** Steht vor den Meldungen im Protokoll, z. B. „Scan“. */
    name: string
    speicher: {
        lese(mitarbeiterId: number): Promise<E[]>
        leseDatei(id: string): Promise<ArrayBuffer | undefined>
        aktualisiere(eintrag: E): Promise<void>
        loesche(id: string): Promise<void>
    }
    hochladen(datei: File, eintrag: E): Promise<Antwort>
    /** So zeigt die Oberfläche einen Eintrag. `alt` ist seine bisherige Anzeige. */
    alsAnzeige(eintrag: E, stoerung: boolean, alt: A | undefined): A
    beiErfolg(eintrag: E, antwort: Antwort): void
    texte: { dateiFehlt: string; serverfehler: string }
}

/**
 * Warteschlange für Dateien, die schon auf dem Handy gesichert sind: nacheinander hochladen und
 * erst nach der Bestätigung vom Server löschen. Läuft unabhängig von der gerade offenen Seite.
 */
export function uploadSchlange<E extends WartendeDatei, A extends Anzeige, Antwort>(o: Optionen<E, A, Antwort>) {
    let anzeige: A[] = []
    let laufend: Promise<void> | null = null
    let nochmal = false
    let fehlschlaege = 0
    let wiederholung: ReturnType<typeof setTimeout> | undefined
    /** Der letzte Versuch scheiterte am Netz oder an einer Störung. Das betrifft alle wartenden Dateien. */
    let stoerung = false
    const beobachter = new Set<() => void>()

    function setze(neu: A[]) {
        anzeige = neu
        beobachter.forEach(melde => melde())
    }

    /** Anzeige mit dem Speicher abgleichen. In der Liste steht das Neueste oben. */
    async function zeigeStand() {
        const nutzer = eigeneMitarbeiterId()
        const gespeichert = nutzer === null ? [] : await o.speicher.lese(nutzer)
        // Während des Lesens kann sich jemand abgemeldet haben.
        if (eigeneMitarbeiterId() !== nutzer) return
        setze(gespeichert.map(e => o.alsAnzeige(e, stoerung, anzeige.find(alt => alt.id === e.id))).reverse())
    }

    /**
     * Lädt alles Wartende nacheinander hoch. Läuft schon ein Durchgang, wird dessen Ende
     * abgewartet und danach noch einmal nachgesehen, damit nichts Neues liegen bleibt.
     */
    function uebertrage(): Promise<void> {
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
            .catch(fehler => console.error(`[${o.name}] Hochladen unterbrochen:`, fehler instanceof Error ? fehler.name : 'unbekannt'))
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
            const naechster = (await o.speicher.lese(nutzer)).find(e => e.status === 'wartet' && !schonVersucht.has(e.id))
            if (!naechster) return
            schonVersucht.add(naechster.id)
            const daten = await o.speicher.leseDatei(naechster.id)
            // Direkt vor dem Senden prüfen: Der Anmelde-Code gehört immer zum gerade Angemeldeten.
            if (eigeneMitarbeiterId() !== nutzer) return
            const weiter = await sende(naechster, daten)
            await zeigeStand()
            if (!weiter) return
        }
    }

    /** @returns false, wenn auch die übrigen Dateien gerade nicht durchkommen */
    async function sende(eintrag: E, daten: ArrayBuffer | undefined): Promise<boolean> {
        if (!daten) {
            await o.speicher.aktualisiere({ ...eintrag, status: 'fehler', fehler: o.texte.dateiFehlt })
            return true
        }
        try {
            const antwort = await o.hochladen(new File([daten], eintrag.dateiname, { type: eintrag.typ }), eintrag)
            await o.speicher.loesche(eintrag.id)
            // Das Hochladen dauert. Meldet sich dabei jemand anders an, geht ihn diese Datei nichts an.
            if (eigeneMitarbeiterId() !== eintrag.mitarbeiterId) return false
            stoerung = false
            fehlschlaege = 0
            // Karte vom Handy raus und Karte vom Server rein im selben Zug, damit nichts flackert.
            setze(anzeige.filter(a => a.id !== eintrag.id))
            o.beiErfolg(eintrag, antwort)
            return true
        } catch (fehler) {
            // Auch ein Fehler gehört dann niemandem mehr: Die Datei wartet, bis ihr Besitzer wieder da ist.
            if (eigeneMitarbeiterId() !== eintrag.mitarbeiterId) return false
            const status = fehler instanceof ApiFehler ? fehler.status : 0
            // Nur ein 500 kann an dieser Datei liegen. Gateway-Fehler (502 bis 504) und „zu viele Anfragen“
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
            await o.speicher.aktualisiere({ ...eintrag, status: 'fehler', fehler: (fehler as ApiFehler).message })
            return true
        }
    }

    /** Dieselbe Grenze wie bei wartenden Buchungen: viele Versuche UND über einen Tag. */
    async function zaehleServerfehler(eintrag: E) {
        const versuche = eintrag.versuche + 1
        const ersterServerfehlerAm = eintrag.ersterServerfehlerAm ?? Date.now()
        const haengt = versuche >= DAUERHAFT_HAENGEND_VERSUCHE && Date.now() - ersterServerfehlerAm >= DAUERHAFT_HAENGEND_MS
        await o.speicher.aktualisiere({
            ...eintrag, versuche, ersterServerfehlerAm,
            ...(haengt && { status: 'fehler', fehler: o.texte.serverfehler }),
        })
    }

    function planeWiederholung() {
        clearTimeout(wiederholung)
        if (!anzeige.some(a => a.status === 'wartet')) return
        const abstand = ABSTAENDE_MS[Math.min(fehlschlaege, ABSTAENDE_MS.length - 1)]
        fehlschlaege++
        wiederholung = setTimeout(() => {
            // Im Hintergrund ruht der Versuch; beim Zurückkehren stößt die App ihn selbst an.
            if (document.visibilityState === 'visible') void uebertrage()
        }, abstand)
    }

    return {
        /** Für `useSyncExternalStore`: dieselbe Liste, solange sich nichts geändert hat. */
        stand: (): A[] => anzeige,
        abonniere(beiAenderung: () => void): () => void {
            beobachter.add(beiAenderung)
            return () => { beobachter.delete(beiAenderung) }
        },
        zeigeStand,
        uebertrage,
        /** App geöffnet oder angemeldet: Gespeichertes zeigen und hochladen. */
        async starte(): Promise<void> {
            try {
                await zeigeStand()
            } catch (fehler) {
                console.error(`[${o.name}] Gespeichertes nicht lesbar:`, fehler instanceof Error ? fehler.name : 'unbekannt')
                return
            }
            if (anzeige.length > 0) await uebertrage()
        },
        /** Abgemeldet: Anzeige leeren. Die Dateien bleiben wie wartende Buchungen auf dem Handy liegen. */
        beende(): void {
            clearTimeout(wiederholung)
            fehlschlaege = 0
            stoerung = false
            setze([])
        },
        async erneutVersuchen(id: string): Promise<void> {
            const nutzer = eigeneMitarbeiterId()
            const eintrag = nutzer === null ? undefined : (await o.speicher.lese(nutzer)).find(e => e.id === id)
            if (!eintrag) return
            await o.speicher.aktualisiere({ ...eintrag, status: 'wartet', fehler: undefined, versuche: 0, ersterServerfehlerAm: undefined })
            stoerung = false
            await zeigeStand()
            await uebertrage()
        },
        async loesche(id: string): Promise<void> {
            await o.speicher.loesche(id)
            await zeigeStand()
        },
    }
}
