import { leseFehlermeldung } from './apiFehler'

const KEIN_NETZ = 'Keine Verbindung. Bitte versuch es noch einmal, sobald du Netz hast.'

/** Fehler mit fertigem Satz für den Nutzer. `status` 0 = keine Verbindung. */
export class ApiFehler extends Error {
    readonly status: number
    /** Grund vom Server für das Programm, z. B. `NEU_GELESEN`. */
    readonly code?: string
    constructor(message: string, status: number, code?: string) {
        super(message)
        this.name = 'ApiFehler'
        this.status = status
        this.code = code
    }
}

/** Satz für den Nutzer: der vom Server oder, bei einem unerwarteten Fehler, der Ersatz. */
export const fehlerSatz = (fehler: unknown, ersatz: string): string => fehler instanceof ApiFehler ? fehler.message : ersatz

async function leseCode(res: Response): Promise<string | undefined> {
    const daten = await res.json().catch(() => null) as { code?: unknown } | null
    return typeof daten?.code === 'string' ? daten.code : undefined
}

/** Fragt den Server. `ersatz` steht da, wenn dessen Antwort keinen lesbaren Satz enthält. */
export async function anfrage(adresse: string, ersatz: string, init?: RequestInit): Promise<Response> {
    let res: Response
    try {
        res = await fetch(adresse, init)
    } catch {
        throw new ApiFehler(KEIN_NETZ, 0)
    }
    if (!res.ok) {
        const code = await leseCode(res.clone())
        throw new ApiFehler(await leseFehlermeldung(res, ersatz), res.status, code)
    }
    return res
}

/** Im Gäste-WLAN antwortet oft eine Anmeldeseite mit 200. Das ist keine Antwort vom Programm. */
export async function alsJson<T>(res: Response, passt: (daten: T) => boolean): Promise<T> {
    const daten = await res.json().catch(() => null) as T | null
    if (daten === null || !passt(daten)) throw new ApiFehler(KEIN_NETZ, 0)
    return daten
}

/** Bricht nach `ms` ab. Eine hängende Verbindung zählt dann als „kein Netz“. */
export async function mitZeitlimit<T>(ms: number, senden: (signal: AbortSignal) => Promise<T>): Promise<T> {
    const abbruch = new AbortController()
    const zeitlimit = setTimeout(() => abbruch.abort(), ms)
    try {
        return await senden(abbruch.signal)
    } finally {
        clearTimeout(zeitlimit)
    }
}

/** So lange darf ein einzelner Upload dauern, bevor er als „kein Netz“ gilt und später neu startet. */
const UPLOAD_ZEITLIMIT_MS = 120_000

/** Schickt eine Datei samt Angaben. */
export async function ladeDateiHoch<T>(adresse: string, ersatz: string, formular: FormData, passt: (daten: T) => boolean): Promise<T> {
    try {
        return await mitZeitlimit(UPLOAD_ZEITLIMIT_MS, async signal =>
            alsJson(await anfrage(adresse, ersatz, { method: 'POST', body: formular, signal }), passt))
    } catch (fehler) {
        // Das Gateway weist zu große Dateien ohne lesbaren Text ab.
        if (fehler instanceof ApiFehler && fehler.status === 413) throw new ApiFehler('Die Datei ist zu groß. Erlaubt sind 25 MB.', 413)
        throw fehler
    }
}
