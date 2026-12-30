import { alsJson, anfrage, ApiFehler, ladeDateiHoch, mitZeitlimit } from '../../lib/apiAnfrage'
import type { KontrolleErgebnis, KontrollEingabe, LieferungDetail, LieferungsSeite, WareneingangStand } from './wareneingang'

export const LIEFERUNGEN_JE_SEITE = 25
/** Hängt die Verbindung am Lkw, soll der Mitarbeiter das nach einer halben Minute wissen. */
const KONTROLLE_ZEITLIMIT_MS = 30_000

export async function ladeStand(): Promise<WareneingangStand> {
    const res = await anfrage('/api/wareneingang/stand', 'Der Wareneingang konnte nicht geladen werden.')
    return alsJson<WareneingangStand>(res, d => typeof d?.erweitert === 'boolean' && typeof d.offen === 'number')
}

export async function ladeLieferungen(suche: string, seite: number): Promise<LieferungsSeite> {
    const parameter = new URLSearchParams({ suche, page: String(seite), size: String(LIEFERUNGEN_JE_SEITE) })
    const res = await anfrage(`/api/wareneingang/lieferungen?${parameter}`, 'Die Lieferungen konnten nicht geladen werden.')
    return alsJson<LieferungsSeite>(res, d => Array.isArray(d?.eintraege) && typeof d.gesamt === 'number')
}

export async function ladeLieferung(id: number): Promise<LieferungDetail> {
    const res = await anfrage(`/api/wareneingang/lieferungen/${id}`, 'Die Lieferung konnte nicht geladen werden.')
    return alsJson<LieferungDetail>(res, d => typeof d?.lieferung?.id === 'number' && Array.isArray(d.positionen))
}

const istErgebnis = (d: KontrolleErgebnis) => typeof d?.kontrolle?.id === 'number' && Array.isArray(d.positionen)

export function speichereKontrolle(id: number, eingabe: KontrollEingabe): Promise<KontrolleErgebnis> {
    return mitZeitlimit(KONTROLLE_ZEITLIMIT_MS, async signal => {
        const res = await anfrage(`/api/wareneingang/lieferungen/${id}/kontrolle`, 'Die Kontrolle konnte nicht gespeichert werden.', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(eingabe),
            signal,
        })
        return alsJson<KontrolleErgebnis>(res, istErgebnis)
    })
}

const VORGANG_FEHLER = 'Die Kontrolle konnte nicht geladen werden.'

/**
 * Kontrolle zu einem früheren Versuch, `null` = nicht gespeichert. Speichert selbst nie etwas.
 * Nur ein 404 mit Satz kommt vom Programm. Eines ohne stammt von etwas dazwischen und sagt nichts aus.
 */
export function ladeKontrolleZuVorgang(vorgangId: string): Promise<KontrolleErgebnis | null> {
    return mitZeitlimit(KONTROLLE_ZEITLIMIT_MS, async signal => {
        const res = await anfrage(`/api/wareneingang/kontrollen/vorgang/${encodeURIComponent(vorgangId)}`, VORGANG_FEHLER, { signal })
        return alsJson<KontrolleErgebnis>(res, istErgebnis)
    }).catch((fehler: unknown) => {
        if (fehler instanceof ApiFehler && fehler.status === 404 && fehler.message !== VORGANG_FEHLER) return null
        throw fehler
    })
}

export function ladeFotoHoch(datei: File, foto: { id: string; kontrolleId: number | null; positionId: number | null }): Promise<{ id: number }> {
    const formular = new FormData()
    formular.append('datei', datei)
    formular.append('fotoId', foto.id)
    if (foto.positionId !== null) formular.append('positionId', String(foto.positionId))
    return ladeDateiHoch(`/api/wareneingang/kontrollen/${foto.kontrolleId}/fotos`, 'Das Foto wurde nicht angenommen.', formular, (d: { id: number }) => typeof d?.id === 'number')
        .catch((fehler: unknown) => {
            // Nur gerade gesperrt: gleich noch einmal, das Foto selbst ist in Ordnung.
            if (fehler instanceof ApiFehler && fehler.code === 'WIRD_GESPEICHERT') throw new ApiFehler(fehler.message, 503, fehler.code)
            throw fehler
        })
}
