import { describe, expect, it } from 'vitest'
import {
    alsKontrollPositionen, hauptknopfText, hinweisAnzeige, istAbweichung, mengeText, mitAngekommen, mitLautLieferschein, mitMangel,
    neueEingabe, passeAn, pruefe, teileAuf, vorbelegung,
} from './kontrolle'
import { position } from './testdaten'

describe('Hauptknopf', () => {
    it('sagt, womit verglichen wurde, und zählt Mängel', () => {
        expect(hauptknopfText(0, true)).toBe('Alles passt laut Bestellung')
        expect(hauptknopfText(0, false)).toBe('Alles passt laut Lieferschein')
        expect(hauptknopfText(1, true)).toBe('Ware annehmen (1 Mangel)')
        expect(hauptknopfText(3, false)).toBe('Ware annehmen (3 Mängel)')
    })
})

describe('Hinweise', () => {
    it('warnt bei „noch offen“ nicht und schreibt bei Unsicherem „bitte prüfen“', () => {
        expect(hinweisAnzeige('NOCH_OFFEN')).toEqual({ text: 'Rest kommt noch', ton: 'ruhig' })
        expect(hinweisAnzeige('UNSICHER')?.text).toMatch(/^Bitte prüfen/)
        expect(hinweisAnzeige('EINHEIT_PRUEFEN')?.text).toMatch(/^Bitte prüfen/)
        expect(hinweisAnzeige('NICHT_BESTELLT')).toEqual({ text: 'Nicht bestellt', ton: 'gelb' })
        expect(hinweisAnzeige(null)).toBeNull()
    })
    it('stellt nur echte Abweichungen nach oben', () => {
        const offen = position({ schluessel: 'L2', hinweis: 'NOCH_OFFEN' })
        const fehlt = position({ schluessel: 'B3', hinweis: 'FEHLT_AUF_LIEFERSCHEIN' })
        expect(teileAuf([fehlt, position(), offen])).toEqual({ abweichend: [fehlt], uebrige: [position(), offen] })
    })
})

it('schreibt Mengen deutsch und mit Einheit', () => {
    expect(mengeText(1234.5, 'kg')).toBe('1.234,5\u00a0kg')
    expect(mengeText(4, null)).toBe('4')
    expect(mengeText(null, 'Stk')).toBe('–')
})

