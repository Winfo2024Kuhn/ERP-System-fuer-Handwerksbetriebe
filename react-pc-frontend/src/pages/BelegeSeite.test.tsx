import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { beleg, belegSeite, stubbeBelege } from '../features/belege/belegTestdaten';
import type { EingangAnzahl } from '../features/belege/belegeApi';
import { json, klar, zeige } from '../features/kasse/kasseTestdaten';
import type { Beleg } from '../types';
import BelegeSeite from './BelegeSeite';

const rechnung = beleg({ id: 1, belegNummer: 'RE-1', dokumentTyp: 'RECHNUNG', lieferantId: 5, lieferantName: 'Stahlhandel Beispiel', platz: 'RECHNUNGEN_UND_OFFENE_POSTEN', seite: 'BELEGE' });
const ohneLieferant = beleg({ id: 2, belegNummer: 'RE-2', dokumentTyp: 'RECHNUNG', lieferantId: null, lieferantName: null, kiVorgeschlagenerLieferant: 'Neu Beispiel GmbH', platz: 'RECHNUNGEN', seite: 'BELEGE' });
const bon = beleg({ id: 3, belegNummer: null, dokumentTyp: 'BELEG', lieferantName: null, gegenpartei: 'Tankstelle Beispiel', zahlungsart: 'EC-Karte', platz: 'KASSENBONS', seite: 'BELEGE' });

function oeffne({ rechnungen = [] as Beleg[], bons = [] as Beleg[], kassenbons = [] as Beleg[], eingang = {} as Partial<EingangAnzahl>, adresse = '/belege' } = {}) {
    const mock = stubbeBelege({
        liste: (url) => {
            const alle = { rechnungen, bons, kassenbons }[url.searchParams.get('ansicht') ?? ''] ?? [];
            return belegSeite(alle);
        },
        eingang: { rechnungen: rechnungen.length, bons: bons.length, ...eingang },
        sonst: (url) => { const t = /belege\/(\d+)$/.exec(url.pathname); return t ? json([...rechnungen, ...bons, ...kassenbons].find((b) => b.id === Number(t[1]))) : undefined; },
    });
    return { mock, router: zeige(<BelegeSeite />, adresse) };
}

beforeEach(() => sessionStorage.clear());
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Seite Belege', () => {
    it('zeigt beide Gruppen und an jeder Zeile, wohin der Beleg danach kommt', async () => {
        oeffne({ rechnungen: [rechnung, ohneLieferant], bons: [bon] });
        expect(await screen.findByRole('heading', { name: '3 Belege warten auf die Prüfung' })).toBeVisible();
        const lieferanten = await screen.findByRole('region', { name: 'Rechnungen von Lieferanten' });
        const zeile = await within(lieferanten).findByRole('button', { name: /Stahlhandel Beispiel/ });
        expect(klar(zeile.textContent)).toContain('Danach in: Rechnungen und Offene Posten');
        expect(within(lieferanten).getByRole('button', { name: /Neu Beispiel GmbH/ })).toHaveTextContent('Lieferant fehlt');
        expect(await within(screen.getByRole('region', { name: 'Kassenbons und Quittungen' })).findByRole('button', { name: /Tankstelle Beispiel/ })).toHaveTextContent('Danach in: Belege, Kassenbons');
        expect(screen.getByRole('tab', { name: /Noch zu prüfen/ })).toHaveTextContent('3');
    });

    it('beginnt mit „Der Reihe nach prüfen“ den Stapel und nimmt bei Klick auf eine Zeile diesen Beleg zuerst', async () => {
        const { router } = oeffne({ rechnungen: [rechnung], bons: [bon] });
        fireEvent.click(await screen.findByRole('button', { name: /Tankstelle Beispiel/ }));
        expect(router.state.location.search).toContain('belegId=3');
        expect(router.state.location.search).toContain('pruefen=belege');
        expect(await screen.findByRole('dialog')).toBeVisible();
    });

    it('sagt, dass alles geprüft ist, und verweist auf wartende Bar-Bons', async () => {
        const { router } = oeffne({ eingang: { bar: 2 } });
        expect(await screen.findByText('Alles geprüft')).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: '2 Bar-Bons in der Kasse prüfen' }));
        expect(router.state.location.pathname + router.state.location.search).toBe('/kasse?pruefen=bar');
    });

    it('sucht in den Kassenbons auf dem Server', async () => {
        const { mock, router } = oeffne({ kassenbons: [{ ...bon, status: 'VALIDIERT' }], adresse: '/belege?reiter=kassenbons' });
        expect(await screen.findByRole('button', { name: /Tankstelle Beispiel/ })).toHaveTextContent('Geprüft');
        fireEvent.change(screen.getByRole('searchbox', { name: 'Kassenbons durchsuchen' }), { target: { value: 'tank' } });
        await waitFor(() => expect(mock.mock.calls.some(([url]) => String(url).includes('ansicht=kassenbons&suche=tank'))).toBe(true));
        expect(router.state.location.search).toContain('suche=tank');
    });

    it('öffnet mit „Beleg hochladen“ das Fenster und lädt nach dem Hochladen Liste und Zahlen neu', async () => {
        vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/datei');
        vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
        const neu = beleg({ id: 8, kiAnalyseStatus: 'PENDING', seite: 'BELEGE' });
        const mock = stubbeBelege({
            liste: () => belegSeite([]),
            sonst: (url, init) => url.pathname === '/api/buchhaltung/belege' && init?.method === 'POST' || url.pathname.endsWith('/belege/8') ? json(neu) : undefined,
        });
        zeige(<BelegeSeite />, '/belege');
        const zahlen = () => mock.mock.calls.filter(([url]) => String(url).includes('anzahl-eingang')).length;
        await waitFor(() => expect(zahlen()).toBe(1));
        fireEvent.click(screen.getByRole('button', { name: 'Beleg hochladen' }));
        const fenster = await screen.findByRole('dialog', { name: 'Beleg hochladen' });
        fireEvent.change(within(fenster).getByLabelText('Belegdatei'), { target: { files: [new File(['x'], 'quittung.jpg', { type: 'image/jpeg' })] } });
        expect(await within(fenster).findByRole('button', { name: 'Angaben selbst eintragen' })).toBeVisible();
        await waitFor(() => expect(zahlen()).toBe(2));
    });

    it('zeigt ohne Recht den Hinweis statt der Liste', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => json({ message: 'nein' }, 403)));
        zeige(<BelegeSeite />, '/belege');
        expect(await screen.findByText('Keine Berechtigung für Belege')).toBeVisible();
    });
});
