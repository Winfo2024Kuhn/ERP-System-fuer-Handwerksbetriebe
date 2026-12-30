import 'fake-indexeddb/auto'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { WareneingangKachel } from './WareneingangKachel'
import { testServer } from './wareneingangTestServer'

const wartend = vi.hoisted(() => ({ fotos: [] as unknown[] }))
vi.mock('./fotoWarteschlange', () => ({ abonniereWartendeFotos: () => () => {}, wartendeFotos: () => wartend.fotos }))

let id = 300
beforeEach(() => localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: ++id, name: 'Max Mustermann' })))
afterEach(() => { cleanup(); wartend.fotos = []; vi.unstubAllGlobals(); localStorage.clear() })

const Ort = () => <output>{useLocation().pathname}</output>
const zeige = () => render(<MemoryRouter><WareneingangKachel /><Ort /></MemoryRouter>)

it('zeigt die Zahl der offenen Lieferungen und führt zum Wareneingang', async () => {
    testServer({ stand: { offen: 3 } })
    zeige()
    await userEvent.click(await screen.findByRole('button', { name: /Ware angekommen.*3 Lieferungen offen/ }))
    expect(screen.getByText('/wareneingang')).toBeInTheDocument()
})
it('schreibt die Einzahl aus und sagt, wenn nichts offen ist', async () => {
    testServer({ stand: { offen: 1 } })
    zeige()
    expect(await screen.findByText('1 Lieferung offen')).toBeInTheDocument()
    cleanup()
    localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: ++id }))
    testServer({ stand: { offen: 0 } })
    zeige()
    expect(await screen.findByText('Lieferschein scannen und Ware prüfen')).toBeInTheDocument()
})
it.each([{ erweitert: false }, { darfKontrollieren: false }])('fehlt bei %o', async stand => {
    const server = testServer({ stand })
    zeige()
    await waitFor(() => expect(server.aufrufe).toHaveLength(1))
    await new Promise(r => setTimeout(r, 10))
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
})
it('bleibt ohne Netz sichtbar, wenn der Stand schon einmal geladen war', async () => {
    const server = testServer()
    zeige()
    await screen.findByRole('button')
    await new Promise(r => setTimeout(r, 20))
    cleanup()
    server.netz = false
    zeige()
    expect(await screen.findByRole('button', { name: /Ware angekommen/ })).toBeInTheDocument()
})
it('verschweigt wartende und abgewiesene Fotos nicht, auch wenn die Kontrolle inzwischen aus ist', async () => {
    wartend.fotos = [{ status: 'wartet', ohneNetz: true }, { status: 'fehler' }, { status: 'fehler' }]
    testServer({ stand: { erweitert: false } })
    zeige()
    expect(await screen.findByRole('button', { name: '1 Foto wartet auf Netz' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '2 Fotos konnten nicht hochgeladen werden' }))
    expect(screen.getByText('/wareneingang')).toBeInTheDocument()
})
