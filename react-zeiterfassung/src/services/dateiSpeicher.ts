import { eigeneDB } from './eigeneDB'

/** Angaben zu einer Datei, die noch zum Server muss. */
export interface WartendeDatei {
    id: string
    /** Wer sie aufgenommen hat. Sie geht nie unter einem anderen Namen raus. */
    mitarbeiterId: number
    erstelltAm: number
    dateiname: string
    typ: string
    status: 'wartet' | 'fehler'
    fehler?: string
    /** Versuche, die am Server gescheitert sind (nicht am Netz). */
    versuche: number
    /** Wann der Server zum ersten Mal an dieser Datei gescheitert ist. */
    ersterServerfehlerAm?: number
}

/**
 * Dateien auf dem Handy, bis der Server sie hat (Scans, Fotos vom Wareneingang).
 *
 * Die Datei liegt getrennt von den Angaben, damit das Auflisten nie große PDFs in den Speicher
 * holt. Gespeichert wird als ArrayBuffer, nicht als Blob: ältere iPhones legen Blobs in der
 * IndexedDB nicht zuverlässig ab.
 */
export function dateiSpeicher<E extends WartendeDatei>(datenbank: string, angaben: string) {
    const oeffne = eigeneDB(datenbank, db => {
        db.createObjectStore(angaben, { keyPath: 'id' })
        db.createObjectStore('dateien')
    })
    return {
        oeffne,
        /** Angaben und Datei in einem Schritt: entweder ist beides gesichert oder nichts. */
        async speichere(eintrag: E, datei: ArrayBuffer): Promise<void> {
            const tx = (await oeffne()).transaction([angaben, 'dateien'], 'readwrite')
            try {
                await Promise.all([tx.objectStore(angaben).put(eintrag), tx.objectStore('dateien').put(datei, eintrag.id), tx.done])
            } catch (fehler) {
                tx.done.catch(() => undefined)
                throw fehler
            }
        },
        /** Einträge eines Mitarbeiters, ältester zuerst. */
        async lese(mitarbeiterId: number): Promise<E[]> {
            const alle = await (await oeffne()).getAll(angaben) as E[]
            return alle.filter(e => e.mitarbeiterId === mitarbeiterId)
                .sort((a, b) => a.erstelltAm - b.erstelltAm || a.id.localeCompare(b.id))
        },
        async leseDatei(id: string): Promise<ArrayBuffer | undefined> {
            return (await oeffne()).get('dateien', id)
        },
        async aktualisiere(eintrag: E): Promise<void> {
            await (await oeffne()).put(angaben, eintrag)
        },
        /** Mehrere Angaben in einem Zug ändern. Inzwischen Gelöschtes kommt dabei nicht zurück. */
        async aendereAlle(aendern: (eintrag: E) => E | null): Promise<void> {
            const tx = (await oeffne()).transaction(angaben, 'readwrite')
            for (const eintrag of await tx.store.getAll() as E[]) {
                const neu = aendern(eintrag)
                if (neu) await tx.store.put(neu)
            }
            await tx.done
        },
        async loesche(id: string): Promise<void> {
            const tx = (await oeffne()).transaction([angaben, 'dateien'], 'readwrite')
            await Promise.all([tx.objectStore(angaben).delete(id), tx.objectStore('dateien').delete(id), tx.done])
        },
    }
}

/** Eindeutige Kennung, auch dort, wo der Browser `randomUUID` noch nicht kennt. */
export function neueKennung(): string {
    if (crypto.randomUUID) return crypto.randomUUID()
    const b = crypto.getRandomValues(new Uint8Array(16))
    b[6] = (b[6] & 0x0f) | 0x40
    b[8] = (b[8] & 0x3f) | 0x80
    const hex = [...b].map(z => z.toString(16).padStart(2, '0')).join('')
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

let letzteZeit = 0

/** Zeitstempel für `erstelltAm`: nie zweimal derselbe, damit die Reihenfolge feststeht. */
export function aufnahmeZeit(): number {
    letzteZeit = Math.max(Date.now(), letzteZeit + 1)
    return letzteZeit
}
