import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Beleg } from '../../types';
import { json, stubbeKasse, zeige } from '../kasse/kasseTestdaten';
import { beleg, belegSeite } from './belegTestdaten';
import { OffenerBeleg } from './OffenerBeleg';
import { useSeitenAdresse } from './useSeitenAdresse';

function Seite() {
    return <OffenerBeleg seite="BELEGE" adresse={useSeitenAdresse('test-belege', [])} stammdaten={{ sachkonten: [], zahlungsarten: [] }} onGeaendert={vi.fn()} />;
}

function oeffne(antwort: () => Beleg | Response, adresse = '/belege?belegId=7') {
    const anfragen = stubbeKasse((a) => a.pfad === '/api/buchhaltung/belege/7' ? antwort()
        : a.pfad === '/api/buchhaltung/belege' ? belegSeite(a.url.searchParams.get('ansicht') === 'bons' ? [antwort() as Beleg] : []) : undefined);
    return { anfragen, router: zeige(<Seite />, adresse) };
}

afterEach(() => { cleanup(); vi.unstubAllGlobals(); sessionStorage.clear(); });

describe('Beleg aus der Adresse', () => {
    it('zeigt einen geprüften Beleg im Seitenfenster', async () => {
        oeffne(() => beleg({ id: 7, status: 'VALIDIERT', seite: 'BELEGE', beschreibung: 'Diesel' }));
        expect(await screen.findByRole('button', { name: 'Bearbeiten' })).toBeVisible();
    });

    it('zeigt nach dem Ändern des Betrags das Netto, das der Server gerechnet hat', async () => {
        let stand = beleg({ id: 7, status: 'VALIDIERT', seite: 'BELEGE', dokumentTyp: 'BELEG', belegKategorie: 'SONSTIGER_BELEG', zahlungsart: 'EC-Karte', bezahlt: true, belegDatum: '2026-11-30', beschreibung: 'Diesel', betragBrutto: 119, betragNetto: 100, mwstSatz: 19 });
        const anfragen = stubbeKasse((a) => {
            if (a.pfad !== '/api/buchhaltung/belege/7') return undefined;
            if (a.methode === 'PUT') stand = { ...stand, betragBrutto: 238, betragNetto: 200 };
            return stand;
        });
        zeige(<Seite />, '/belege?belegId=7&bearbeiten=1');
        fireEvent.click(await screen.findByRole('button', { name: 'Angaben bearbeiten' }));
        fireEvent.change(screen.getByLabelText('Betrag'), { target: { value: '238' } });
        expect(screen.getByLabelText('Netto')).toHaveValue('200');
        fireEvent.click(screen.getByRole('button', { name: /^Speichern/ }));
        expect(await screen.findByText(/netto 200,00\s€/)).toBeVisible();
        expect(anfragen.filter((a) => a.methode === 'PUT')).toHaveLength(1);
    });

    it('leitet einen fremden Beleg auf seine eigene Seite', async () => {
        const { router } = oeffne(() => beleg({ id: 7, status: 'VALIDIERT', seite: 'KASSE', belegDatum: '2026-11-30' }));
        await waitFor(() => expect(router.state.location.pathname).toBe('/kasse'));
        expect(router.state.location.search).toBe('?monat=2026-11&belegId=7');
    });

    it('öffnet einen ungeprüften Beleg gleich im Stapel', async () => {
        const { router } = oeffne(() => beleg({ id: 7, status: 'NEU', seite: 'BELEGE', dokumentTyp: 'BELEG' }));
        expect(await screen.findByRole('dialog', { name: 'Belege prüfen' })).toBeVisible();
        expect(router.state.location.search).toContain('pruefen=belege');
    });

    it('öffnet Belege ohne Datum als eigenen Stapel, auch einen geprüften aus der Adresse', async () => {
        const { anfragen } = oeffne(() => beleg({ id: 7, status: 'VALIDIERT', seite: 'KASSE', belegDatum: null, beschreibung: 'Diesel' }), '/belege?pruefen=ohnedatum&belegId=7');
        expect(await screen.findByRole('dialog', { name: 'Belege ohne Datum' })).toBeVisible();
        expect(await screen.findByRole('group', { name: 'Beleg prüfen' })).toBeVisible();
        expect(anfragen.some((a) => a.url.searchParams.get('ansicht') === 'ohnedatum')).toBe(true);
    });

    it('sagt bei einem Ladefehler Bescheid und lädt auf Klick neu', async () => {
        let geht = false;
        oeffne(() => geht ? beleg({ id: 7, status: 'VALIDIERT', seite: 'BELEGE' }) : json({ message: 'Beleg nicht gefunden.' }, 404));
        const knopf = await screen.findByRole('button', { name: /Neu laden|Erneut/ });
        expect(screen.getAllByText('Beleg nicht gefunden.').length).toBeGreaterThan(0);
        geht = true;
        fireEvent.click(knopf);
        expect(await screen.findByRole('button', { name: 'Bearbeiten' })).toBeVisible();
    });
});
