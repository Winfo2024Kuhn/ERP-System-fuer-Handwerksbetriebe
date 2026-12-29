import { describe, expect, it } from 'vitest'
import { artenKurz, artenSatz, artSatz, lieferantText, mischeErsteSeite, mischeScans, scanTitel, standAnzeige } from './scan'
import { BELEG, LIEFERSCHEIN, RECHNUNG, rechte, scan } from './testdaten'

const ANGEBOT = { typ: 'ANGEBOT', name: 'Angebot' }

describe('Was darf ich scannen?', () => {
    it('nennt die Arten in der Mehrzahl', () => {
        expect(artenSatz(rechte())).toBe('Du darfst scannen: Lieferscheine')
        expect(artenSatz(rechte({ arten: [LIEFERSCHEIN, RECHNUNG, ANGEBOT] }))).toBe('Du darfst scannen: Lieferscheine, Rechnungen, Angebote')
    })
    it('zählt mit Beleg-Recht nicht alles auf', () => {
        expect(artenSatz(rechte({ arten: [LIEFERSCHEIN, RECHNUNG, ANGEBOT, BELEG] }))).toBe('Du darfst alle Arten scannen.')
    })
    it('nimmt bei einer unbekannten Art den Namen vom Server', () => {
        expect(artenSatz(rechte({ arten: [{ typ: 'NEU', name: 'Neue Art' }] }))).toBe('Du darfst scannen: Neue Art')
    })
    it('bleibt auf der Kachel knapp', () => {
        expect(artenKurz([LIEFERSCHEIN])).toBe('Lieferscheine')
        expect(artenKurz([LIEFERSCHEIN, RECHNUNG])).toBe('Lieferscheine und Rechnungen')
        expect(artenKurz([LIEFERSCHEIN, RECHNUNG, ANGEBOT])).toBe('Lieferscheine, Rechnungen und mehr')
        expect(artenKurz([RECHNUNG, LIEFERSCHEIN, BELEG])).toBe('Lieferscheine, Rechnungen, Kassenbons')
    })
    it('bildet den Satz für „Falsch erkannt?“', () => {
        expect(artSatz(LIEFERSCHEIN)).toBe('Das ist ein Lieferschein')
        expect(artSatz(RECHNUNG)).toBe('Das ist eine Rechnung')
        expect(artSatz({ typ: 'NEU', name: 'Neue Art' })).toBe('Das ist: Neue Art')
    })
})

describe('Karte in der Liste', () => {
    it('setzt Art und Nummer als Titel', () => {
        expect(scanTitel(scan())).toBe('Lieferschein LS-4711')
        expect(scanTitel(scan({ nummer: null }))).toBe('Lieferschein')
        expect(scanTitel(scan({ stand: 'WIRD_GELESEN', artName: null, nummer: null }))).toBe('Neuer Scan')
        expect(scanTitel(scan({ stand: 'ART_OFFEN', artName: null, nummer: null }))).toBe('Unbekanntes Dokument')
    })
    it('zeigt einen nur gelesenen Namen nicht wie einen zugeordneten Lieferanten', () => {
        expect(lieferantText(scan())).toBe('Stahlhandel Muster')
        expect(lieferantText(scan({ lieferantId: null, lieferantName: null }))).toBe('Gelesen: „Stahlhandel Muster“')
        expect(lieferantText(scan({ lieferantId: null, lieferantName: null, gelesenerLieferant: null }))).toBeNull()
    })
    it('färbt nur, was Handeln braucht', () => {
        expect(standAnzeige(scan())).toEqual({ ton: 'ruhig', text: 'Liegt beim Lieferanten' })
        expect(standAnzeige(scan({ stand: 'WIRD_GELESEN' }))).toEqual({ ton: 'ruhig', text: 'Gespeichert, wird gelesen …' })
        expect(standAnzeige(scan({ stand: 'GEPRUEFT' }))).toEqual({ ton: 'ruhig', text: 'Vom Büro geprüft' })
        expect(standAnzeige(scan({ stand: 'LIEFERANT_OFFEN' }))).toMatchObject({ ton: 'gelb', text: 'Lieferant auswählen' })
        expect(standAnzeige(scan({ stand: 'ART_OFFEN' }))).toMatchObject({ ton: 'gelb' })
        expect(standAnzeige(scan({ stand: 'POSITIONEN_OFFEN' }))).toMatchObject({ ton: 'gelb', text: 'Positionen auswählen' })
        expect(standAnzeige(scan({ stand: 'NICHT_ERLAUBT' }))).toEqual({ ton: 'rot', text: 'Nicht angenommen' })
    })
    it('sagt bei Kassenbons nicht „beim Lieferanten“', () => {
        expect(standAnzeige(scan({ art: 'BELEG' })).text).toBe('Fertig, liegt im Büro')
        expect(standAnzeige(scan({ lieferantId: null, art: 'SONSTIG' })).text).toBe('Fertig, liegt im Büro')
    })
    it('sagt, wenn keine Positionen gelesen wurden oder die Art inzwischen erlaubt ist', () => {
        expect(standAnzeige(scan({ stand: 'POSITIONEN_OFFEN', positionenGelesen: false }))).toEqual({ ton: 'gelb', text: 'Keine Positionen gelesen' })
        expect(standAnzeige(scan({ stand: 'NICHT_ERLAUBT', nachtraeglichErlaubt: true }))).toEqual({ ton: 'gelb', text: 'Jetzt erlaubt, bitte annehmen' })
    })
    it('verlangt nichts mehr, was der Nutzer nicht mehr ändern kann', () => {
        expect(standAnzeige(scan({ stand: 'LIEFERANT_OFFEN', aenderbar: false }))).toEqual({ ton: 'ruhig', text: 'Liegt im Büro' })
    })
})

describe('Liste zusammenführen', () => {
    it('ersetzt gleiche IDs und sortiert neueste zuerst', () => {
        const neu = scan({ id: 2, nummer: 'neu' })
        expect(mischeScans([scan({ id: 2 }), scan({ id: 1 })], [scan({ id: 3 }), neu]).map(s => [s.id, s.nummer]))
            .toEqual([[3, 'LS-4711'], [2, 'neu'], [1, 'LS-4711']])
    })
    it('entfernt beim Neuladen, was es auf dem Server nicht mehr gibt, und behält ältere Seiten', () => {
        const alt = [5, 4, 3, 2, 1].map(id => scan({ id }))
        expect(mischeErsteSeite(alt, [scan({ id: 5 }), scan({ id: 3 })], true).map(s => s.id)).toEqual([5, 3, 2, 1])
        expect(mischeErsteSeite(alt, [scan({ id: 5 })], false).map(s => s.id)).toEqual([5])
    })
    it('entfernt auch den neuesten Scan, wenn ihn das Büro entfernt hat', () => {
        expect(mischeErsteSeite([scan({ id: 6 }), scan({ id: 5 })], [scan({ id: 5 })], false).map(s => s.id)).toEqual([5])
        expect(mischeErsteSeite([scan({ id: 6 })], [], false)).toEqual([])
    })
})
