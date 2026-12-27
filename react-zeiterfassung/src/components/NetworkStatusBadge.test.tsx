import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import NetworkStatusBadge from './NetworkStatusBadge';

describe('NetworkStatusBadge', () => {
    beforeEach(() => {
        // Default: online
        Object.defineProperty(navigator, 'onLine', { writable: true, value: true });
    });

    it('zeigt Online-Status an', () => {
        render(<NetworkStatusBadge />);
        expect(screen.getByText('Online')).toBeInTheDocument();
    });

    it('zeigt Offline-Status an', () => {
        Object.defineProperty(navigator, 'onLine', { writable: true, value: false });
        render(<NetworkStatusBadge />);
        expect(screen.getByText('Offline')).toBeInTheDocument();
    });

    it('zeigt Synchronisierungs-Status an', () => {
        render(<NetworkStatusBadge syncStatus="syncing" />);
        expect(screen.getByText('Abgleich…')).toBeInTheDocument();
    });

    it('zeigt Sync-Fehler-Status an', () => {
        render(<NetworkStatusBadge syncStatus="error" />);
        expect(screen.getByText('Sync-Fehler')).toBeInTheDocument();
    });

    it('ruft onSync beim Klick im Online-Modus auf', async () => {
        const handleSync = vi.fn();
        const user = userEvent.setup();
        render(<NetworkStatusBadge onSync={handleSync} />);
        await user.click(screen.getByText('Online'));
        expect(handleSync).toHaveBeenCalledOnce();
    });

    it('ruft onSync beim Klick auf Sync-Fehler auf', async () => {
        const handleSync = vi.fn();
        const user = userEvent.setup();
        render(<NetworkStatusBadge syncStatus="error" onSync={handleSync} />);
        await user.click(screen.getByText('Sync-Fehler'));
        expect(handleSync).toHaveBeenCalledOnce();
    });
});
