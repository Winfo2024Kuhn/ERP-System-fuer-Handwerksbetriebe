import { renderHook, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { GEBURTSTAGE_FEHLER_TEXT, useKalenderDaten } from './useKalenderDaten'

/** Geburtstage im Handy-Kalender. Nur Dummy-Daten. */

function antwort(body: unknown) {
    return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(body) } as Response)
}

afterEach(() => vi.unstubAllGlobals())

describe('useKalenderDaten – Geburtstage', () => {
    it('lädt die Geburtstage je Monat ohne Code in der Adresse und setzt sie in den Tag', async () => {
        const fetchMock = vi.fn((url: string) => {
            if (url.startsWith('/api/kalender/mobile/geburtstage')) {
                return antwort([{ datum: '2026-12-17', art: 'KUNDE', name: 'Max Mustermann', firma: 'Muster GmbH', mitarbeiterId: null, kundeId: 7, lieferantId: null }])
            }
            return antwort([])
        })
        vi.stubGlobal('fetch', fetchMock)

        const bereich = { von: '2026-12-17', bis: '2026-12-17' }
        const { result } = renderHook(() => useKalenderDaten('geheim', bereich))

        await waitFor(() => expect(result.current.termineProTag).not.toBeNull())
        const tag = result.current.termineProTag!.get('2026-12-17') ?? []
        expect(tag.map(t => t.titel)).toEqual(['Geburtstag Max Mustermann'])

        const urls = fetchMock.mock.calls.map(c => String(c[0]))
        expect(urls).toContain('/api/kalender/mobile/geburtstage?von=2026-12-01&bis=2026-12-31')
        expect(urls.some(u => u.includes('geheim'))).toBe(false)
    })

    it('ein Fehler bei den Geburtstagen lässt die Termine stehen und meldet nur einen Hinweis', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {})
        const fetchMock = vi.fn((url: string) => {
            if (url.startsWith('/api/kalender/mobile/geburtstage')) {
                return Promise.resolve({ ok: false, status: 500, json: () => Promise.resolve({}) } as Response)
            }
            if (url.startsWith('/api/kalender/mobile?')) {
                return antwort([{
                    id: 5, titel: 'Aufmaß Max Mustermann', beschreibung: null, datum: '2026-12-17', startZeit: null, endeZeit: null,
                    ganztaegig: true, farbe: null, projektId: null, projektName: null, kundeId: null, kundeName: null, lieferantId: null,
                    lieferantName: null, anfrageId: null, anfrageBetreff: null, erstellerId: null, erstellerName: null, teilnehmer: [],
                }])
            }
            return antwort([])
        })
        vi.stubGlobal('fetch', fetchMock)

        const bereich = { von: '2026-12-17', bis: '2026-12-17' }
        const { result } = renderHook(() => useKalenderDaten('geheim', bereich))

        await waitFor(() => expect(result.current.termineProTag).not.toBeNull())
        expect(result.current.termineProTag!.get('2026-12-17')?.map(t => t.titel)).toEqual(['Aufmaß Max Mustermann'])
        expect(result.current.fehler).toBeNull()
        expect(result.current.hinweis).toBe(GEBURTSTAGE_FEHLER_TEXT)
    })
})
