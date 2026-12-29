import { describe, expect, it } from 'vitest'
import { summen, type Position } from './positionen'

const position = (teil: Partial<Position>): Position => ({
    id: 1, beschreibung: 'Schrauben', menge: null, einheit: null, einzelpreis: null, betragNetto: null, betragBrutto: null, mwstSatz: 19, istFuerFirma: false, ...teil,
})

describe('Summen der angehakten Positionen', () => {
    it('zählt nur, was angehakt ist, und ergänzt den fehlenden Betrag über den Steuersatz', () => {
        const ergebnis = summen([
            position({ id: 1, betragBrutto: 119 }), position({ id: 2, betragNetto: 100, mwstSatz: 7 }), position({ id: 3, betragBrutto: 50 }),
        ], new Set([1, 2]))
        expect(ergebnis.netto).toBeCloseTo(200)
        expect(ergebnis.brutto).toBeCloseTo(226)
        expect(ergebnis.mwst).toBeCloseTo(26)
        expect(ergebnis.jeSatz.map(([satz, betrag]) => [satz, Math.round(betrag)])).toEqual([[19, 19], [7, 7]])
    })
    it('ist ohne Auswahl null', () => {
        expect(summen([position({ betragBrutto: 10 })], new Set())).toEqual({ netto: 0, brutto: 0, mwst: 0, jeSatz: [] })
    })
})
