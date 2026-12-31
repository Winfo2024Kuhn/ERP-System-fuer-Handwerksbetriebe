import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { beleg } from '../features/belege/belegTestdaten';
import { bewegung, json, kassenbuch, klar, stubbeKasse, uebersicht, vorschau, zeige, type Anfrage } from '../features/kasse/kasseTestdaten';
import type { KasseUebersicht } from '../features/kasse/kasseTypen';
import type { Kassenbuch } from '../types';
import KasseSeite from './KasseSeite';

interface Aufbau { stand?: Partial<KasseUebersicht>; buch?: Kassenbuch; adresse?: string; sonst?: (a: Anfrage) => unknown }

function oeffne({ stand, buch = kassenbuch(), adresse = '/kasse?monat=2026-12', sonst }: Aufbau = {}) {
    const anfragen = stubbeKasse((a) => sonst?.(a) ?? (a.pfad.endsWith('/kasse/uebersicht') ? uebersicht(stand)
        : a.pfad.endsWith('/buchhaltung/kassenbuch') ? buch : a.pfad.endsWith('/abschluss/vorschau') ? vorschau() : undefined));
    return { anfragen, router: zeige(<KasseSeite />, adresse) };
}

beforeEach(() => sessionStorage.clear());
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Seite Kasse', () => {
    it('zeigt Bestand, Monatszahlen und das Kassenbuch, Neuestes oben', async () => {
        const { anfragen } = oeffne({ buch: kassenbuch([bewegung({ belegId: 1, beschreibung: 'Schrauben' }), bewegung({ belegId: 2, datum: '2026-12-09', beschreibung: 'Kunde zahlt bar', betrag: 100, kategorie: 'KASSE_EINNAHME', saldoNachher: 380 })], { summeEinnahmen: 100, summeAusgaben: 20 }) });
        const tabelle = await screen.findByRole('table', { name: 'Kassenbuch' });
        const zeilen = within(tabelle).getAllByRole('row').slice(1).map((z) => z.textContent);
        expect(zeilen[0]).toContain('Kunde zahlt bar');
        expect(zeilen[1]).toContain('Schrauben');
        const kacheln = await screen.findByRole('region', { name: 'Kassenstand' });
        await waitFor(() => expect(klar(kacheln.textContent)).toContain('300,00 €'));
        expect(klar(kacheln.textContent)).toContain('100,00 €');
        expect(anfragen.find((a) => a.pfad.endsWith('/buchhaltung/kassenbuch'))?.url.searchParams.get('von')).toBe('2026-12-01');
        expect(screen.queryByRole('region', { name: 'Jetzt dran' })).toBeNull();
        expect(screen.queryByText(/Mindestbestand/)).toBeNull();
    });

    it('zeigt nur dann, was dran ist, wenn etwas wartet, und warnt unter dem Mindestbestand', async () => {
        oeffne({ stand: { barOffen: { anzahl: 3, summe: 84.5 }, mindestbestand: 500, mindestbestandUnterschritten: true,
            ehegattengehalt: { monat: '2026-12', name: 'Erika Mustermann', betrag: 500, faelligAm: '2026-12-28', zahlweg: 'BAR', fehlbetrag: 0, hindernis: null, weitereOffen: 0 } } });
        const dran = await screen.findByRole('region', { name: 'Jetzt dran' });
        expect(within(dran).getByText('3 Bar-Bons warten auf Prüfung')).toBeVisible();
        expect(klar(dran.textContent)).toContain('Zusammen 84,50 €. Noch nicht vom Bestand abgezogen.');
        expect(within(dran).getByRole('button', { name: 'Geld übergeben' })).toBeVisible();
        expect(klar(screen.getByRole('region', { name: 'Kassenstand' }).textContent)).toContain('Unter dem Mindestbestand von 500,00 €');
    });

    it('wechselt den Monat über die Adresse und sucht im Kassenbuch', async () => {
        const { router, anfragen } = oeffne({ buch: kassenbuch([bewegung({ belegId: 1 }), bewegung({ belegId: 2, beschreibung: 'Porto', lieferantName: 'Post Beispiel' })]) });
        fireEvent.click(await screen.findByRole('button', { name: 'Voriger Monat' }));
        expect(router.state.location.search).toBe('?monat=2026-11');
        await waitFor(() => expect(anfragen.some((a) => a.url.searchParams.get('von') === '2026-11-01')).toBe(true));
        fireEvent.change(screen.getByRole('searchbox', { name: 'Kassenbuch durchsuchen' }), { target: { value: 'porto' } });
        await waitFor(() => expect(router.state.location.search).toContain('suche=porto'));
        // Der Router kennt die neue Adresse schon, bevor die Seite neu gezeichnet ist.
        await waitFor(() => expect(screen.queryByRole('button', { name: 'Schrauben' })).toBeNull());
        expect(screen.getByRole('button', { name: 'Porto' })).toBeVisible();
        expect(screen.getByText('1 von 2 Buchungen')).toBeVisible();
    });

    it('öffnet die Buchung im Seitenfenster, mit dem Beleg in der Adresse', async () => {
        const { router } = oeffne({ buch: kassenbuch([bewegung({ belegId: 7 })]),
            sonst: (a) => a.pfad.endsWith('/belege/7') ? beleg({ id: 7, status: 'VALIDIERT', seite: 'KASSE', belegKategorie: 'KASSE_AUSGABE', beschreibung: 'Schrauben' }) : undefined });
        fireEvent.click(await screen.findByRole('button', { name: 'Schrauben' }));
        expect(router.state.location.search).toBe('?monat=2026-12&belegId=7');
        await waitFor(() => expect(screen.getByRole('dialog')).toHaveTextContent('Mustermann GmbH'));
    });

    it('macht nach dem Prüfen der Bar-Bons mit dem Abschluss weiter', async () => {
        const { router } = oeffne({ adresse: '/kasse?monat=2026-11&abschluss=1', sonst: (a) => a.pfad.endsWith('/abschluss/vorschau') ? vorschau({ anzahlUngeprueftBar: 1, abschlussMoeglich: false })
            : a.pfad.endsWith('/buchhaltung/belege') ? { eintraege: [], gesamt: 0 } : undefined });
        fireEvent.click(await screen.findByRole('button', { name: 'Bons prüfen' }));
        expect(router.state.location.search).toContain('pruefen=bar');
        fireEvent.click(await screen.findByRole('button', { name: 'Weiter mit dem Abschluss' }));
        expect(await screen.findByText('1 Bar-Bon ist nicht geprüft')).toBeVisible();
        expect(router.state.location.search).not.toContain('pruefen');
    });

    it('sagt ohne Recht, wer helfen kann, statt einen Fehler zu zeigen', async () => {
        oeffne({ sonst: (a) => a.pfad.includes('/kasse') ? json({ message: 'nein' }, 403) : undefined });
        expect(await screen.findByText('Keine Berechtigung für die Kasse')).toBeVisible();
    });
});
