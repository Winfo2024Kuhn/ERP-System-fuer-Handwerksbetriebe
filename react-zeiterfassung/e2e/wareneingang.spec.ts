import type { Page } from '@playwright/test'
import { expect, test } from './hilfen/test'
import { designPruefung } from './hilfen/design'
import { ohneBlattErkennung, seiteVonHandScannen, TESTKAMERA } from './hilfen/kamera'
import { meldungenSchliessen } from './hilfen/meldungen'

/*
 * Wareneingang in der Werkstatt (#628): Ware kommt an, Position für Position mit der Bestellung
 * vergleichen, Mangel mit Foto melden. Nur Dummy-Daten (Max Mustermann, Stahlhandel Muster).
 */

test.use({ permissions: ['camera'], launchOptions: { args: TESTKAMERA } })

type Position = Record<string, unknown> & { schluessel: string }
type Kontrolle = { id: number; am: string; von: string; ergebnis: string; reklamationId: number | null }
interface Eingabe { vorgangId: string; stand: string; positionen: { mangel: string | null }[] }

const position = (teil: Partial<Position> = {}): Position => ({
    schluessel: 'L1', bezeichnung: 'Rundrohr 42,4 x 2,6', artikelnummer: '100200', werkstoff: 'S235JR', abmessung: '42,4 x 2,6 x 6000', charge: null,
    einheit: 'Stk', bestellt: 4, bestelltEinheit: 'Stk', lautLieferschein: 4, schonGeliefert: null, hinweis: null, ...teil,
})
const LIEFERUNG = { id: 55, lieferantName: 'Stahlhandel Muster', nummer: 'LS-4711', datum: '2026-12-29', eingegangenAm: '2026-12-30T07:40:00', ausEmail: true }
const POSITIONEN = [position(), position({ schluessel: 'L2', bezeichnung: 'Flachstahl 40 x 5', abmessung: '40 x 5 x 3000', artikelnummer: '100310', bestellt: 10, lautLieferschein: 6, schonGeliefert: 2, hinweis: 'NOCH_OFFEN' })]
const KONTROLLE: Kontrolle = { id: 9, am: '2026-12-30T08:12:00', von: 'Max Mustermann', ergebnis: 'PASST', reklamationId: null }
/** 1 x 1 Pixel PNG. */
const FOTO = { name: 'rohr.png', mimeType: 'image/png', buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFBQIAX8jx0gAAAABJRU5ErkJggg==', 'base64') }

/** Nachgestellter Server mit Gedächtnis: dieselbe vorgangId ergibt dieselbe Antwort. */
async function vorbereiten(page: Page, anfang: { positionen?: Position[]; bestellung?: object | null; lieferungen?: (typeof LIEFERUNG)[] } = {}) {
    const server = {
        netz: true, antwortVerloren: false, kontrolle: null as Kontrolle | null, vorgang: null as string | null,
        wirdGelesen: false, gesendet: [] as Eingabe[], gespeichert: 0, fotos: [] as string[],
    }
    const lieferungen = anfang.lieferungen ?? [LIEFERUNG, { ...LIEFERUNG, id: 56, lieferantName: 'Schrauben Muster', nummer: 'S-88', ausEmail: false }]
    await page.addInitScript(() => {
        localStorage.setItem('zeiterfassung_token', 'test-token')
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 1, name: 'Max Mustermann', vorname: 'Max', nachname: 'Mustermann' }))
    })
    await ohneBlattErkennung(page)
    await page.route('**/api/**', route => {
        const anfrage = route.request()
        const url = new URL(anfrage.url())
        const pfad = url.pathname
        if (pfad.includes('/mein/profil')) return route.fulfill({ json: { id: 1, aktiv: true, vorname: 'Max', nachname: 'Mustermann' } })
        if (pfad === '/api/scans/rechte') return route.fulfill({ json: { darfScannen: true, arten: [{ typ: 'LIEFERSCHEIN', name: 'Lieferschein' }], darfAufteilen: false, nichtAngenommen: 0 } })
        if (pfad.startsWith('/api/scans')) return route.fulfill({ json: scanAntwort(anfrage.method(), pfad) })
        if (!pfad.startsWith('/api/wareneingang')) return route.fulfill({ json: [] })
        if (!server.netz) return route.abort('internetdisconnected')
        if (pfad.endsWith('/stand')) return route.fulfill({ json: { erweitert: true, darfKontrollieren: true, offen: server.kontrolle ? 1 : 2 } })
        if (pfad.endsWith('/lieferungen')) {
            const suche = (url.searchParams.get('suche') ?? '').toLowerCase()
            const seite = Number(url.searchParams.get('page'))
            const alle = lieferungen.filter(l => !(l.id === 55 && server.kontrolle) && `${l.lieferantName} ${l.nummer}`.toLowerCase().includes(suche))
            return route.fulfill({ json: { eintraege: alle.slice(seite * 25, seite * 25 + 25), gesamt: alle.length, seite, seitenGroesse: 25 } })
        }
        if (pfad.endsWith('/fotos')) {
            server.fotos.push(anfrage.postData() ?? '')
            return route.fulfill({ status: 201, json: { id: server.fotos.length } })
        }
        if (pfad.includes('/kontrollen/vorgang/')) {
            if (!server.kontrolle || !pfad.endsWith(`/${server.vorgang}`)) return route.fulfill({ status: 404, json: { message: 'Diese Kontrolle gibt es nicht.' } })
            return route.fulfill({ json: { kontrolle: server.kontrolle, positionen: server.gesendet[0].positionen.map((_, i) => ({ eingabeIndex: i, id: 500 + i })) } })
        }
        if (!pfad.endsWith('/kontrolle')) {
            return route.fulfill({ json: {
                lieferung: LIEFERUNG, bestellung: anfang.bestellung === undefined ? { nummer: 'AB-900', datum: '2026-12-10' } : anfang.bestellung,
                positionen: server.wirdGelesen ? [] : anfang.positionen ?? POSITIONEN, positionenWerdenGelesen: server.wirdGelesen, stand: 'S1', kontrolle: server.kontrolle,
            } })
        }
        const eingabe = anfrage.postDataJSON() as Eingabe
        server.gesendet.push(eingabe)
        if (server.kontrolle && server.vorgang !== eingabe.vorgangId) return route.fulfill({ status: 409, json: { code: 'SCHON_KONTROLLIERT', message: 'Diese Lieferung wurde schon kontrolliert.' } })
        if (!server.kontrolle) {
            const mangel = eingabe.positionen.some(p => p.mangel)
            server.kontrolle = { ...KONTROLLE, ergebnis: mangel ? 'MANGEL' : 'PASST', reklamationId: mangel ? 12 : null }
            server.vorgang = eingabe.vorgangId
            server.gespeichert++
        }
        if (server.antwortVerloren) {
            server.antwortVerloren = false
            return route.abort('connectionreset')
        }
        return route.fulfill({ status: 201, json: { kontrolle: server.kontrolle, positionen: eingabe.positionen.map((_, i) => ({ eingabeIndex: i, id: 500 + i })) } })
    })
    return server
}

