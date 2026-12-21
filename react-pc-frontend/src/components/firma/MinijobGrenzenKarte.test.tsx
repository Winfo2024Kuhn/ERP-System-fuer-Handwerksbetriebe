import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../ui/confirm-dialog';
import { ToastProvider } from '../ui/toast';
import { MinijobGrenzenKarte } from './MinijobGrenzenKarte';

type Grenze = { id: number; gueltigAb: string; betragMonat: number };
let grenzen: Grenze[];
let aufrufe: { methode: string; pfad: string; body?: unknown }[];
let ladenFehlschlagen: boolean;

beforeEach(() => {
    grenzen = [{ id: 2, gueltigAb: '2026-01-01', betragMonat: 603 }, { id: 1, gueltigAb: '2025-01-01', betragMonat: 556 }];
    aufrufe = [];
    ladenFehlschlagen = false;
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        const methode = init?.method ?? 'GET';
        aufrufe.push({ methode, pfad: String(url), body: init?.body ? JSON.parse(String(init.body)) : undefined });
        if (methode === 'GET') {
            if (ladenFehlschlagen) return new Response('{}', { status: 500 });
            return new Response(JSON.stringify(grenzen), { status: 200 });
        }
        if (methode === 'POST') {
            const body = JSON.parse(String(init!.body)) as Omit<Grenze, 'id'>;
            if (grenzen.some(g => g.gueltigAb === body.gueltigAb)) {
                return new Response(JSON.stringify({ message: 'Für dieses Datum gibt es schon eine Minijob-Grenze.' }), { status: 400 });
            }
            grenzen = [{ id: 9, ...body }, ...grenzen];
            return new Response(JSON.stringify({ id: 9, ...body }), { status: 201 });
        }
        if (methode === 'DELETE') {
            grenzen = grenzen.filter(g => !String(url).endsWith(`/${g.id}`));
            return new Response(null, { status: 204 });
        }
        return new Response('{}', { status: 200 });
    }));
});
afterEach(() => vi.unstubAllGlobals());

const zeichne = () => render(<ToastProvider><ConfirmProvider><MinijobGrenzenKarte /></ConfirmProvider></ToastProvider>);
const naechsterJanuar = `${new Date().getFullYear() + 1}-01-01`;

describe('MinijobGrenzenKarte', () => {
    it('zeigt die Grenzen mit Datum und Betrag und einen Info-Knopf', async () => {
        zeichne();
        const zeile = await screen.findByRole('row', { name: /01\.01\.2026/ });
        expect(zeile).toHaveTextContent(/603,00\s€/);
        expect(screen.getByRole('row', { name: /01\.01\.2025/ })).toHaveTextContent(/556,00\s€/);
        expect(screen.getByRole('button', { name: 'Mehr zu: Minijob-Grenze' })).toBeVisible();
    });

    it('trägt eine neue Grenze ab dem nächsten 1. Januar ein und prüft vorher den Betrag', async () => {
        zeichne();
        await screen.findByRole('row', { name: /01\.01\.2026/ });
        await userEvent.click(screen.getByRole('button', { name: 'Grenze eintragen' }));
        const dialog = screen.getByRole('dialog', { name: 'Minijob-Grenze eintragen' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Der Betrag muss über 0 € liegen.')).toBeVisible();
        expect(aufrufe.filter(a => a.methode === 'POST')).toHaveLength(0);

        await userEvent.type(within(dialog).getByRole('textbox', { name: 'Betrag im Monat (€)' }), '633');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(aufrufe.filter(a => a.methode === 'POST')).toHaveLength(1));
        expect(aufrufe.find(a => a.methode === 'POST')!.body).toEqual({ gueltigAb: naechsterJanuar, betragMonat: 633 });
        expect(await screen.findByRole('row', { name: new RegExp(`01\\.01\\.${new Date().getFullYear() + 1}`) })).toHaveTextContent(/633,00\s€/);
        expect(screen.queryByRole('dialog', { name: 'Minijob-Grenze eintragen' })).toBeNull();
    });

    it('zeigt die Meldung des Servers und lässt den Dialog offen', async () => {
        grenzen = [{ id: 5, gueltigAb: naechsterJanuar, betragMonat: 633 }];
        zeichne();
        await screen.findByRole('row', { name: /633,00/ });
        await userEvent.click(screen.getByRole('button', { name: 'Grenze eintragen' }));
        const dialog = screen.getByRole('dialog', { name: 'Minijob-Grenze eintragen' });
        await userEvent.type(within(dialog).getByRole('textbox', { name: 'Betrag im Monat (€)' }), '640');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Für dieses Datum gibt es schon eine Minijob-Grenze.')).toBeVisible();
        expect(screen.getByRole('dialog', { name: 'Minijob-Grenze eintragen' })).toBeVisible();
    });

    it('ändert eine Grenze per PUT', async () => {
        zeichne();
        await userEvent.click(await screen.findByRole('button', { name: 'Minijob-Grenze ab 01.01.2026 bearbeiten' }));
        const dialog = screen.getByRole('dialog', { name: 'Minijob-Grenze ändern' });
        const feld = within(dialog).getByRole('textbox', { name: 'Betrag im Monat (€)' });
        expect(feld).toHaveValue('603');
        await userEvent.clear(feld);
        await userEvent.type(feld, '603,5');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(aufrufe.find(a => a.methode === 'PUT')).toMatchObject({
            pfad: '/api/lohn-stammdaten/minijob-grenzen/2', body: { gueltigAb: '2026-01-01', betragMonat: 603.5 },
        }));
    });

    it('fragt vor dem Löschen nach und nennt Datum und Betrag', async () => {
        zeichne();
        await userEvent.click(await screen.findByRole('button', { name: 'Minijob-Grenze ab 01.01.2026 löschen' }));
        expect(await screen.findByText(/Minijob-Grenze ab 01\.01\.2026 \(603,00\s€ im Monat\)/)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Grenze löschen' }));
        await waitFor(() => expect(aufrufe.find(a => a.methode === 'DELETE')?.pfad).toBe('/api/lohn-stammdaten/minijob-grenzen/2'));
        await waitFor(() => expect(screen.queryByRole('row', { name: /01\.01\.2026/ })).toBeNull());
    });

    it('unterscheidet leere Liste und Ladefehler', async () => {
        grenzen = [];
        const { unmount } = zeichne();
        expect(await screen.findByText(/Noch keine Minijob-Grenze eingetragen/)).toBeVisible();
        unmount();
        ladenFehlschlagen = true;
        zeichne();
        expect(await screen.findAllByText('Die Minijob-Grenzen konnten nicht geladen werden.')).not.toHaveLength(0);
        expect(screen.getByRole('button', { name: 'Erneut laden' })).toBeVisible();
    });
});
