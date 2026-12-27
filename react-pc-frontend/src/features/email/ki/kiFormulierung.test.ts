/**
 * „Text verbessern“: Was geht an die KI, was bleibt stehen, was passiert bei Fehlern.
 * DSGVO: nur Dummy-Daten.
 */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { signaturAlsEditorHtml } from '../mailEditorHtml';
import { markiereStammtext } from '../stammtext';
import { formuliereMitKi, KEIN_VERLAUF_MELDUNG, meldungZu } from './kiFormulierung';

const BOESE = '<img src="x" onerror="alert(1)"><script>alert(2)</script>';
const SIGNATUR = '<div class="email-signature"><p>Max Mustermann</p></div>';
const GENERATOR_SIGNATUR = '<table><tbody><tr><td>'
    + '<img src="https://cdn.example.com/tools/email-signature-generator/icons/phone-icon-dark.png" alt="Telefon">'
    + ' 0123 456789</td></tr><tr><td>Max Mustermann</td></tr></tbody></table>';

const MEHRZEILIG = '<div class="email-quote"><div>Wann kommen Sie?<div>Viele Grüße<div>Erika Musterfrau</div></div></div>'
    + '<table><tbody><tr><td>Musterweg 5</td><td>12345 Musterstadt</td></tr><tr><td>0931 123456</td></tr></tbody></table></div>';
/** Jede Angabe steht für sich, sonst erkennt das Backend Namen und Adressen nicht. */
const MEHRZEILIG_TEXT = 'Wann kommen Sie?\nViele Grüße\nErika Musterfrau\nMusterweg 5\n12345 Musterstadt\n0931 123456';

let fetchMock: ReturnType<typeof vi.fn>;
const antwort = (daten: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(daten), { status }));
const gesendet = () => JSON.parse(String((fetchMock.mock.calls[0][1] as RequestInit).body));

beforeEach(() => { fetchMock = vi.fn(); vi.stubGlobal('fetch', fetchMock); });
afterEach(() => vi.unstubAllGlobals());