const SCAN = {
    id: 101, stand: 'WIRD_GELESEN', uploadDatum: '2026-12-30T08:00:00', art: null, artName: null, nummer: null, datum: null, lieferantId: null, lieferantName: null,
    gelesenerLieferant: null, lieferantVorschlaege: [], betragBrutto: null, aufteilung: 'VOLLSTAENDIG', meldung: null, nachtraeglichErlaubt: false,
    positionenGelesen: true, aenderbar: true, hatVorschau: false, lieferungId: null, version: 0,
}
/** Beim ersten Nachfragen hat die KI den Lieferschein gelesen. */
function scanAntwort(art: string, pfad: string) {
    if (art === 'POST') return SCAN
    if (pfad === '/api/scans') return { eintraege: [], hatMehr: false }
    return { ...SCAN, stand: 'FERTIG', art: 'LIEFERSCHEIN', artName: 'Lieferschein', nummer: 'LS-4711', datum: '2026-12-29', lieferantId: 3, lieferantName: 'Stahlhandel Muster', lieferungId: 55 }
}

const annehmen = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const sheet = (page: Page) => page.getByRole('dialog')

async function meldeBeschaedigt(page: Page) {
    await page.getByRole('button', { name: /Rundrohr/ }).tap()
    await sheet(page).getByText('Beschädigt', { exact: true }).tap()
    await expect(sheet(page).getByRole('radio', { name: 'Beschädigt' })).toBeChecked()
    await sheet(page).getByLabel('Foto aufnehmen', { exact: true }).setInputFiles(FOTO)
    await expect(sheet(page).getByRole('img', { name: 'Foto 1' })).toBeVisible()
    await sheet(page).getByRole('textbox', { name: 'Bemerkung' }).fill('1 Rohr verbogen')
}

