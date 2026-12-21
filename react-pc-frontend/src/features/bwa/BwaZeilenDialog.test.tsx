import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { BwaZeilenDialog } from './BwaZeilenDialog';
import { testBwa, testPosition } from './bwaTestdaten';
import type { Bwa } from './bwaTypen';

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

/** Stubbt die BWA-Endpunkte und schreibt jede Anfrage mit. */
function server(bwa: Bwa) {
    const aufrufe: { methode: string; url: string; body: unknown }[] = [];
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (url: string, init?: RequestInit) => {
        const methode = init?.method ?? 'GET';
        aufrufe.push({ methode, url, body: init?.body ? JSON.parse(String(init.body)) : null });
        if (methode === 'GET') return antwort(bwa);
        if (url.endsWith('/neu-lesen')) return antwort({ ...bwa, anzahlZeilen: 3 });
        if (methode === 'PUT' && url === `/api/bwa/${bwa.id}`) return antwort({ ...bwa, ...(init?.body ? JSON.parse(String(init.body)) : {}) });
        if (methode === 'DELETE') return { ok: true, status: 204, json: () => Promise.reject(new Error('leer')) } as Response;
        return antwort(testPosition({ quelle: 'HAND', manuellGeaendert: true }), methode === 'POST' ? 201 : 200);
    }));
    return aufrufe;
}

function zeichne(onSchliessen = vi.fn()) {
    render(<ToastProvider><ConfirmProvider><BwaZeilenDialog bwaId={7} onSchliessen={onSchliessen} /></ConfirmProvider></ToastProvider>);
    return onSchliessen;
}

afterEach(() => vi.unstubAllGlobals());

describe('BwaZeilenDialog', () => {
    it('zeigt die Zeilen mit Konto, Gruppe, Beträgen und Herkunft', async () => {
        server(testBwa());
        zeichne();
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        const zeile = await within(dialog).findByRole('row', { name: /4520/ });
        expect(within(zeile).getByText('Kfz-Steuer')).toBeVisible();
        expect(within(zeile).getByText('von Hand geändert')).toBeVisible();
        expect(within(dialog).getByRole('row', { name: /4360/ })).toHaveTextContent('gelesen');
        expect(within(dialog).getByRole('button', { name: 'Mehr zu: Was wird beim Lesen weggelassen?' })).toBeVisible();
        expect(within(dialog).getByRole('button', { name: 'Mehr zu: von Hand geändert' })).toBeVisible();
    });

    it('ändert die Dokumentart über den Kopf', async () => {
        const aufrufe = server(testBwa());
        zeichne();
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        await userEvent.click(within(dialog).getByRole('combobox', { name: 'Art der Datei' }));
        await userEvent.click(screen.getByRole('option', { name: 'Auswertung (nur ablegen)' }));
        await waitFor(() => expect(aufrufe.find(a => a.methode === 'PUT')).toEqual({
            methode: 'PUT', url: '/api/bwa/7', body: { jahr: 2026, monat: 9, dokumentArt: 'AUSWERTUNG' },
        }));
    });

    it('legt eine Zeile von Hand an und prüft vorher den Betrag', async () => {
        const aufrufe = server(testBwa());
        zeichne();
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'Zeile hinzufügen' }));
        const form = await screen.findByRole('dialog', { name: 'Zeile hinzufügen' });
        await userEvent.type(within(form).getByLabelText('Bezeichnung'), 'Kammerbeitrag');
        await userEvent.click(within(form).getByRole('button', { name: 'Zeile speichern' }));
        expect(await screen.findByText('Bitte einen Betrag eintragen.')).toBeVisible();
        expect(aufrufe.some(a => a.methode === 'POST')).toBe(false);
        await userEvent.type(within(form).getByLabelText('Betrag bis Monat'), '410,5');
        await userEvent.click(within(form).getByRole('button', { name: 'Zeile speichern' }));
        await waitFor(() => expect(aufrufe.find(a => a.methode === 'POST')?.body).toEqual({
            kontonummer: '', bezeichnung: 'Kammerbeitrag', betragMonat: null, betragKumuliert: 410.5, kostengruppe: 'SONSTIGES',
        }));
    });

    it('fragt vor dem Löschen und sagt, dass gelesene Zeilen beim Neu lesen wiederkommen', async () => {
        const aufrufe = server(testBwa());
        zeichne();
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'Zeile 4360 Versicherungen löschen' }));
        expect(await screen.findByText(/Beim nächsten „Neu lesen“ kommt sie wieder/)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Zeile löschen' }));
        await waitFor(() => expect(aufrufe.some(a => a.methode === 'DELETE' && a.url === '/api/bwa/7/positionen/11')).toBe(true));
    });

    it('löscht eine falsch hochgeladene BWA nach Rückfrage und lässt den Aufrufer neu laden', async () => {
        const aufrufe = server(testBwa());
        const onSchliessen = zeichne();
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'BWA löschen' }));
        const frage = await screen.findByRole('dialog', { name: 'BWA löschen?' });
        expect(frage).toHaveTextContent('„SuSa 09-2026.pdf“ (BWA September 2026) wird mit allen Kostenzeilen gelöscht. Das lässt sich nicht rückgängig machen.');
        expect(frage).not.toHaveTextContent('E-Mail');
        await userEvent.click(within(frage).getByRole('button', { name: 'BWA löschen' }));
        await waitFor(() => expect(aufrufe.some(a => a.methode === 'DELETE' && a.url === '/api/bwa/7')).toBe(true));
        await waitFor(() => expect(onSchliessen).toHaveBeenCalledWith(true));
        expect(await screen.findByText('BWA September 2026 gelöscht.')).toBeVisible();
    });

    it('sagt bei einer BWA aus einer E-Mail, dass der Anhang bleibt, und löscht beim Abbrechen nichts', async () => {
        const aufrufe = server(testBwa({ herkunft: 'EMAIL' }));
        const onSchliessen = zeichne();
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'BWA löschen' }));
        const frage = await screen.findByRole('dialog', { name: 'BWA löschen?' });
        expect(frage).toHaveTextContent('Der Anhang in der E-Mail bleibt erhalten.');
        await userEvent.click(within(frage).getByRole('button', { name: 'Abbrechen' }));
        expect(aufrufe.some(a => a.methode === 'DELETE')).toBe(false);
        expect(onSchliessen).not.toHaveBeenCalled();
    });

    it('bietet „Neu lesen“ nur bei einer Datei an und meldet beim Schließen, ob sich etwas geändert hat', async () => {
        const aufrufe = server(testBwa());
        const onSchliessen = zeichne();
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'Neu lesen' }));
        await waitFor(() => expect(aufrufe.some(a => a.url === '/api/bwa/7/neu-lesen')).toBe(true));
        await userEvent.click(within(dialog).getByRole('button', { name: 'Schließen' }));
        expect(onSchliessen).toHaveBeenCalledWith(true);
    });

    it('zeigt bei einer nicht lesbaren Datei einen klaren Leer-Zustand und ohne Datei kein „Neu lesen“', async () => {
        server(testBwa({ leseStatus: 'NICHT_GELESEN', leseQuelle: null, positionen: [], anzahlZeilen: 0, herkunft: 'HAND', pdfUrl: null }));
        zeichne();
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        expect(await within(dialog).findByText('Diese Datei konnte nicht gelesen werden. Bitte die Kostenzeilen von Hand eintragen.')).toBeVisible();
        expect(within(dialog).queryByRole('button', { name: 'Neu lesen' })).toBeNull();
        expect(within(dialog).queryByRole('button', { name: 'PDF ansehen' })).toBeNull();
    });
});
