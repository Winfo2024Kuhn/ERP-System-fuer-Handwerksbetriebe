import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { MAX, frei, stand } from '../features/anfrage/zugang/zugangTestHilfe';
import AnfrageEditor from './AnfrageEditor';

afterEach(() => { vi.unstubAllGlobals(); });

it('scheitert das Nachladen der Notizen, bleiben die bisherigen im Tagebuch stehen', async () => {
    let notizAbrufe = 0;
    const json = (daten: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(daten), { status }));
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/anfragen/8') return json({ id: 8, bauvorhaben: 'Vordach', betrag: 0, kundenEmails: [MAX] });
        if (url === '/api/anfragen/8/zugang') return json(init?.method === 'POST' ? stand({ zugaenge: [frei(MAX)] }) : stand());
        if (url === '/api/anfragen/8/notizen') {
            notizAbrufe += 1;
            return notizAbrufe === 1
                ? json([{ id: 1, notiz: 'Aufmaß am Montag', erstelltAm: '2026-12-28T10:00:00', bilder: [] }])
                : Promise.reject(new TypeError('offline'));
        }
        return json({}, 404);
    }));
    render(
        <MemoryRouter initialEntries={['/anfragen?anfrageId=8&tab=beschreibung']}>
            <ConfirmProvider><ToastProvider><AnfrageEditor /></ToastProvider></ConfirmProvider>
        </MemoryRouter>,
    );
    expect(await screen.findByRole('button', { name: 'Tagebuch (1)' })).toBeInTheDocument();
    await userEvent.click(await screen.findByRole('button', { name: 'Demo freigeben' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo freigeben' }));
    await waitFor(() => expect(notizAbrufe).toBe(2));
    await screen.findByText('Demo frei bis 27.01.2027');
    expect(screen.getByRole('button', { name: 'Tagebuch (1)' })).toBeInTheDocument();
});