describe('Eingabe zu einer Position', () => {
    it('belegt „Angekommen“ mit der Menge vom Lieferschein vor, mit 0 nur, wenn die Ware darauf fehlt', () => {
        expect(vorbelegung(position({ lautLieferschein: 2.5 })).angekommen).toBe('2,5')
        expect(vorbelegung(position({ lautLieferschein: null, hinweis: 'FEHLT_AUF_LIEFERSCHEIN' })).angekommen).toBe('0')
        const unlesbar = position({ lautLieferschein: null, hinweis: 'UNSICHER' })
        expect(vorbelegung(unlesbar).angekommen).toBe('')
        expect(pruefe(vorbelegung(unlesbar), unlesbar).angekommen).toBeTruthy()
        expect(istAbweichung(vorbelegung(position()), position())).toBe(false)
    })
    it('macht aus einer anderen Menge von selbst „Menge falsch“ und nimmt es wieder zurück', () => {
        const p = position()
        const weniger = mitAngekommen(vorbelegung(p), p, '3')
        expect(weniger.mangel).toBe('MENGE_FALSCH')
        expect(mitAngekommen(weniger, p, '4').mangel).toBeNull()
        expect(mitAngekommen({ ...vorbelegung(p), mangel: 'BESCHAEDIGT' }, p, '3').mangel).toBe('BESCHAEDIGT')
    })
    it('hält beim Tippen eine unfertige Zahl nicht für einen Mangel', () => {
        expect(mitAngekommen(vorbelegung(position()), position(), '').mangel).toBeNull()
        expect(mitAngekommen(vorbelegung(position()), position(), '3,').mangel).toBeNull()
    })
    it('zählt Ware, die nicht auf dem Lieferschein steht, aber da ist, nicht als Mangel', () => {
        const p = position({ schluessel: 'B1', lautLieferschein: null, hinweis: 'FEHLT_AUF_LIEFERSCHEIN' })
        const da = mitAngekommen(vorbelegung(p), p, '4')
        expect(da.mangel).toBeNull()
        expect(istAbweichung(da, p)).toBe(true)
    })
    it('zieht „Angekommen“ mit, wenn nur die Menge vom Lieferschein falsch gelesen war', () => {
        const p = position({ lautLieferschein: 41 })
        const neu = mitLautLieferschein(vorbelegung(p), '4')
        expect(neu).toMatchObject({ lautLieferschein: '4', angekommen: '4', mangel: null })
        const gezaehlt = mitAngekommen(vorbelegung(p), p, '3')
        expect(mitLautLieferschein(gezaehlt, '4').angekommen).toBe('3')
    })
    it('nimmt ein von selbst gesetztes „Menge falsch“ zurück, wenn die berichtigte Menge passt', () => {
        const p = position({ lautLieferschein: 41 })
        const gezaehlt = mitAngekommen(vorbelegung(p), p, '4')
        expect(gezaehlt.mangel).toBe('MENGE_FALSCH')
        expect(mitLautLieferschein(gezaehlt, '4')).toMatchObject({ lautLieferschein: '4', angekommen: '4', mangel: null })
        // Beim Weitertippen gilt wieder, was gezählt wurde.
        expect(mitLautLieferschein(mitLautLieferschein(gezaehlt, '4'), '40')).toMatchObject({ angekommen: '4', mangel: 'MENGE_FALSCH' })
    })
    it('lässt ein selbst gewähltes „Menge falsch“ und andere Mängel beim Berichtigen stehen', () => {
        const p = position({ lautLieferschein: 41 })
        const gewaehlt = mitMangel(mitAngekommen(vorbelegung(p), p, '4'), 'MENGE_FALSCH')
        expect(mitLautLieferschein(gewaehlt, '4').mangel).toBe('MENGE_FALSCH')
        expect(mitLautLieferschein(mitMangel(gewaehlt, 'BESCHAEDIGT'), '4').mangel).toBe('BESCHAEDIGT')
    })
})

describe('Prüfung vor dem Übernehmen', () => {
    it('verlangt bei „Menge falsch“ eine Menge, die wirklich abweicht', () => {
        const p = position()
        expect(pruefe({ ...vorbelegung(p), mangel: 'MENGE_FALSCH' }, p).angekommen).toBe('Trag ein, wie viel wirklich angekommen ist.')
        expect(pruefe({ ...vorbelegung(p), mangel: 'MENGE_FALSCH', angekommen: '' }, p).angekommen).toBeTruthy()
        expect(pruefe({ ...vorbelegung(p), mangel: 'MENGE_FALSCH', angekommen: '3' }, p)).toEqual({})
        // Der Lieferschein stimmt, geliefert wurde trotzdem mehr als bestellt.
        const mehr = position({ bestellt: 4, lautLieferschein: 5, hinweis: 'MEHR_ALS_BESTELLT' })
        expect(pruefe({ ...vorbelegung(mehr), mangel: 'MENGE_FALSCH' }, mehr)).toEqual({})
        const fehlt = position({ lautLieferschein: null, hinweis: 'FEHLT_AUF_LIEFERSCHEIN' })
        expect(pruefe({ ...vorbelegung(fehlt), mangel: 'MENGE_FALSCH' }, fehlt)).toEqual({})
    })
    it('lehnt negative und unlesbare Mengen und zu lange Bemerkungen ab', () => {
        const p = position()
        expect(pruefe({ ...vorbelegung(p), angekommen: '-1' }, p).angekommen).toBeTruthy()
        expect(pruefe({ ...vorbelegung(p), lautLieferschein: 'vier' }, p).lautLieferschein).toBeTruthy()
        expect(pruefe({ ...vorbelegung(p), bemerkung: 'x'.repeat(501) }, p).bemerkung).toBeTruthy()
    })
    it('braucht bei ergänzten Positionen Bezeichnung und Menge', () => {
        expect(Object.keys(pruefe(neueEingabe('neu-1'), null))).toEqual(['bezeichnung', 'angekommen'])
        expect(pruefe({ ...neueEingabe('neu-1'), bezeichnung: 'Winkel', angekommen: '2' }, null)).toEqual({})
    })
})

