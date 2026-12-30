import { openDB, type IDBPDatabase } from 'idb'

/**
 * Eigene IndexedDB je Bereich statt weiterer Stores in `zeiterfassung-db`: Ein noch laufender alter
 * Service Worker hält jene Datenbank offen und würde das Anheben ihrer Version blockieren. Dann
 * stünden auch die Buchungen still.
 */
export function eigeneDB(name: string, anlegen: (db: IDBPDatabase) => void): () => Promise<IDBPDatabase> {
    let verbindung: Promise<IDBPDatabase> | undefined
    return () => {
        // `async`, weil ein gesperrter Speicher schon beim Aufruf wirft statt erst im Versprechen.
        verbindung ??= (async () => openDB(name, 1, {
            upgrade: anlegen,
            // iOS beendet Verbindungen im Hintergrund: beim nächsten Zugriff neu öffnen.
            terminated() { verbindung = undefined },
        }))().catch(fehler => {
            verbindung = undefined
            throw fehler
        })
        return verbindung
    }
}