test('Lieferschein scannen und gleich kontrollieren: alles passt', async ({ page }, info) => {
    const server = await vorbereiten(page)
    await page.goto('')
    const kachel = page.getByRole('button', { name: /Ware angekommen/ })
    await expect(kachel).toContainText('2 Lieferungen offen')
    await kachel.scrollIntoViewIfNeeded()
    await designPruefung(page, info, 'wareneingang-startseite')
    await kachel.tap()
    await page.getByRole('button', { name: 'Lieferschein scannen' }).tap()
    await seiteVonHandScannen(page, 1)
    await page.getByRole('button', { name: 'Speichern (1)' }).tap()

    const kontrollieren = page.getByRole('button', { name: 'Ware kontrollieren' })
    await expect(kontrollieren).toBeVisible({ timeout: 15_000 })
    await designPruefung(page, info, 'wareneingang-scan-fertig')
    await kontrollieren.tap()
    await expect(page.getByRole('button', { name: /Rundrohr/ })).toContainText('Angekommen')
    await designPruefung(page, info, 'wareneingang-kontrolle', { primaerAktion: annehmen(page, 'Alles passt laut Bestellung') })
    await annehmen(page, 'Alles passt laut Bestellung').tap()

    await expect(page.getByRole('heading', { name: 'Alles passt' })).toBeVisible()
    expect(server.gesendet).toEqual([{ vorgangId: expect.any(String), stand: 'S1', positionen: [] }])
    await meldungenSchliessen(page)
    await designPruefung(page, info, 'wareneingang-ergebnis-passt')
})

test('Lieferung aus der Liste, ein Rohr verbogen: Foto, Reklamation', async ({ page }, info) => {
    const server = await vorbereiten(page)
    await page.goto('wareneingang')
    await expect(page.getByText('2 von 2 Lieferungen')).toBeVisible()
    await designPruefung(page, info, 'wareneingang-liste', { primaerAktion: page.getByRole('button', { name: 'Lieferschein scannen' }) })
    await page.getByRole('textbox', { name: 'Lieferung suchen' }).fill('stahl')
    await expect(page.getByText('1 von 1 Lieferungen')).toBeVisible()
    await page.getByRole('button', { name: /Stahlhandel Muster/ }).tap()

    await meldeBeschaedigt(page)
    await designPruefung(page, info, 'wareneingang-sheet', { primaerAktion: annehmen(page, 'Übernehmen') })
    await annehmen(page, 'Übernehmen').tap()
    await expect(sheet(page)).toBeHidden()
    const knopf = annehmen(page, 'Ware annehmen (1 Mangel)')
    await designPruefung(page, info, 'wareneingang-mangel', { primaerAktion: knopf })
    await knopf.tap()

    await expect(page.getByRole('heading', { name: 'Mangel gemeldet' })).toBeVisible()
    await expect.poll(() => server.fotos.length).toBe(1)
    expect(server.fotos[0]).toContain('name="positionId"\r\n\r\n500')
    expect(server.gesendet[0].positionen).toEqual([expect.objectContaining({ schluessel: 'L1', angekommen: 4, mangel: 'BESCHAEDIGT', bemerkung: '1 Rohr verbogen' })])
    await meldungenSchliessen(page)
    await designPruefung(page, info, 'wareneingang-ergebnis-mangel')
    await expect(page.getByRole('button', { name: 'Reklamation ansehen' })).toBeVisible()
})

test('Schon kontrolliert (409): Satz und wer es war', async ({ page }, info) => {
    const server = await vorbereiten(page)
    await page.goto('wareneingang/55')
    await expect(page.getByRole('button', { name: /Rundrohr/ })).toBeVisible()
    server.kontrolle = { ...KONTROLLE, von: 'Erika Mustermann' }
    server.vorgang = 'fremd'
    await annehmen(page, 'Alles passt laut Bestellung').tap()
    await expect(page.getByText('Diese Lieferung wurde schon kontrolliert.')).toBeVisible()
    await expect(page.getByText(/Kontrolliert von Erika Mustermann/)).toBeVisible()
    await designPruefung(page, info, 'wareneingang-schon-kontrolliert')
})

test('Netz weg nach dem Speichern: Eingaben bleiben, dieselbe vorgangId, keine zweite Kontrolle', async ({ page }, info) => {
    const server = await vorbereiten(page)
    await page.goto('wareneingang/55')
    await meldeBeschaedigt(page)
    await annehmen(page, 'Übernehmen').tap()
    await expect(sheet(page)).toBeHidden()
    server.antwortVerloren = true
    await annehmen(page, 'Ware annehmen (1 Mangel)').tap()
    await expect(page.getByText(/Deine Eingaben sind auf dem Handy gespeichert/)).toBeVisible()
    await expect(page.getByRole('button', { name: /Rundrohr/ })).toContainText('1 Rohr verbogen')
    await designPruefung(page, info, 'wareneingang-ohne-netz', { primaerAktion: annehmen(page, 'Ware annehmen (1 Mangel)') })
    await annehmen(page, 'Ware annehmen (1 Mangel)').tap()

    await expect(page.getByRole('heading', { name: 'Mangel gemeldet' })).toBeVisible()
    expect(new Set(server.gesendet.map(e => e.vorgangId)).size).toBe(1)
    expect(server.gesendet).toHaveLength(2)
    expect(server.gespeichert).toBe(1)
    await expect.poll(() => server.fotos.length).toBe(1)
})