describe('Was zum Server geht', () => {
    const [a, b] = [position(), position({ schluessel: 'L2', bezeichnung: 'Flachstahl', lautLieferschein: 10 })]
    it('lässt Unverändertes weg: leer heißt „alles passt“', () => {
        expect(alsKontrollPositionen([], [a, b], new Set())).toEqual({ positionen: [], ids: [] })
        expect(alsKontrollPositionen([vorbelegung(a)], [a, b], new Set()).positionen).toEqual([])
    })
    it('schickt nur, was geändert ist', () => {
        const beschaedigt = { ...vorbelegung(a), mangel: 'BESCHAEDIGT' as const, bemerkung: ' 1 Rohr verbogen ' }
        const berichtigt = { ...mitLautLieferschein(vorbelegung(b), '12'), bezeichnung: 'Flachstahl 40 x 5' }
        const neu = { ...neueEingabe('neu-1'), bezeichnung: ' Winkel ', angekommen: '2,5', einheit: 'm' }
        expect(alsKontrollPositionen([beschaedigt, berichtigt, neu], [a, b], new Set())).toEqual({
            ids: ['L1', 'L2', 'neu-1'],
            positionen: [
                { schluessel: 'L1', bezeichnung: null, einheit: null, lautLieferschein: null, angekommen: 4, mangel: 'BESCHAEDIGT', bemerkung: '1 Rohr verbogen' },
                { schluessel: 'L2', bezeichnung: 'Flachstahl 40 x 5', einheit: null, lautLieferschein: 12, angekommen: 12, mangel: null, bemerkung: null },
                { schluessel: null, bezeichnung: 'Winkel', einheit: 'm', lautLieferschein: null, angekommen: 2.5, mangel: null, bemerkung: null },
            ],
        })
    })
    it('nimmt eine Position mit Foto auch ohne Mangel mit, sonst wüsste das Foto nicht wohin', () => {
        expect(alsKontrollPositionen([], [a, b], new Set(['L2'])).ids).toEqual(['L2'])
        const unlesbar = position({ lautLieferschein: null, hinweis: 'UNSICHER' })
        expect(alsKontrollPositionen([], [unlesbar], new Set(['L1'])).positionen).toEqual([expect.objectContaining({ schluessel: 'L1', angekommen: null, mangel: null })])
    })
})

describe('Lieferschein inzwischen neu gelesen', () => {
    it('findet dieselbe Ware unter neuem Schlüssel wieder und nennt, was nicht mehr passt', () => {
        const alt = [
            { ...vorbelegung(position()), mangel: 'BESCHAEDIGT' as const },
            { ...vorbelegung(position({ schluessel: 'L2', bezeichnung: 'Gibt es nicht mehr' })), bemerkung: 'x' },
            { ...neueEingabe('neu-1'), bezeichnung: 'Winkel' },
        ]
        const { eingaben, umbenannt, verloren } = passeAn(alt, [position({ schluessel: 'L77' })])
        expect(eingaben.map(e => e.id)).toEqual(['L77', 'neu-1'])
        expect(eingaben[0].mangel).toBe('BESCHAEDIGT')
        expect([...umbenannt]).toEqual([['L1', 'L77']])
        expect(verloren).toEqual(['L2'])
    })
    it('rät nicht, wenn die Bezeichnung zweimal vorkommt', () => {
        const { eingaben, verloren } = passeAn([{ ...vorbelegung(position()), bemerkung: 'x' }], [position({ schluessel: 'L8' }), position({ schluessel: 'L9' })])
        expect(eingaben).toEqual([])
        expect(verloren).toEqual(['L1'])
    })
})
