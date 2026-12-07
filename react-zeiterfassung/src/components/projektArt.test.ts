import { describe, expect, it } from 'vitest'
import { projektArtKlassen, projektArtText } from './projektArt'

describe('projektArtText', () => {
    it('nimmt den Anzeigenamen vom Server, wenn es einen gibt', () => {
        expect(projektArtText('PAUSCHAL', 'Pauschalauftrag')).toBe('Pauschalauftrag')
    })

    it('übersetzt bekannte Arten ohne Anzeigenamen', () => {
        expect(projektArtText('PAUSCHAL')).toBe('Pauschal')
        expect(projektArtText('REGIE', '')).toBe('Regie')
        expect(projektArtText('INTERN', null)).toBe('Intern')
        expect(projektArtText('GARANTIE')).toBe('Garantie')
    })

    it('zeigt unbekannte Arten als Rohwert', () => {
        expect(projektArtText('SONDER')).toBe('SONDER')
    })
})

describe('projektArtKlassen', () => {
    it('Pauschal in Rose, Regie und Intern in Slate', () => {
        expect(projektArtKlassen('PAUSCHAL')).toBe('bg-rose-50 text-rose-700')
        expect(projektArtKlassen('REGIE')).toBe('bg-slate-200 text-slate-800')
        expect(projektArtKlassen('INTERN')).toBe('bg-slate-100 text-slate-600')
    })

    it('Garantie bleibt Amber, weil sie auf Nacharbeit hinweist', () => {
        expect(projektArtKlassen('GARANTIE')).toBe('bg-amber-100 text-amber-700')
    })

    it('unbekannte Arten neutral', () => {
        expect(projektArtKlassen('SONDER')).toBe('bg-slate-100 text-slate-600')
    })
})
