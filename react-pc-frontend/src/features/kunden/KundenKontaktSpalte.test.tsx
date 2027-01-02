import { render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import type { KundeDetail } from '../../types';
import { KundenKontaktSpalte } from './KundenKontaktSpalte';

/** Geburtstag in der Kontaktspalte der Kundenakte. Nur Dummy-Daten. */

const KUNDE: KundeDetail = { id: 7, kundennummer: '1007', name: 'Muster GmbH', ansprechspartner: 'Max Mustermann', kundenEmails: [] };

let vorgabe: unknown;
beforeEach(() => {
    vorgabe = { modus: 'AUS', prozent: null, tage: null };
    vi.stubGlobal('fetch', vi.fn(async () => Response.json(vorgabe)));
});
afterEach(() => vi.unstubAllGlobals());

function zeige(kunde: KundeDetail) {
    // gesperrt: keine gemerkten Rufnummern, also kein Abruf.
    render(<ToastProvider><KundenKontaktSpalte kunde={kunde} gesperrt darfTelefon={false} /></ToastProvider>);
}

describe('KundenKontaktSpalte – Geburtstag', () => {
    it('zeigt den Geburtstag des Kunden ohne Jahr, getrennt vom Ansprechpartner', () => {
        zeige({ ...KUNDE, geburtstag: '1980-12-17' });
        expect(screen.getByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('17.12.')).toBeInTheDocument();
        expect(screen.queryByText(/1980/)).not.toBeInTheDocument();
    });

    it('zeigt nichts zum Geburtstag, wenn keiner eingetragen ist', () => {
        zeige({ ...KUNDE, geburtstag: null });
        expect(screen.queryByText(/Geburtstag/)).not.toBeInTheDocument();
    });
});

describe('KundenKontaktSpalte – USt-IdNr. und Leitweg-ID', () => {
    it('zeigt bei einer Behörde Leitweg-ID und USt-IdNr.', () => {
        zeige({ ...KUNDE, kundenart: 'OEFFENTLICH', leitwegId: '04011000-1234512345-06', ustIdNr: 'DE123456789' });
        expect(screen.getByText('04011000-1234512345-06')).toBeInTheDocument();
        expect(screen.getByText('DE123456789')).toBeInTheDocument();
    });

    it('sagt bei einer Firma ohne USt-IdNr., dass sie fehlt, und zeigt keine Leitweg-ID', () => {
        zeige({ ...KUNDE, kundenart: 'FIRMA', ustIdNr: null, leitwegId: '04011000-1234512345-06' });
        expect(screen.getByText('USt-IdNr.')).toBeInTheDocument();
        expect(screen.getByText('Nicht eingetragen')).toBeInTheDocument();
        expect(screen.queryByText('Leitweg-ID')).not.toBeInTheDocument();
    });

    it('zeigt bei Privatkunden keines der Felder', () => {
        zeige({ ...KUNDE, kundenart: 'PRIVAT' });
        expect(screen.queryByText('USt-IdNr.')).not.toBeInTheDocument();
        expect(screen.queryByText('Leitweg-ID')).not.toBeInTheDocument();
    });
});

describe('KundenKontaktSpalte – Behörde ohne USt-IdNr.', () => {
    it('lässt die freiwillige USt-IdNr. weg und meldet nur die fehlende Leitweg-ID', () => {
        zeige({ ...KUNDE, kundenart: 'OEFFENTLICH', ustIdNr: null, leitwegId: null });
        expect(screen.queryByText('USt-IdNr.')).not.toBeInTheDocument();
        expect(screen.getByText('Leitweg-ID')).toBeInTheDocument();
        expect(screen.getAllByText('Nicht eingetragen')).toHaveLength(1);
    });
});

describe('KundenKontaktSpalte – Skonto', () => {
    const EIGENES = { ...KUNDE, skontoRegel: 'EIGENES' as const, skontoProzent: 3, skontoTage: 7 };

    it('zeigt, was für neue Rechnungen dieses Kunden gilt', async () => {
        vorgabe = { modus: 'JE_KUNDE', prozent: 2, tage: 10 };
        zeige(EIGENES);
        expect(await screen.findByText(/^3\s% in 7\sTagen$/)).toBeInTheDocument();
    });

    it('nimmt bei „Für alle gleich“ den Wert aus den Einstellungen', async () => {
        vorgabe = { modus: 'FUER_ALLE', prozent: 2, tage: 10 };
        zeige(EIGENES);
        expect(await screen.findByText(/^2\s% in 10\sTagen$/)).toBeInTheDocument();
    });

    it('zeigt nichts, wenn Skonto ausgeschaltet ist', async () => {
        zeige(EIGENES);
        await vi.waitFor(() => expect(fetch).toHaveBeenCalledWith('/api/firma/skonto', expect.anything()));
        await Promise.resolve();
        expect(screen.queryByText('Skonto')).not.toBeInTheDocument();
    });
});
