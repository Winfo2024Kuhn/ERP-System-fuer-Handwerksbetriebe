import { ApiFehler } from '../../lib/apiAnfrage'
import { neueKennung } from '../../services/dateiSpeicher'
import { eigeneEntwuerfe, loescheEntwurf, speichereEntwurf, type Entwurf, type Sendung } from './entwurfSpeicher'
import { beendeFotoUebertragung, entwurfsFotos, entwurfsFotoZeiten, gebeFotosFrei, loescheFoto, starteFotoUebertragung, uebertrageFotos } from './fotoWarteschlange'
import { alsKontrollPositionen } from './kontrolle'
import type { Kontrolle, KontrolleErgebnis, LieferungDetail } from './wareneingang'
import { ladeKontrolleZuVorgang, speichereKontrolle } from './wareneingangApi'

export interface GesendeteKontrolle {
    kontrolle: Kontrolle
    /** Schon ein früherer Versuch war angekommen. Was danach geändert wurde, ist nicht gespeichert. */
    aeltereFassung: boolean
}

/** Damit hat der Server die Kontrolle endgültig nicht angenommen. Alles andere kann gleich noch klappen. */
const ABSAGEN = ['NEU_GELESEN', 'SCHON_KONTROLLIERT', 'ANDERE_LIEFERUNG']
export const istAbsage = (fehler: unknown): fehler is ApiFehler =>
    fehler instanceof ApiFehler && (fehler.status === 400 || fehler.status === 404 || (fehler.status === 409 && ABSAGEN.includes(fehler.code ?? '')))

/** Dieselben Angaben? Der Prüfwert `stand` zählt nicht: Eine Wiederholung schickt den ursprünglichen. */
const gleicheAngaben = (a: Sendung, b: Sendung) =>
    JSON.stringify([a.eingabe.positionen, a.ids]) === JSON.stringify([b.eingabe.positionen, b.ids])

/**
 * Welcher der unbeantworteten Versuche ist beim Server angekommen? `null`, wenn es sicher keiner ist.
 * Wirft, wenn sich das für einen gerade nicht sagen lässt und kein anderer angekommen ist.
 */
async function findeGespeicherte(versuche: Sendung[]): Promise<{ versuch: Sendung; ergebnis: KontrolleErgebnis } | null> {
    let unklar: { fehler: unknown } | null = null
    for (const versuch of versuche) {
        try {
            const ergebnis = await ladeKontrolleZuVorgang(versuch.eingabe.vorgangId)
            if (ergebnis) return { versuch, ergebnis }
        } catch (fehler) {
            unklar = { fehler }
        }
    }
    if (unklar) throw unklar.fehler
    return null
}

/**
 * Speichert die Kontrolle und gibt danach ihre Fotos zum Hochladen frei. Scheitert es, bleibt der
 * Versuch im Entwurf vermerkt. Unverändert wiederholt ist er für den Server dieselbe Kontrolle.
 * Eine geänderte Fassung bekommt eine eigene `vorgangId`: Sonst hielte das Handy die Antwort auf die
 * erste Fassung für die Antwort auf die zweite.
 *
 * @param merke sichert jeden neuen Stand des Entwurfs, die offene Seite zeigt ihn zugleich
 */
export async function sendeKontrolle(entwurf: Entwurf, { positionen, stand }: Pick<LieferungDetail, 'positionen' | 'stand'>, merke = speichereEntwurf): Promise<GesendeteKontrolle> {
    const { lieferungId, vorgangId, eingaben, gesendet } = entwurf
    // Ist der Handy-Speicher nicht nutzbar, gibt es keine Fotos. Die Kontrolle selbst geht trotzdem.
    const fotos = await entwurfsFotos(lieferungId).catch(() => [])
    const { positionen: gemeint, ids } = alsKontrollPositionen(eingaben, positionen, new Set(fotos.flatMap(f => f.position ?? [])))
    const verbraucht = gesendet.some(v => v.eingabe.vorgangId === vorgangId)
    const neu: Sendung = { eingabe: { vorgangId: verbraucht ? neueKennung() : vorgangId, stand, positionen: gemeint }, ids }
    const wiederholt = gesendet.find(v => gleicheAngaben(v, neu))
    const sendung = wiederholt ?? neu

    /** Kam ein früherer Versuch doch an? Dann gilt der, und seine Fotos gehören zu seinen Positionen. */
    const frueherGespeichert = async (): Promise<GesendeteKontrolle | null> => {
        const da = await findeGespeicherte(gesendet)
        return da && { kontrolle: await schliesseAb(lieferungId, da.ergebnis, da.versuch.ids), aeltereFassung: da.versuch !== wiederholt }
    }
    if (!wiederholt) {
        const da = await frueherGespeichert()
        if (da) return da
        await merke({ ...entwurf, vorgangId: neu.eingabe.vorgangId, gesendet: [...gesendet, neu] })
    }
    let ergebnis: KontrolleErgebnis
    try {
        ergebnis = await speichereKontrolle(lieferungId, sendung.eingabe)
    } catch (fehler) {
        if (!istAbsage(fehler)) throw fehler
        // Erst nachsehen, dann vergessen: Es kann eine eigene frühere Fassung sein, die im Weg steht.
        const da = await frueherGespeichert().catch(async () => {
            await merke(entwurf)
            throw fehler
        })
        if (da) return da
        // Hat jemand anders kontrolliert, kann keiner der Versuche mehr ankommen. Sonst ist nur dieser erledigt.
        const offen = fehler.code === 'SCHON_KONTROLLIERT' ? [] : gesendet.filter(v => v !== wiederholt)
        const kennung = wiederholt || fehler.code === 'ANDERE_LIEFERUNG' ? neueKennung() : sendung.eingabe.vorgangId
        await merke({ ...entwurf, vorgangId: kennung, gesendet: offen })
        throw fehler
    }
    return { kontrolle: await schliesseAb(lieferungId, ergebnis, sendung.ids), aeltereFassung: false }
}

