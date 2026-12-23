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
