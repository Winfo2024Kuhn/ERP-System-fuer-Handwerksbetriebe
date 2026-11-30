import { render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../ui/toast';
import { BeschaeftigungsWizard } from './BeschaeftigungsWizard';

let grenzenStatus = 200;
beforeEach(() => {
    grenzenStatus = 200;
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
        if (String(url).startsWith('/api/lohn-stammdaten/minijob-grenzen')) {
            return grenzenStatus === 200
                ? new Response(JSON.stringify([{ id: 1, gueltigAb: '2026-01-01', betragMonat: 603 }]), { status: 200 })
                : new Response('{}', { status: grenzenStatus });
        }
        return new Response('[]', { status: 200 });
    }));
});
afterEach(() => vi.unstubAllGlobals());

const zeichne = () => render(<ToastProvider><BeschaeftigungsWizard value={{ beschaeftigungsart: 'MINIJOB' }} onChange={() => {}} /></ToastProvider>);

describe('BeschaeftigungsWizard', () => {
    it('fragt nach dem Minijob ohne festen Betrag und nennt die aktuelle Grenze', async () => {
        zeichne();
        expect(screen.getByText('Ist das ein Minijob (bis zur Minijob-Grenze)?')).toBeVisible();
        expect(screen.queryByText(/520/)).toBeNull();
        expect(await screen.findByText(/Zurzeit 603,00\s€ im Monat\./)).toBeVisible();
    });

    it('zeigt ohne Recht auf die Lohn-Stammdaten keinen Betrag und keinen Fehler', async () => {
        grenzenStatus = 403;
        zeichne();
        await vi.waitFor(() => expect(vi.mocked(fetch).mock.calls.some(([u]) => String(u).includes('minijob-grenzen'))).toBe(true));
        expect(screen.getByText('Minijobs zahlen pauschal Sozialversicherung, der Mitarbeiter zahlt selbst nichts ein.')).toBeVisible();
        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('nennt den Betrag nicht doppelt, wenn die Lohnart ihn schon zeigt', async () => {
        const { rerender } = render(<ToastProvider><BeschaeftigungsWizard value={{ beschaeftigungsart: 'MINIJOB' }} onChange={() => {}} /></ToastProvider>);
        expect(await screen.findByText(/Zurzeit 603,00\s€ im Monat\./)).toBeVisible();
        rerender(<ToastProvider><BeschaeftigungsWizard value={{ beschaeftigungsart: 'MINIJOB' }} onChange={() => {}} grenzeZeigen={false} /></ToastProvider>);
        expect(screen.getByText('Minijobs zahlen pauschal Sozialversicherung, der Mitarbeiter zahlt selbst nichts ein.')).toBeVisible();
        expect(screen.queryByText(/Zurzeit/)).toBeNull();
    });
});
