/** Anfrage und Antwort von `POST /api/email/ki-antworten`. DSGVO: nur Dummy-Daten. */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { markiereStammtext } from '../stammtext';
import { baueAntwortAnfrage, holeAntwortVorschlaege, setzeAntwortEin } from './kiAntworten';

const SIGNATUR = '<div class="email-signature"><p>Max Mustermann</p></div>';
const ZITAT = '<div class="email-quote"><style>p{}</style><p>Wann kommen Sie?</p><p>Gruß<br>Erika Musterfrau</p></div>';
const MEHRZEILIG = '<div class="email-quote"><div>Wann kommen Sie?<div>Viele Grüße<div>Erika Musterfrau</div></div></div>'
    + '<table><tbody><tr><td>Musterweg 5</td><td>12345 Musterstadt</td></tr><tr><td>0931 123456</td></tr></tbody></table></div>';
/** Jede Angabe steht für sich, sonst erkennt das Backend Namen und Adressen nicht. */
const MEHRZEILIG_TEXT = 'Wann kommen Sie?\nViele Grüße\nErika Musterfrau\nMusterweg 5\n12345 Musterstadt\n0931 123456';
let fetchMock: ReturnType<typeof vi.fn>;
const antwort = (daten: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(daten), { status }));
beforeEach(() => { fetchMock = vi.fn(); vi.stubGlobal('fetch', fetchMock); });
afterEach(() => vi.unstubAllGlobals());

describe('baueAntwortAnfrage', () => {
    it('nimmt die zitierte Mail als Klartext und den getippten Text als Stichworte', () => {
        expect(baueAntwortAnfrage(`<p>Dienstag 8 Uhr</p><p>passt</p>${SIGNATUR}<br>${ZITAT}`, 'Re: Termin', { projektId: 5 }))
            .toEqual({ verlauf: 'Wann kommen Sie?\nGruß\nErika Musterfrau', stichworte: 'Dienstag 8 Uhr\npasst', betreff: 'Re: Termin', bezug: { projektId: 5 } });
    });
    it('trennt Zeilen und Zellen der zitierten Mail', () => {
        expect(baueAntwortAnfrage(`<p><br></p>${SIGNATUR}<br>${MEHRZEILIG}`, '', undefined).verlauf).toBe(MEHRZEILIG_TEXT);
    });
    it('lässt Leeres und Vorlagentext weg und kürzt den Betreff', () => {
        const anfrage = baueAntwortAnfrage(`${markiereStammtext('<p>Vorlage</p>')}${ZITAT}`, 'x'.repeat(600), undefined);
        expect(anfrage.stichworte).toBe('');
        expect(anfrage.betreff).toHaveLength(500);
        expect(anfrage).not.toHaveProperty('bezug');
    });
});

describe('holeAntwortVorschlaege', () => {
    const anfrage = { verlauf: 'Hallo', stichworte: ' ', betreff: '' };
    it('schickt leere Angaben als null und liefert höchstens drei brauchbare Vorschläge', async () => {
        fetchMock.mockReturnValue(antwort({ vorschlaege: [{ titel: 'A', body: '<p>a</p>' }, { titel: '', body: '<p>b</p>' }, { titel: 'C', body: ' ' },
            { titel: 'D', body: '<p>d</p>' }, { titel: 'E', body: '<p>e</p>' }] }));
        const signal = new AbortController().signal;
        expect(await holeAntwortVorschlaege(anfrage, signal)).toEqual({ status: 'ok', vorschlaege: [
            { titel: 'A', body: '<p>a</p>' }, { titel: 'Vorschlag 2', body: '<p>b</p>' }, { titel: 'D', body: '<p>d</p>' },
        ] });
        const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
        expect(url).toBe('/api/email/ki-antworten');
        expect(init.signal).toBe(signal);
        expect(JSON.parse(String(init.body))).toEqual({ verlauf: 'Hallo', stichworte: null, betreff: null });
    });
    it('gibt eine begründete Ablehnung weiter und wirft bei einem Fehler', async () => {
        fetchMock.mockReturnValueOnce(antwort({ message: 'Die Stichworte sind zu lang. Bitte kürzen.' }, 400));
        expect(await holeAntwortVorschlaege(anfrage)).toEqual({ status: 'abgelehnt', meldung: 'Die Stichworte sind zu lang. Bitte kürzen.' });
        fetchMock.mockReturnValueOnce(Promise.resolve(new Response(null, { status: 502 })));
        await expect(holeAntwortVorschlaege(anfrage)).rejects.toThrow('HTTP 502');
    });
});

describe('setzeAntwortEin', () => {
    it('ersetzt nur den eigenen Text, Signatur und Zitat bleiben', () => {
        const zitat = '<div class="email-quote">Alt</div>';
        expect(setzeAntwortEin(`<p>Dienstag</p>${SIGNATUR}<br>${zitat}`, '<p>Guten Tag,</p><p>gern.</p><script>x</script>'))
            .toBe(`<p>Guten Tag,</p><p>gern.</p>${SIGNATUR}<br>${zitat}`);
    });
    it('lässt Vorlagentext stehen', () => {
        const vorlage = markiereStammtext('<p>Vorlage</p>');
        expect(setzeAntwortEin(`${vorlage}<p>eins</p>${vorlage}<p>zwei</p>`, '<p>Neu.</p>')).toBe(`${vorlage}<p>Neu.</p>${vorlage}`);
        expect(setzeAntwortEin(vorlage, '<p>Neu.</p>')).toBe(`<p>Neu.</p>${vorlage}`);
    });
});
