import { describe, expect, it } from 'vitest'
import { bildUnterschrift } from './bild'

const bild = { id: 1, name: 'dach.jpg', url: '/bild/1' }

describe('bildUnterschrift', () => {
    it('zeigt Datum und Kürzel dessen, der hochgeladen hat', () => {
        expect(bildUnterschrift({ ...bild, uploadDatum: '2026-11-30T10:00:00', uploadedByVorname: 'Max', uploadedByNachname: 'Mustermann' }))
            .toEqual({ datum: '30.11.2026', von: 'M. Mustermann' })
    })

    it('ohne Datum und Person bleibt beides leer', () => {
        expect(bildUnterschrift(bild)).toEqual({ datum: '', von: null })
    })

    it('mit nur einem Namensteil fehlt der andere still', () => {
        expect(bildUnterschrift({ ...bild, uploadedByNachname: 'Mustermann' }).von).toBe('. Mustermann')
        expect(bildUnterschrift({ ...bild, uploadedByVorname: 'Max' }).von).toBe('M. ')
    })
})
