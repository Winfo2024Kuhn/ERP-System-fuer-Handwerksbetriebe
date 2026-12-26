import { afterEach, describe, expect, it, vi } from 'vitest';
import {
    gestalteMitKi, htmlAusAufbau, ladeFirmenstandard, ladePersonSignatur, ladePersonVorschau, ladeSignaturBenutzer, ladeVorschau, pruefeHtml, SignaturFehler,
    speichereFirmenstandard, speicherePersonSignatur,
} from './signaturApi';
import { leereSignaturDaten } from './signaturDaten';
import { aufrufe, gesendeterBody, ohneEigene, stubbeSignaturApi } from './signaturTestdaten';

afterEach(() => vi.unstubAllGlobals());

describe('signaturApi', () => {
    it('liest den Firmenstandard defensiv und schickt die Version beim Speichern mit', async () => {
        const mock = stubbeSignaturApi({ admin: true });
        const standard = await ladeFirmenstandard();
        expect(standard.daten.firma).toBe('Mustermann Metallbau GmbH');
        const ergebnis = await speichereFirmenstandard({ daten: leereSignaturDaten(), handyAusMitarbeiter: true, festnetzAusMitarbeiter: false, version: 3 });
        expect(ergebnis.aktualisiert).toBe(4);
        expect(gesendeterBody(mock, '/api/email/signatures/firmenstandard')).toMatchObject({ handyAusMitarbeiter: true, version: 3 });
    });

    it('spricht für „meine“ und für andere Benutzer die passende Adresse an', async () => {
        const mock = stubbeSignaturApi({ admin: true });
        await ladePersonSignatur('meine');
        await speicherePersonSignatur(9, ohneEigene());
        await ladePersonVorschau(9, ohneEigene());
        expect(aufrufe(mock, '/api/email/signatures/meine', 'GET')).toHaveLength(1);
        expect(aufrufe(mock, '/api/email/signatures/benutzer/9', 'PUT')).toHaveLength(1);
        expect(aufrufe(mock, '/api/email/signatures/benutzer/9/vorschau', 'POST')).toHaveLength(1);
    });

    it('holt Benutzer seitenweise zu 25', async () => {
        const mock = stubbeSignaturApi({ admin: true });
        const seite = await ladeSignaturBenutzer(1);
        expect(seite.gesamt).toBeGreaterThan(0);
        expect(String(aufrufe(mock, '/api/email/signatures/benutzer')[0][0])).toContain('seite=1&groesse=25');
    });

    it('eigenes HTML und KI: Wege und Inhalte nach Vertrag', async () => {
        const mock = stubbeSignaturApi({ admin: true });
        expect(await pruefeHtml('<b>x</b>')).toEqual({ html: '<b>x</b>', hinweise: ['{{NAME}} fehlt: In der Signatur steht dann kein Name.'] });
        expect(await htmlAusAufbau(leereSignaturDaten())).toContain('{{NAME}}');
        await gestalteMitKi({ wunsch: 'Logo nach rechts', daten: leereSignaturDaten(), verlauf: [{ wunsch: 'a', antwort: 'b' }] });
        expect(gesendeterBody(mock, '/api/email/signatures/ki', 'POST')).toMatchObject({ wunsch: 'Logo nach rechts', verlauf: [{ wunsch: 'a', antwort: 'b' }] });
    });

    it('meldet Fehler mit Text des Servers und Status, 403 und Netzfehler verständlich', async () => {
        const antworte = (status: number, body: unknown) => vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(body), { status })));
        antworte(409, { message: 'Der Firmenstandard wurde inzwischen geändert.' });
        const fehler = await ladeFirmenstandard().catch((e: unknown) => e);
        expect(fehler).toBeInstanceOf(SignaturFehler);
        expect(fehler).toMatchObject({ status: 409, message: 'Der Firmenstandard wurde inzwischen geändert.' });
        antworte(403, {});
        await expect(ladeFirmenstandard()).rejects.toThrow('Dafür fehlt dir die Berechtigung.');
        antworte(500, {});
        await expect(ladeVorschau(leereSignaturDaten())).rejects.toThrow('Vorschau konnte nicht geladen werden.');
        vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('offline'); }));
        await expect(ladeFirmenstandard()).rejects.toThrow(/Keine Verbindung/);
    });
});
