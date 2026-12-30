import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MitEinstellung } from '../../testHilfen';
import { WareneingangKarte } from './WareneingangKarte';
import { zeiterfassungApi, type WareneingangEinstellung } from './zeiterfassungApi';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../../../ui/toast', () => ({ useToast: () => toast }));

let gespeichert: WareneingangEinstellung;
let puts: WareneingangEinstellung[];
let putFehler: string | null;

const antwort = (status: number, body: unknown) =>
    new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

beforeEach(() => {
    vi.clearAllMocks();
    gespeichert = { erweitert: false };
    puts = [];
    putFehler = null;
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        expect(String(input)).toBe('/api/einstellungen/wareneingang');
        if (init?.method === 'PUT') {
            const body = JSON.parse(String(init.body)) as WareneingangEinstellung;
            puts.push(body);
            if (putFehler) return antwort(403, { message: putFehler });
            gespeichert = body;
        }
        return antwort(200, gespeichert);
    }));
});
afterEach(() => vi.unstubAllGlobals());

const zeige = () => render(
    <MitEinstellung lade={zeiterfassungApi.ladeWareneingang}>{(einstellung) => <WareneingangKarte einstellung={einstellung} />}</MitEinstellung>,
);

describe('WareneingangKarte', () => {
    it('steht ab Werk auf „Nur Lieferschein scannen“', async () => {
        zeige();
        expect(await screen.findByRole('radio', { name: /Nur Lieferschein scannen/ })).toBeChecked();
        expect(screen.getByRole('radio', { name: /Erweiterte Wareneingangskontrolle/ })).not.toBeChecked();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
    });

    it('speichert die erweiterte Kontrolle', async () => {
        zeige();
        fireEvent.click(await screen.findByRole('radio', { name: /Erweiterte Wareneingangskontrolle/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(toast.success).toHaveBeenCalledWith('Einstellung für den Wareneingang gespeichert.'));
        expect(puts).toEqual([{ erweitert: true }]);
    });

    it('zeigt den Satz vom Server und behält die Auswahl, wenn Speichern scheitert', async () => {
        putFehler = 'Das dürfen nur Admins ändern.';
        zeige();
        fireEvent.click(await screen.findByRole('radio', { name: /Erweiterte Wareneingangskontrolle/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith(putFehler));
        expect(screen.getByRole('radio', { name: /Erweiterte Wareneingangskontrolle/ })).toBeChecked();
    });

    it('erklärt am Info-Knopf, was sich am Handy ändert und was bleibt', async () => {
        zeige();
        await screen.findByRole('radio', { name: /Nur Lieferschein scannen/ });
        fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Wareneingang' }));
        expect(screen.getByText(/sucht die passende Auftragsbestätigung/)).toBeVisible();
        expect(screen.getByText(/bleiben frühere Kontrollen erhalten/)).toBeVisible();
    });
});
