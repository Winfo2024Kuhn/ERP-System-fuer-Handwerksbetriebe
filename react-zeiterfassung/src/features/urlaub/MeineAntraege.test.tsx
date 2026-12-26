import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ConfirmProvider } from '../../components/ui/confirm-dialog'
import { ToastProvider } from '../../components/ui/toast'
import { MeineAntraege } from './MeineAntraege'
import type { MeinAntrag } from './meineAntraegeApi'

const antrag = (rest: Partial<MeinAntrag> = {}): MeinAntrag => ({
    id: 1, typ: 'URLAUB', von: '2026-08-03', bis: '2026-08-14', status: 'OFFEN', bemerkung: null, rueckzug: 'SOFORT', ...rest,
})
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

/** Server mit Filter und Seiten zu zwei Einträgen. */
function stubbe(start: MeinAntrag[], optionen: { fehler?: { status: number; message: string }; ohneNetz?: () => boolean } = {}) {
    let antraege = start
    const aufrufe: string[] = []
    vi.stubGlobal('fetch', vi.fn(async (input: string, init?: RequestInit) => {
        aufrufe.push(`${init?.method ?? 'GET'} ${input}`)
        if (optionen.ohneNetz?.()) throw new TypeError('Failed to fetch')
        const url = new URL(input, 'http://test')
        if (init?.method === 'POST') {
            if (optionen.fehler) return json({ message: optionen.fehler.message }, optionen.fehler.status)
            const id = Number(url.pathname.split('/').at(-2))
            antraege = antraege.map(a => a.id !== id ? a : a.rueckzug === 'SOFORT' ? { ...a, status: 'STORNIERT', rueckzug: null } : { ...a, rueckzug: 'BEANTRAGT' })
            return json(antraege.find(a => a.id === id))
        }
        const status = url.searchParams.get('status')
        const seite = Number(url.searchParams.get('seite'))
        const passend = antraege.filter(a => !status || a.status === status)
        return json({ eintraege: passend.slice(seite * 2, seite * 2 + 2), gesamt: passend.length, seite, seitenGroesse: 2 })
    }))
    return aufrufe
}
const zeige = (onGeaendert = vi.fn()) => {
    render(<ToastProvider><ConfirmProvider><MeineAntraege onGeaendert={onGeaendert} /></ConfirmProvider></ToastProvider>)
    return onGeaendert
}
const POST = 'POST /api/mein-urlaub/antraege/1/zurueckziehen'

