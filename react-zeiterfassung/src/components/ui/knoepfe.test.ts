import { expect, it } from 'vitest'
import * as knoepfe from './knoepfe'

it.each(Object.entries(knoepfe))('%s nennt genau eine Schriftfarbe, sonst gewinnt die falsche', (_name, klassen) => {
    expect(klassen.split(' ').filter(k => /^text-(white|[a-z]+-\d+)$/.test(k))).toHaveLength(1)
})
it('der Gefahrknopf ist rot beschriftet', () => {
    expect(knoepfe.GEFAHRKNOPF.split(' ')).toContain('text-red-700')
})