const LANG = 'Rundrohrgeländerpfostenverbindungsstück mit Bodenplatte 120 x 120 x 10 mm, geschliffen Korn 240, für Handlauf 42,4 x 2,6 mm, Zeichnung 2026-117-B'
test('80 Positionen mit langen Namen: Abweichungen oben, Knopf immer da', async ({ page }, info) => {
    await vorbereiten(page, { positionen: [
        position({ schluessel: 'B1', bezeichnung: LANG, bestellt: 1234567.89, lautLieferschein: null, hinweis: 'FEHLT_AUF_LIEFERSCHEIN', artikelnummer: 'ART-0000-1234567890-LANG' }),
        position({ schluessel: 'L2', bezeichnung: 'Trapezblech T35, RAL 9007', bestellt: 24, bestelltEinheit: 'm²', lautLieferschein: 6, einheit: 'Tafeln', hinweis: 'EINHEIT_PRUEFEN' }),
        ...Array.from({ length: 78 }, (_, i) => position({ schluessel: `L${i + 10}`, bezeichnung: `Sechskantschraube M${i + 4} verzinkt` })),
    ] })
    await page.goto('wareneingang/55')
    await expect(page.getByRole('region', { name: 'Bitte genau ansehen' }).getByRole('button')).toHaveCount(2)
    await designPruefung(page, info, 'wareneingang-80-positionen', { primaerAktion: annehmen(page, 'Alles passt laut Bestellung') })
    await page.getByRole('button', { name: /Rundrohrgeländer/ }).tap()
    await expect(annehmen(page, 'Übernehmen')).toBeVisible()
    await designPruefung(page, info, 'wareneingang-sheet-langer-name', { primaerAktion: annehmen(page, 'Übernehmen') })
})

test('Keine Positionen gelesen: selbst eintragen oder ohne Kontrolle zurück', async ({ page }, info) => {
    const server = await vorbereiten(page, { positionen: [], bestellung: null })
    await page.goto('wareneingang/55')
    await expect(page.getByText('Auf dem Lieferschein waren keine Positionen zu lesen.')).toBeVisible()
    await expect(annehmen(page, 'Ohne Kontrolle zurück')).toBeVisible()
    await designPruefung(page, info, 'wareneingang-nichts-gelesen')
    await annehmen(page, 'Position hinzufügen').tap()
    await sheet(page).getByRole('textbox', { name: 'Bezeichnung' }).fill('Rundrohr 42,4 x 2,6')
    await sheet(page).getByRole('textbox', { name: 'Angekommen' }).fill('4')
    await designPruefung(page, info, 'wareneingang-position-hinzufuegen', { primaerAktion: annehmen(page, 'Übernehmen') })
    await annehmen(page, 'Übernehmen').tap()
    await expect(sheet(page)).toBeHidden()
    await annehmen(page, 'Alles passt laut Lieferschein').tap()
    await expect(page.getByRole('heading', { name: 'Alles passt' })).toBeVisible()
    expect(server.gesendet[0].positionen).toHaveLength(1)
})

test('Positionen werden noch gelesen: „Alles passt“ gesperrt, danach von selbst da', async ({ page }, info) => {
    const server = await vorbereiten(page)
    server.wirdGelesen = true
    await page.goto('wareneingang/55')
    await expect(page.getByText('Die Positionen werden noch gelesen.')).toBeVisible()
    await expect(annehmen(page, 'Alles passt laut Bestellung')).toBeDisabled()
    await designPruefung(page, info, 'wareneingang-wird-gelesen')
    server.wirdGelesen = false
    await expect(page.getByRole('button', { name: /Rundrohr/ })).toBeVisible({ timeout: 15_000 })
    await expect(annehmen(page, 'Alles passt laut Bestellung')).toBeEnabled()
})

test('Info-Knopf erklärt, was im Hintergrund passiert', async ({ page }, info) => {
    await vorbereiten(page)
    await page.goto('wareneingang/55')
    await expect(page.getByRole('button', { name: /Rundrohr/ })).toBeVisible()
    await page.getByRole('button', { name: 'Mehr zu: Ware kontrollieren' }).tap()
    await expect(sheet(page)).toContainText('An den Lieferanten geht nichts von selbst raus.')
    await designPruefung(page, info, 'wareneingang-info')
})