describe('Meine Anträge am Handy', () => {
    afterEach(() => vi.unstubAllGlobals())
    const user = userEvent.setup()

    it('offener Antrag: nach Rückfrage sofort zurückgezogen', async () => {
        const aufrufe = stubbe([antrag()])
        const onGeaendert = zeige()
        await user.click(await screen.findByRole('button', { name: 'Zurückziehen' }))
        const dialog = await screen.findByRole('dialog')
        expect(dialog).toHaveTextContent('Antrag zurückziehen?')
        expect(dialog).toHaveTextContent('Deinen Urlaubsantrag vom 03.08.2026 bis 14.08.2026 zurückziehen? Du kannst danach jederzeit neu beantragen.')
        await user.click(within(dialog).getByRole('button', { name: 'Zurückziehen' }))
        expect(await screen.findByText('Antrag zurückgezogen.')).toBeInTheDocument()
        expect(aufrufe).toContain(POST)
        expect(within(screen.getByRole('listitem')).getByText('Storniert')).toBeInTheDocument()
        expect(onGeaendert).toHaveBeenCalledTimes(1)
    })

    it('genehmigter Antrag: Zurückziehen nur beantragt, er bleibt genehmigt', async () => {
        stubbe([antrag({ status: 'GENEHMIGT', rueckzug: 'MIT_GENEHMIGUNG' })])
        zeige()
        await user.click(await screen.findByRole('button', { name: 'Zurückziehen beantragen' }))
        const dialog = await screen.findByRole('dialog')
        expect(dialog).toHaveTextContent('Zurückziehen beantragen?')
        expect(dialog).toHaveTextContent('Dein Urlaub vom 03.08.2026 bis 14.08.2026 bleibt bestehen, bis ein Admin zustimmt.')
        await user.click(within(dialog).getByRole('button', { name: 'Zurückziehen beantragen' }))
        const zeile = screen.getByRole('listitem')
        expect(await within(zeile).findByText('Zurückziehen beantragt')).toBeInTheDocument()
        expect(within(zeile).getByText('Genehmigt')).toBeInTheDocument()
        expect(within(zeile).queryByRole('button')).not.toBeInTheDocument()
        expect(screen.getByText('Zurückziehen beantragt. Ein Admin entscheidet darüber.')).toBeInTheDocument()
    })

    it('filtert auf dem Server, beginnt wieder vorn und sagt je Stand, wenn nichts da ist', async () => {
        const aufrufe = stubbe([antrag(), antrag({ id: 2 }), antrag({ id: 3, typ: 'ZEITAUSGLEICH', von: '2026-05-04', bis: '2026-05-04' })])
        zeige()
        await user.click(await screen.findByRole('button', { name: 'Mehr laden' }))
        expect(await screen.findByText('04.05.2026')).toBeInTheDocument()
        expect(screen.getAllByRole('listitem')).toHaveLength(3)
        expect(screen.queryByRole('button', { name: 'Mehr laden' })).not.toBeInTheDocument()

        await user.click(screen.getByRole('button', { name: 'Abgelehnt' }))
        expect(await screen.findByText('Kein Antrag wurde abgelehnt.')).toBeInTheDocument()
        expect(screen.getByRole('button', { name: 'Abgelehnt' })).toHaveAttribute('aria-pressed', 'true')
        expect(aufrufe.at(-1)).toBe('GET /api/mein-urlaub/antraege?status=ABGELEHNT&seite=0&groesse=20')
    })

    it('zurückgezogen verschwindet unter „Offen“', async () => {
        stubbe([antrag()])
        zeige()
        await user.click(await screen.findByRole('button', { name: 'Offen' }))
        await user.click(await screen.findByRole('button', { name: 'Zurückziehen' }))
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Zurückziehen' }))
        expect(await screen.findByText('Du hast keinen offenen Antrag.')).toBeInTheDocument()
    })

    it('lehnt der Server ab, steht seine Meldung da und der aktuelle Stand wird geholt', async () => {
        const aufrufe = stubbe([antrag()], { fehler: { status: 400, message: 'Dieser Antrag ist bereits storniert.' } })
        zeige()
        await user.click(await screen.findByRole('button', { name: 'Zurückziehen' }))
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Zurückziehen' }))
        expect(await screen.findByText('Dieser Antrag ist bereits storniert.')).toBeInTheDocument()
        await waitFor(() => expect(aufrufe.filter(a => a.startsWith('GET'))).toHaveLength(2))
    })

    it('ohne Netz: sagt, dass Zurückziehen eine Verbindung braucht, geladene Anträge bleiben stehen', async () => {
        let ohneNetz = false
        stubbe([antrag()], { ohneNetz: () => ohneNetz })
        zeige()
        const knopf = await screen.findByRole('button', { name: 'Zurückziehen' })
        ohneNetz = true
        await user.click(knopf)
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Zurückziehen' }))
        expect(await screen.findByText('Zurückziehen braucht Verbindung. Versuch es noch einmal, sobald du wieder Netz hast.')).toBeInTheDocument()
        expect(screen.getByRole('button', { name: 'Zurückziehen' })).toBeEnabled()
        expect(screen.getByText('03.08.2026 bis 14.08.2026')).toBeInTheDocument()
    })

    it('ohne Netz beim Öffnen: kein „noch keinen Antrag“, sondern Hinweis mit „Erneut versuchen“', async () => {
        let ohneNetz = true
        stubbe([antrag()], { ohneNetz: () => ohneNetz })
        zeige()
        const nochmal = await screen.findByRole('button', { name: 'Erneut versuchen' })
        expect(screen.queryByText('Du hast noch keinen Antrag gestellt.')).not.toBeInTheDocument()
        ohneNetz = false
        await user.click(nochmal)
        expect(await screen.findByText('03.08.2026 bis 14.08.2026')).toBeInTheDocument()
    })

    it('erklärt am Info-Knopf, wann ein Admin zustimmen muss', async () => {
        stubbe([antrag()])
        zeige()
        await user.click(await screen.findByRole('button', { name: 'Mehr zu: Zurückziehen' }))
        expect(await screen.findByRole('dialog')).toHaveTextContent('Solange der Antrag offen ist, kannst du ihn selbst zurückziehen. Ist er genehmigt, muss ein Admin zustimmen.')
    })
})