/**
 * Der Server hat die Kontrolle: Fotos freigeben, Entwurf weg. Klappt das Freigeben nicht, bleibt der
 * Entwurf als abgeschickt liegen und `klaereAlle` holt es nach. Gespeichert ist die Kontrolle trotzdem.
 */
async function schliesseAb(lieferungId: number, ergebnis: KontrolleErgebnis, ids: string[]): Promise<Kontrolle> {
    try {
        await gebeFotosFrei(lieferungId, ergebnis, ids)
        await loescheEntwurf(lieferungId)
    } catch (fehler) {
        console.error('[Wareneingang] Fotos nicht freigegeben:', fehler instanceof Error ? fehler.name : 'unbekannt')
    }
    return ergebnis.kontrolle
}

/** Angefangene Kontrolle samt Fotos wegwerfen, z. B. weil jemand anders schneller war. */
export async function verwerfeEntwurf(lieferungId: number): Promise<void> {
    for (const foto of await entwurfsFotos(lieferungId)) await loescheFoto(foto.id)
    await loescheEntwurf(lieferungId)
}

/**
 * Die Antwort auf ein Speichern kam nie an: nachsehen, ob der Server die Kontrolle hat, und dann
 * ihre Fotos freigeben. Hat er sie nicht, bleibt sie Entwurf. Von selbst wird nichts gespeichert.
 *
 * @returns true, wenn sie gespeichert ist, false, wenn sicher nicht. Wirft, wenn es sich gerade nicht klären lässt.
 */
export async function klaereEntwurf({ lieferungId, gesendet }: Entwurf): Promise<boolean> {
    const da = await findeGespeicherte(gesendet)
    if (!da) return false
    await schliesseAb(lieferungId, da.ergebnis, da.versuch.ids)
    return true
}

const melde = (was: string) => (fehler: unknown) =>
    console.warn(`[Wareneingang] ${was}:`, fehler instanceof Error ? fehler.name : 'unbekannt')

async function klaereAlle(): Promise<void> {
    const entwuerfe = await eigeneEntwuerfe().catch(() => [])
    // Jeder für sich: Was sich gerade nicht klären lässt, versucht der nächste Anlass wieder.
    for (const entwurf of entwuerfe) await klaereEntwurf(entwurf).catch(melde('Offene Kontrolle nicht geklärt'))
}

const HALTBAR_MS = 60 * 24 * 60 * 60 * 1000

/**
 * Angefangenes, das 60 Tage niemand mehr angefasst hat. Abgeschicktes nur, wenn der Server sicher
 * keinen der Versuche kennt. Lässt sich das gerade nicht sagen, bleibt es liegen.
 */
async function raeumeAlteAuf(): Promise<void> {
    const zuletzt = new Map<number, number>()
    const merkeZeit = (id: number, zeit: number) => zuletzt.set(id, Math.max(zeit, zuletzt.get(id) ?? 0))
    for (const { lieferungId, erstelltAm } of await entwurfsFotoZeiten()) merkeZeit(lieferungId, erstelltAm)
    const entwuerfe = await eigeneEntwuerfe()
    for (const { lieferungId, geaendertAm } of entwuerfe) merkeZeit(lieferungId, geaendertAm ?? Date.now())
    for (const [id, zeit] of zuletzt) {
        if (zeit >= Date.now() - HALTBAR_MS) continue
        const entwurf = entwuerfe.find(e => e.lieferungId === id)
        const gespeichert = entwurf ? await klaereEntwurf(entwurf).catch(() => null) : false
        if (gespeichert === false) await verwerfeEntwurf(id)
    }
}

export async function starteWareneingang(): Promise<void> {
    await klaereAlle()
    await raeumeAlteAuf().catch(melde('Altes nicht aufgeräumt'))
    await starteFotoUebertragung()
}

async function uebertrage(): Promise<void> {
    await klaereAlle()
    await uebertrageFotos()
}

/** Für `useUebertragung`: läuft in der ganzen App mit. */
export const WARENEINGANG_UEBERTRAGUNG = { starte: starteWareneingang, uebertrage, beende: beendeFotoUebertragung }
