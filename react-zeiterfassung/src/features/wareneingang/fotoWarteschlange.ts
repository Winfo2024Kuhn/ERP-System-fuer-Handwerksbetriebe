import { fotoVerkleinern } from '../../lib/fotoUpload'
import { aufnahmeZeit, dateiSpeicher, neueKennung, type WartendeDatei } from '../../services/dateiSpeicher'
import { eigeneMitarbeiterId } from '../../services/meinCache'
import { uploadSchlange } from '../../services/uploadSchlange'
import type { KontrolleErgebnis } from './wareneingang'
import { ladeFotoHoch } from './wareneingangApi'

/**
 * Fotos vom Wareneingang: sofort auf dem Handy gesichert, hochgeladen erst, wenn der Server die
 * Kontrolle gespeichert hat. Die `id` ist zugleich die `fotoId`, an der er Wiederholungen erkennt.
 */
interface GespeichertesFoto extends WartendeDatei {
    lieferungId: number
    /** Position auf dem Handy, `null` = Foto zur ganzen Lieferung. */
    position: string | null
    /** `null`, solange die Kontrolle nicht gespeichert ist. */
    kontrolleId: number | null
    positionId: number | null
}

/** Ein Foto, das zu einer noch offenen Kontrolle gehört. */
export interface EntwurfsFoto {
    id: string
    position: string | null
    bild: Blob
}

/** Ein Foto einer gespeicherten Kontrolle, das noch hochgeladen wird. */
export interface WartendesFoto {
    id: string
    lieferungId: number
    status: 'wartet' | 'fehler'
    fehler?: string
    ohneNetz: boolean
}

const speicher = dateiSpeicher<GespeichertesFoto>('wareneingang-fotos', 'fotos')

const schlange = uploadSchlange<GespeichertesFoto, WartendesFoto, { id: number }>({
    name: 'Wareneingang',
    speicher: { ...speicher, lese: async nutzer => (await speicher.lese(nutzer)).filter(f => f.kontrolleId !== null) },
    hochladen: ladeFotoHoch,
    alsAnzeige: ({ id, lieferungId, status, fehler }, stoerung) => ({ id, lieferungId, status, fehler, ohneNetz: stoerung && status === 'wartet' }),
    beiErfolg: () => undefined,
    texte: {
        dateiFehlt: 'Das Foto ist auf dem Handy nicht mehr da.',
        serverfehler: 'Der Server konnte das Foto nicht speichern. Bitte versuch es später erneut.',
    },
})

export const wartendeFotos = schlange.stand
export const abonniereWartendeFotos = schlange.abonniere
export const uebertrageFotos = schlange.uebertrage
export const starteFotoUebertragung = schlange.starte
export const beendeFotoUebertragung = schlange.beende
export const fotoErneutVersuchen = schlange.erneutVersuchen
export const loescheFoto = schlange.loesche

/** Verkleinert ein Foto wie bei den übrigen Foto-Uploads und sichert es auf dem Handy. */
export async function legeFotoAb(datei: File, lieferungId: number, position: string | null): Promise<EntwurfsFoto> {
    const mitarbeiterId = eigeneMitarbeiterId()
    if (mitarbeiterId === null) throw new Error('nicht angemeldet')
    const klein = await fotoVerkleinern(datei)
    const id = neueKennung()
    await speicher.speichere({
        id, mitarbeiterId, erstelltAm: aufnahmeZeit(), dateiname: klein.name, typ: klein.type || 'image/jpeg', status: 'wartet', versuche: 0,
        lieferungId, position, kontrolleId: null, positionId: null,
    }, await klein.arrayBuffer())
    return { id, position, bild: klein }
}

const gehoertDazu = (f: GespeichertesFoto, lieferungId: number) =>
    f.lieferungId === lieferungId && f.kontrolleId === null && f.mitarbeiterId === eigeneMitarbeiterId()

export async function entwurfsFotos(lieferungId: number): Promise<EntwurfsFoto[]> {
    const nutzer = eigeneMitarbeiterId()
    if (nutzer === null) return []
    const fotos = (await speicher.lese(nutzer)).filter(f => gehoertDazu(f, lieferungId))
    const mitDatei = await Promise.all(fotos.map(async f => ({ f, daten: await speicher.leseDatei(f.id) })))
    return mitDatei.flatMap(({ f, daten }) => daten ? [{ id: f.id, position: f.position, bild: new Blob([daten], { type: f.typ }) }] : [])
}

/** Wann die Fotos noch offener Kontrollen entstanden sind, ohne die Bilder zu laden. */
export async function entwurfsFotoZeiten(): Promise<{ lieferungId: number; erstelltAm: number }[]> {
    const nutzer = eigeneMitarbeiterId()
    return nutzer === null ? [] : (await speicher.lese(nutzer)).filter(f => f.kontrolleId === null)
}

/** Schlüssel haben sich geändert: Fotos ziehen mit. Ohne Ziel gehören sie zur ganzen Lieferung. */
export async function ordneFotosZu(lieferungId: number, neuePosition: (alt: string) => string | null): Promise<void> {
    await speicher.aendereAlle(f => f.position !== null && gehoertDazu(f, lieferungId) ? { ...f, position: neuePosition(f.position) } : null)
}

/** Die Kontrolle ist gespeichert: Ab jetzt dürfen ihre Fotos zum Server. */
export async function gebeFotosFrei(lieferungId: number, { kontrolle, positionen }: KontrolleErgebnis, ids: string[]): Promise<void> {
    const positionId = new Map(positionen.map(p => [ids[p.eingabeIndex], p.id]))
    await speicher.aendereAlle(f => gehoertDazu(f, lieferungId)
        ? { ...f, kontrolleId: kontrolle.id, positionId: f.position === null ? null : positionId.get(f.position) ?? null }
        : null)
    await schlange.zeigeStand()
    void schlange.uebertrage()
}
