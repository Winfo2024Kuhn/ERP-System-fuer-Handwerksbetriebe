import { afterEach, describe, expect, it, vi } from 'vitest';
import {
    belegText,
    ignoriereArtikelnummer,
    ladeOffeneArtikelnummern,
    offeneArtikelnummernAdresse,
    ordneArtikelnummerZu,
    preisText,
    vorschlagText,
    zuordnenMeldung,
    type OffeneArtikelnummer,
} from './offeneArtikelnummern';

const eintrag = (teil: Partial<OffeneArtikelnummer> = {}): OffeneArtikelnummer => ({
    externeArtikelnummer: 'W-4711',
    bezeichnung: 'Sechskantschraube M8 x 40',
    einzelpreis: 12.34,
    preiseinheit: null,
    mengeneinheit: 'Stk',
    belegnummer: 'RE-2026-100',
    belegDatum: '2026-11-03',
    dokumentId: 9,
    anzahlBelege: 1,
    vorschlag: null,
    ...teil,
});

const antwort = (status: number, body?: unknown) => ({
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
}) as Response;

describe('Texte einer offenen Artikelnummer', () => {
    it('nennt den Preis mit Preiseinheit, sonst mit Mengeneinheit', () => {
        expect(preisText(eintrag({ preiseinheit: '100 kg' }))).toBe('12,34\u00a0€ je 100 kg');
        expect(preisText(eintrag())).toBe('12,34\u00a0€ je Stk');
        expect(preisText(eintrag({ mengeneinheit: null }))).toBe('12,34\u00a0€');
    });

    it('nennt Beleg, Datum und weitere Belege', () => {
        expect(belegText(eintrag())).toBe('RE-2026-100 vom 03.11.2026');
        expect(belegText(eintrag({ anzahlBelege: 3 }))).toBe('RE-2026-100 vom 03.11.2026 · in 3 Belegen');
        expect(belegText(eintrag({ belegnummer: null, belegDatum: null }))).toBe('Beleg ohne Nummer');
    });

    it('beschreibt den Vorschlag mit bisheriger Nummer', () => {
        const vorschlag = { artikelId: 4, artikelName: 'Schraube M8', bisherigeArtikelnummer: 'W-0815', aktuellerPreis: 11, verrechnungseinheit: 'Stk' };
        expect(vorschlagText(vorschlag)).toBe('Passt zu: Schraube M8 (bisher Nr. W-0815)');
        expect(vorschlagText({ ...vorschlag, bisherigeArtikelnummer: null })).toBe('Passt zu: Schraube M8');
    });

    it('meldet den übernommenen Preis als Erfolg, sonst den Hinweis als Warnung', () => {
        expect(zuordnenMeldung({ zugeordnet: true, preisUebernommen: true, neuerPreis: 12.34, hinweis: null }))
            .toEqual({ art: 'success', text: 'Zugeordnet. Neuer Preis: 12,34\u00a0€.' });
        expect(zuordnenMeldung({ zugeordnet: true, preisUebernommen: false, neuerPreis: null, hinweis: 'Einheit passt nicht.' }))
            .toEqual({ art: 'warning', text: 'Zugeordnet. Einheit passt nicht.' });
        expect(zuordnenMeldung({ zugeordnet: true, preisUebernommen: false, neuerPreis: null, hinweis: null }))
            .toEqual({ art: 'success', text: 'Zugeordnet.' });
    });

    it('meldet ohne „Zugeordnet.“ nur den Hinweis, wenn der Server nicht zugeordnet hat', () => {
        expect(zuordnenMeldung({ zugeordnet: false, preisUebernommen: false, neuerPreis: null, hinweis: 'Die Rechnung nennt einen Stückpreis, bitte einen passenden Artikel wählen.' }))
            .toEqual({ art: 'warning', text: 'Die Rechnung nennt einen Stückpreis, bitte einen passenden Artikel wählen.' });
        expect(zuordnenMeldung({ zugeordnet: false, preisUebernommen: false, neuerPreis: null, hinweis: null }))
            .toEqual({ art: 'warning', text: 'Nicht zugeordnet. Bitte einen passenden Artikel wählen.' });
    });
});

describe('Server-Aufrufe', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('baut die Adresse einer Seite', () => {
        expect(offeneArtikelnummernAdresse(7, 2)).toBe('/api/lieferanten/7/offene-artikelnummern?seite=2&groesse=25');
    });

    it('lädt eine Seite', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(200, { eintraege: [eintrag()], gesamt: 1, seite: 0, seitenGroesse: 25 }));
        vi.stubGlobal('fetch', fetchMock);
        const seite = await ladeOffeneArtikelnummern(7, 0);
        expect(seite).toEqual({ eintraege: [eintrag()], gesamt: 1 });
        expect(fetchMock.mock.calls[0][0]).toBe('/api/lieferanten/7/offene-artikelnummern?seite=0&groesse=25');
    });

    it('ordnet zu und liefert das Ergebnis', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(200, { zugeordnet: true, preisUebernommen: true, neuerPreis: 12.34, hinweis: null }));
        vi.stubGlobal('fetch', fetchMock);
        const ergebnis = await ordneArtikelnummerZu(7, 'W-4711', 4);
        expect(ergebnis.preisUebernommen).toBe(true);
        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('/api/lieferanten/7/offene-artikelnummern/zuordnen');
        expect(init.method).toBe('POST');
        expect(JSON.parse(init.body)).toEqual({ externeArtikelnummer: 'W-4711', artikelId: 4 });
    });

    it('wirft beim Zuordnen die Meldung des Servers', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort(400, { message: 'Artikel gehört zu einem anderen Lieferanten.' })));
        await expect(ordneArtikelnummerZu(7, 'W-4711', 4)).rejects.toThrow('Artikel gehört zu einem anderen Lieferanten.');
    });

    it('ignoriert eine Nummer', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(204));
        vi.stubGlobal('fetch', fetchMock);
        await ignoriereArtikelnummer(7, 'W/4711');
        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('/api/lieferanten/7/offene-artikelnummern/ignorieren');
        expect(JSON.parse(init.body)).toEqual({ externeArtikelnummer: 'W/4711' });
    });

    it('wirft beim Ignorieren einen verständlichen Fehler', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort(500, {})));
        await expect(ignoriereArtikelnummer(7, 'W-4711')).rejects.toThrow('Artikelnummer konnte nicht ausgeblendet werden.');
    });
});
