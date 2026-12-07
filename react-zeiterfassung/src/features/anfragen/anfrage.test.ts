import { describe, expect, it } from 'vitest'
import { anfragenAdresse, zuAnfrage, zuAnfrageListe, zuBild } from './anfrage'

describe('zuAnfrage', () => {
    it('übernimmt die Felder und nennt das Handy „kundenMobil“', () => {
        expect(zuAnfrage({ id: 1, bauvorhaben: 'Vordach', kundenName: 'Max Mustermann', kundenMobiltelefon: '0151 1', projektOrt: 'Würzburg', abgeschlossen: false }))
            .toEqual(expect.objectContaining({ id: 1, bauvorhaben: 'Vordach', kundenName: 'Max Mustermann', kundenMobil: '0151 1', projektOrt: 'Würzburg' }))
    })

    it('übernimmt Kundennummer und Ansprechpartner des Kunden', () => {
        const a = zuAnfrage({ id: 3, bauvorhaben: 'Tor', kundennummer: 'K-1001', kundenAnsprechpartner: 'Erika Musterfrau' })
        expect(a.kundennummer).toBe('K-1001')
        expect(a.ansprechpartner).toBe('Erika Musterfrau')
    })

    it('ohne Kunden steht „Kein Kunde“', () => {
        expect(zuAnfrage({ id: 2, bauvorhaben: 'Zaun' }).kundenName).toBe('Kein Kunde')
    })
})

describe('zuAnfrageListe', () => {
    const offen = { id: 1, bauvorhaben: 'Vordach', abgeschlossen: false }
    const fertig = { id: 2, bauvorhaben: 'Alt', abgeschlossen: true }

    it('nimmt eine nackte Liste oder eine Seite und lässt erledigte weg', () => {
        expect(zuAnfrageListe([offen, fertig]).map(a => a.id)).toEqual([1])
        expect(zuAnfrageListe({ content: [offen, fertig] }).map(a => a.id)).toEqual([1])
        expect(zuAnfrageListe({ anfragen: [offen] }).map(a => a.id)).toEqual([1])
        expect(zuAnfrageListe({})).toEqual([])
    })
})

describe('zuBild', () => {
    it('nimmt den Dateinamen und baut ohne Vorschau die Vorschau-Adresse', () => {
        expect(zuBild({ id: 3, originalDateiname: 'vordach.jpg', url: '/d/3' }))
            .toEqual({ id: 3, name: 'vordach.jpg', url: '/d/3', thumbnailUrl: '/d/3/thumbnail' })
        expect(zuBild({ id: 4, originalDateiname: 'x.jpg', url: '/d/4', thumbnailUrl: '/klein/4' }).thumbnailUrl).toBe('/klein/4')
    })
})

describe('anfragenAdresse', () => {
    it('ohne Suche die ersten 15, mit Suche bis 20 Treffer, Suchbegriff kodiert', () => {
        expect(anfragenAdresse('')).toBe('/api/anfragen?size=15')
        expect(anfragenAdresse('Müller & Söhne')).toBe('/api/anfragen?q=M%C3%BCller%20%26%20S%C3%B6hne&size=20')
    })
})
