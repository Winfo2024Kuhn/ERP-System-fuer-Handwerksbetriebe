import { afterEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { ToastProvider } from '../ui/toast';
import { SteuerpruefungExport } from './SteuerpruefungExport';

describe('SteuerpruefungExport', () => {
    afterEach(() => { vi.unstubAllGlobals(); });

    it('nennt das Protokoll der Nummern-Einstellungen als Teil des Pakets', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('3', { status: 200 })));
        render(<ToastProvider><SteuerpruefungExport /></ToastProvider>);
        expect(await screen.findByText('3 Audit-Einträge')).toBeInTheDocument();
        const datei = screen.getByText('nummern_protokoll.csv').closest('li');
        expect(datei).toHaveTextContent(/alle Änderungen an den Nummern für Belege, auch von außerhalb des Zeitraums/);
        expect(datei).toHaveTextContent(/Regel, die beim Export gilt/);
    });
});