describe('formuliereMitKi', () => {
    it('meldet fehlenden eigenen Text, ohne die KI zu fragen', async () => {
        expect(await formuliereMitKi(SIGNATUR)).toEqual({ status: 'kein-text', nurVorlage: false });
        expect(await formuliereMitKi(`<p><br></p><p>&nbsp;</p>${SIGNATUR}`)).toEqual({ status: 'kein-text', nurVorlage: false });
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('schickt den eigenen Text als HTML mit Kontext, setzt Vorschlag, Signatur und Zitat zusammen', async () => {
        fetchMock.mockReturnValue(antwort({ body: '<p>Guten Tag,</p><p>wir bitten um ein Angebot.</p>' }));
        const ergebnis = await formuliereMitKi(
            `<p>hallo</p><p><b>angebot</b> bitte</p>${SIGNATUR}<div class="email-quote">Alte Nachricht</div>`,
            { bezug: { projektId: 5 } },
        );

        const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
        expect(url).toBe('/api/email/beautify');
        expect(JSON.parse(String(init.body))).toEqual({ body: '<p>hallo</p><p><b>angebot</b> bitte</p>', context: 'Alte Nachricht', bezug: { projektId: 5 } });
        expect(ergebnis).toEqual({
            status: 'ok',
            html: `<p>Guten Tag,</p><p>wir bitten um ein Angebot.</p>${SIGNATUR}<br><div class="email-quote">Alte Nachricht</div>`,
        });
    });

    it('schickt ohne Zitat keinen Kontext und nimmt ohne Signatur im Editor die Ersatz-Signatur', async () => {
        fetchMock.mockReturnValue(antwort({ body: '<p>Neu.</p>' }));
        const ergebnis = await formuliereMitKi('<p>alt</p>', { ersatzSignaturHtml: SIGNATUR });
        expect(gesendet()).toEqual({ body: '<p>alt</p>', context: null });
        expect(ergebnis).toEqual({ status: 'ok', html: `<p>Neu.</p>${SIGNATUR}` });
    });

    it('hängt bei einer Generator-Signatur genau eine Signatur an und schickt sie nicht an die KI', async () => {
        fetchMock.mockReturnValue(antwort({ body: '<p>Guten Tag Herr Mustermann,</p><p>vielen Dank.</p>' }));
        const signatur = signaturAlsEditorHtml(GENERATOR_SIGNATUR);
        const editor = `<p>hallo herr mustermann danke</p>${signatur}<br><div class="email-quote">Alte Nachricht</div>`;

        const ergebnis = await formuliereMitKi(editor, { ersatzSignaturHtml: signatur, stil: 'FOERMLICH' });

        expect(gesendet().body).toBe('<p>hallo herr mustermann danke</p>');
        expect(ergebnis.status).toBe('ok');
        const html = ergebnis.status === 'ok' ? ergebnis.html : '';
        const dom = new DOMParser().parseFromString(html, 'text/html');
        expect(dom.querySelectorAll('.email-signature')).toHaveLength(1);
        expect(dom.querySelectorAll('img[alt="Telefon"]')).toHaveLength(1);
    });

    it('uebernimmt HTML-Vorschlaege nur bereinigt', async () => {
        fetchMock.mockReturnValue(antwort({ body: `<p>Fertig.</p>${BOESE}` }));
        const ergebnis = await formuliereMitKi('<p>alt</p>');
        expect(ergebnis).toEqual({ status: 'ok', html: '<p>Fertig.</p><img src="x">' });
    });

    it('behält Formatierung der Antwort und die Tabelle, die nie an die KI geht', async () => {
        const tabelle = '<table><tbody><tr><td style="border:1px solid #cbd5e1">Träger</td></tr></tbody></table>';
        fetchMock.mockReturnValue(antwort({ body: '<p>Bitte <strong>bis Freitag</strong>, Preis &lt; 100 €.</p><div data-fest="1"></div>' }));
        const ergebnis = await formuliereMitKi(`<p>bitte bis freitag</p>${tabelle}`);
        expect(gesendet().body).toBe('<p>bitte bis freitag</p><div data-fest="1"></div>');
        expect(ergebnis).toEqual({ status: 'ok', html: `<p>Bitte <strong>bis Freitag</strong>, Preis &lt; 100 €.</p>${tabelle}` });
    });

    it('meldet einen leeren Vorschlag', async () => {
        fetchMock.mockReturnValue(antwort({ body: '   ' }));
        expect(await formuliereMitKi('<p>alt</p>')).toEqual({ status: 'kein-vorschlag' });
    });

    it('wirft bei einem Fehler der KI', async () => {
        fetchMock.mockReturnValue(antwort({}, 502));
        await expect(formuliereMitKi('<p>alt</p>')).rejects.toThrow('HTTP 502');
    });

    it('schickt den gewaehlten Stil mit, ohne Stil bleibt das Feld weg', async () => {
        fetchMock.mockImplementation(() => antwort({ body: 'Neu.' }));
        await formuliereMitKi('<p>alt</p>', { stil: 'LOCKER' });
        expect(gesendet())
            .toEqual({ body: '<p>alt</p>', context: null, stil: 'LOCKER' });
        await formuliereMitKi('<p>alt</p>');
        expect(JSON.parse(String((fetchMock.mock.calls[1][1] as RequestInit).body))).not.toHaveProperty('stil');
    });

    it('schickt bei VERLAUF nur die zitierte Mail als Kontext', async () => {
        fetchMock.mockReturnValue(antwort({ body: 'Passt, bis Donnerstag.' }));
        await formuliereMitKi('<p>ja passt</p><div class="email-quote">Hi, passt Donnerstag?</div>',
            { stil: 'VERLAUF' });
        expect(gesendet())
            .toEqual({ body: '<p>ja passt</p>', context: 'Hi, passt Donnerstag?', stil: 'VERLAUF' });
    });

    it.each([undefined, 'VERLAUF'] as const)('trennt Zeilen und Zellen der zitierten Mail (Stil %s)', async (stil) => {
        fetchMock.mockReturnValue(antwort({ body: '<p>Neu.</p>' }));
        await formuliereMitKi(`<p>alt</p>${SIGNATUR}<br>${MEHRZEILIG}`, { stil });
        expect(gesendet().context).toBe(MEHRZEILIG_TEXT);
    });

    it('fragt bei VERLAUF ohne Zitat gar nicht erst, auch nicht bei leerem Zitat', async () => {
        expect(await formuliereMitKi('<p>alt</p><div class="email-quote">  </div>', { stil: 'VERLAUF' }))
            .toEqual({ status: 'abgelehnt', meldung: KEIN_VERLAUF_MELDUNG });
        expect(KEIN_VERLAUF_MELDUNG).toBe('Kein Mail-Verlauf vorhanden. Bitte einen anderen Stil wählen.');
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('gibt die Meldung einer begruendeten Ablehnung weiter', async () => {
        fetchMock.mockReturnValue(antwort({ message: 'Unbekannter Schreibstil.' }, 400));
        expect(await formuliereMitKi('<p>alt</p>', { stil: 'FOERMLICH' }))
            .toEqual({ status: 'abgelehnt', meldung: 'Unbekannter Schreibstil.' });
    });

    it('wirft bei 400 ohne brauchbare Meldung', async () => {
        fetchMock.mockReturnValue(antwort({ message: '  ' }, 400));
        await expect(formuliereMitKi('<p>alt</p>')).rejects.toThrow('HTTP 400');
        fetchMock.mockReturnValue(Promise.resolve(new Response('kein json', { status: 400 })));
        await expect(formuliereMitKi('<p>alt</p>')).rejects.toThrow('HTTP 400');
    });

    it('schickt Text aus der Vorlage nie mit und lässt ihn zeichengleich stehen', async () => {
        fetchMock.mockReturnValue(antwort({ body: '<div data-fest="1"></div><p>Wir kommen am Dienstag.</p><div data-fest="2"></div>' }));
        const oben = markiereStammtext('<p>Sehr geehrter Herr Mustermann,</p><p>im Anhang das Angebot.</p>');
        const unten = markiereStammtext('<p><strong>Bauvorhaben:</strong> <span style="color:#C00000">Balkon</span></p>');
        const ergebnis = await formuliereMitKi(`${oben}<p>komen dienstag</p>${unten}${SIGNATUR}`);
        expect(gesendet().body).toBe('<div data-fest="1"></div><p>komen dienstag</p><div data-fest="2"></div>');
        expect(ergebnis).toEqual({ status: 'ok', html: `${oben}<p>Wir kommen am Dienstag.</p>${unten}${SIGNATUR}` });
    });

    it('fragt nicht, wenn nur Text aus der Vorlage da ist', async () => {
        expect(await formuliereMitKi(markiereStammtext('<p>Im Anhang das Angebot.</p>'))).toEqual({ status: 'kein-text', nurVorlage: true });
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('verwirft eine Antwort mit falschen Plätzen', async () => {
        fetchMock.mockReturnValue(antwort({ body: '<p>Neu.</p>' }));
        expect(await formuliereMitKi(`${markiereStammtext('<p>Vorlage</p>')}<p>eigen</p>`)).toEqual({ status: 'kein-vorschlag' });
    });

    it('nennt, was die KI weggelassen hat', async () => {
        fetchMock.mockReturnValue(antwort({ body: '', fehlendePunkte: ['Dienstag 8 Uhr', '<b>300 €</b>', 7] }));
        const ergebnis = await formuliereMitKi('<p>alt</p>');
        expect(ergebnis).toEqual({ status: 'unvollstaendig', punkte: ['Dienstag 8 Uhr', '<b>300 €</b>'] });
    });
});

describe('meldungZu', () => {
    it('sagt zu jedem Ergebnis ohne neuen Text, was los ist', () => {
        expect(meldungZu({ status: 'kein-text', nurVorlage: true }))
            .toBe('Schreib erst etwas Eigenes dazu. Den Text aus der Vorlage ändert die KI nicht.');
        expect(meldungZu({ status: 'kein-text', nurVorlage: false })).toBe('Schreib erst deinen Text. Dann kann die KI ihn verbessern.');
        expect(meldungZu({ status: 'kein-vorschlag' })).toBe('Die KI hat keinen brauchbaren Vorschlag geliefert. Dein Text bleibt, wie er ist.');
        expect(meldungZu({ status: 'abgelehnt', meldung: 'Nein.' })).toBe('Nein.');
        expect(meldungZu({ status: 'unvollstaendig', punkte: ['Dienstag 8 Uhr', '300 €'] }))
            .toBe('Die KI hat etwas weggelassen. Dein Text bleibt, wie er ist. Es fehlte: „Dienstag 8 Uhr“, „300 €“');
    });
});
