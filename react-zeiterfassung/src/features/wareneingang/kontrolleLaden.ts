import { ladeEntwurf, speichereEntwurf, type Entwurf } from './entwurfSpeicher'
import { entwurfsFotos, ordneFotosZu, type EntwurfsFoto } from './fotoWarteschlange'
import { passeAn } from './kontrolle'
import { klaereEntwurf, verwerfeEntwurf } from './kontrolleSenden'
import type { LieferungDetail } from './wareneingang'
import { ladeLieferung } from './wareneingangApi'

export interface Lage {
    detail: LieferungDetail
    entwurf: Entwurf
    fotos: EntwurfsFoto[]
    /** Etwas passt nach erneutem Lesen des Lieferscheins nicht mehr zusammen. */
    hinweis: string | null
}

const NEU_GELESEN = 'Der Lieferschein wurde neu gelesen.'

/** Schon kontrolliert. Eigene Eingaben gehören zu nichts mehr, außer es ist unklar, wessen Kontrolle das ist. */
async function schonKontrolliert(detail: LieferungDetail, entwurf: Entwurf, fotos: EntwurfsFoto[]): Promise<Lage> {
    const fertig = { detail, entwurf: { ...entwurf, eingaben: [], gesendet: [] }, fotos: [] }
    // Erst jetzt nachsehen: Der eigene Versuch kann gerade eben noch angekommen sein.
    const eigene = await klaereEntwurf(entwurf).catch(() => null)
    if (eigene) return { ...fertig, hinweis: null }
    if (eigene === null) {
        return { detail, entwurf, fotos, hinweis: 'Ob deine Kontrolle gespeichert ist, ließ sich gerade nicht klären. Deine Eingaben und Fotos bleiben so lange auf dem Handy.' }
    }
    await verwerfeEntwurf(entwurf.lieferungId).catch(() => undefined)
    const angefangen = entwurf.eingaben.length > 0 || fotos.length > 0
    return { ...fertig, hinweis: angefangen ? 'Deine angefangene Kontrolle wurde verworfen, weil die Lieferung schon kontrolliert ist.' : null }
}

/**
 * Lieferung samt angefangener Kontrolle.
 *
 * @param offen der Entwurf der offenen Seite, `null` beim ersten Laden. Er wird erst nach dem Warten
 * auf den Server gelesen, damit inzwischen Eingetragenes nicht verloren geht.
 */
export async function ladeLage(id: number, offen: () => Entwurf | null): Promise<Lage> {
    const gesichert = offen() ?? await ladeEntwurf(id)
    // Lässt sich das gerade nicht klären, bleibt alles stehen und die Seite geht trotzdem auf.
    const gespeichert = await klaereEntwurf(gesichert).catch(() => false)
    const detail = await ladeLieferung(id)
    const fotos = await entwurfsFotos(id).catch(() => [])
    const entwurf = gespeichert ? await ladeEntwurf(id) : offen() ?? gesichert
    if (detail.kontrolle) return gespeichert ? { detail, entwurf, fotos: [], hinweis: null } : schonKontrolliert(detail, entwurf, fotos)

    const { eingaben, umbenannt, verloren } = passeAn(entwurf.eingaben, detail.positionen)
    const passt = new Set([...detail.positionen.map(p => p.schluessel), ...eingaben.map(e => e.id)])
    const ziel = (alt: string) => umbenannt.get(alt) ?? (passt.has(alt) ? alt : null)
    const zugeordnet = fotos.map(f => ({ ...f, position: f.position === null ? null : ziel(f.position) }))
    const verrutscht = zugeordnet.filter((f, i) => f.position === null && fotos[i].position !== null).length
    const neu: Entwurf = {
        ...entwurf, eingaben,
        // Kommt ein früherer Versuch doch noch an, müssen seine Fotos zur richtigen Position finden.
        gesendet: entwurf.gesendet.map(v => ({ ...v, ids: v.ids.map(alt => umbenannt.get(alt) ?? alt) })),
    }
    if (umbenannt.size > 0 || verloren.length > 0) await speichereEntwurf(neu)
    if (zugeordnet.some((f, i) => f.position !== fotos[i].position)) await ordneFotosZu(id, ziel)
    const saetze = [
        verloren.length > 0 && 'Einen Teil deiner Eingaben musst du noch einmal eintragen.',
        verrutscht > 0 && (verrutscht === 1 ? '1 Foto gehört jetzt zur ganzen Lieferung.' : `${verrutscht} Fotos gehören jetzt zur ganzen Lieferung.`),
    ].filter(Boolean)
    return { detail, entwurf: neu, fotos: zugeordnet, hinweis: saetze.length > 0 ? [NEU_GELESEN, ...saetze].join(' ') : null }
}
