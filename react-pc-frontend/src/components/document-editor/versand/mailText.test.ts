import { afterEach, describe, expect, it, vi } from 'vitest';
import { ladeMailText } from './mailText';

const kontext = {
    dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-2026-0001', betreff: 'Geländer', zahlbetragNetto: 3200,
    kontextDaten: { kundenName: 'Max Mustermann' }, leseDatum: () => '2026-12-01',
} as Parameters<typeof ladeMailText>[0];
const angaben = { dokumentId: 1, pdfDateiname: null, gueltigkeitTage: null, mitFreigabe: false };

/** Betrag, der an die Vorlage im Backend geht. */
async function betragBei(steuersatz: number): Promise<string> {
    const fetchMock = vi.fn().mockResolvedValue({ ok: true, json: () => Promise.resolve({ body: '<p>Hallo</p>' }) });
    vi.stubGlobal('fetch', fetchMock);
    expect(await ladeMailText(kontext, { ...angaben, steuersatz })).toBe('<p>Hallo</p>');
    return JSON.parse(fetchMock.mock.calls[0][1].body).betrag;
}

afterEach(() => vi.unstubAllGlobals());

describe('ladeMailText', () => {
    it('nennt den Betrag mit Umsatzsteuer', async () => {
        expect(await betragBei(0.19)).toBe('3.808,00 €');
    });

    it('nennt beim Kleinunternehmer den Betrag ohne Aufschlag', async () => {
        expect(await betragBei(0)).toBe('3.200,00 €');
    });
});

describe('ladeMailText – Hauptansprechpartner', () => {
    const HAUPT = { id: 1, anrede: 'FRAU', vorname: 'Erika', nachname: 'Musterfrau', email: 'erika@musterbau.example', hauptansprechpartner: true };
    const mitKunde = { ...kontext, kontextDaten: { kundenName: 'Musterbau GmbH', anrede: 'FIRMA', kundeId: 7, kundenEmails: ['info@musterbau.example'] } };

    async function anfrageBei(personen: unknown, ok = true) {
        const fetchMock = vi.fn().mockImplementation((url: string) => Promise.resolve(url === '/api/kunden/7/ansprechpartner'
            ? { ok, status: ok ? 200 : 500, json: () => Promise.resolve(personen) }
            : { ok: true, json: () => Promise.resolve({ body: '<p>Hallo</p>' }) }));
        vi.stubGlobal('fetch', fetchMock);
        expect(await ladeMailText(mitKunde, { ...angaben, steuersatz: 0.19 })).toBe('<p>Hallo</p>');
        return JSON.parse(fetchMock.mock.calls.find(([url]) => url === '/api/email/template')![1].body);
    }

    it('füllt Anrede, Name und Empfänger mit der Hauptperson', async () => {
        expect(await anfrageBei([HAUPT])).toMatchObject({ anrede: 'FRAU', ansprechpartner: 'Erika Musterfrau', recipient: 'erika@musterbau.example' });
    });

    it('nimmt ohne E-Mail der Hauptperson die Adresse des Kunden und ohne Anrede keine vom Kunden', async () => {
        expect(await anfrageBei([{ ...HAUPT, anrede: null, email: null }])).toMatchObject({ anrede: null, ansprechpartner: 'Erika Musterfrau', recipient: 'info@musterbau.example' });
    });

    it('nimmt ohne Hauptperson oder nach einem Fehler die Angaben des Dokuments', async () => {
        const erwartet = { anrede: 'FIRMA', ansprechpartner: '', recipient: 'info@musterbau.example' };
        expect(await anfrageBei([{ ...HAUPT, hauptansprechpartner: false }])).toMatchObject(erwartet);
        expect(await anfrageBei({}, false)).toMatchObject(erwartet);
    });
});
