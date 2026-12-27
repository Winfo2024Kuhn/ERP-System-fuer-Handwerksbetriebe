/** Knopf „Antwort schreiben“ mit Auswahl-Fenster. DSGVO: nur Dummy-Daten. */
import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { AntwortSchreiben } from './AntwortSchreiben';

type Offen = { body: Record<string, unknown>; signal: AbortSignal; antworte: (daten: unknown, status?: number) => Promise<void> };
let offen: Offen[];

beforeEach(() => {
    offen = [];
    vi.stubGlobal('fetch', vi.fn((_url: string, init: RequestInit) => new Promise((resolve, reject) => {
        init.signal!.addEventListener('abort', () => reject(new DOMException('abgebrochen', 'AbortError')));
        offen.push({
            body: JSON.parse(String(init.body)), signal: init.signal!,
            antworte: (daten, status = 200) => act(async () => { resolve(new Response(daten === null ? null : JSON.stringify(daten), { status })); }),
        });
    })));
    vi.spyOn(console, 'error').mockImplementation(() => {});
});
afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks(); });

const zwei = { vorschlaege: [
    { titel: 'Zusagen', body: '<p>Guten Tag Frau Musterfrau,</p><p>gern.</p><img src=x onerror=alert(1)>' },
    { titel: 'Nachfragen', body: '<p>Passt [Termin eintragen]?</p>' },
] };

async function oeffne(stichworte = '') {
    const onUebernehmen = vi.fn();
    render(<ToastProvider><AntwortSchreiben anfrage={() => ({ verlauf: 'Wann kommen Sie?', stichworte, betreff: 'Re: Termin' })} onUebernehmen={onUebernehmen} /></ToastProvider>);
    await userEvent.click(screen.getByRole('button', { name: 'Antwort schreiben' }));
    return { onUebernehmen, dialog: await screen.findByRole('dialog', { name: 'Antwort schreiben' }) };
}

describe('AntwortSchreiben', () => {
    it('startet sofort mit dem getippten Text, zeigt Vorschläge bereinigt und übernimmt einen', async () => {
        const { dialog, onUebernehmen } = await oeffne('Dienstag 8 Uhr');
        expect(offen[0].body).toEqual({ verlauf: 'Wann kommen Sie?', stichworte: 'Dienstag 8 Uhr', betreff: 'Re: Termin' });
        expect(within(dialog).getByRole('status')).toHaveTextContent('Die KI schreibt Vorschläge');
        expect(within(dialog).getByLabelText('Stichworte (freiwillig)')).toHaveValue('Dienstag 8 Uhr');
        await offen[0].antworte(zwei);
        expect(within(dialog).getByText('Guten Tag Frau Musterfrau,')).toBeVisible();
        expect(dialog.querySelector('[onerror]')).toBeNull();
        await userEvent.click(within(dialog).getByRole('button', { name: 'Übernehmen: Zusagen' }));
        expect(onUebernehmen).toHaveBeenCalledWith(zwei.vorschlaege[0].body);
        expect(screen.queryByRole('dialog', { name: 'Antwort schreiben' })).toBeNull();
    });

    it('holt mit neuen Stichworten neue Vorschläge und lässt alte bei einem Fehler stehen', async () => {
        const { dialog } = await oeffne();
        await offen[0].antworte(zwei);
        await userEvent.type(within(dialog).getByLabelText('Stichworte (freiwillig)'), 'erst im Mai');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Neue Vorschläge' }));
        expect(offen[1].body.stichworte).toBe('erst im Mai');
        await offen[1].antworte(null, 502);
        expect(within(dialog).getByRole('alert')).toHaveTextContent('Die Vorschläge konnten nicht geholt werden. Versuch es noch einmal.');
        expect(within(dialog).getByRole('button', { name: 'Übernehmen: Zusagen' })).toBeEnabled();
    });

    it('unterscheidet „nichts gefunden“ und eine begründete Ablehnung', async () => {
        const { dialog } = await oeffne();
        await offen[0].antworte({ vorschlaege: [] });
        expect(within(dialog).getByText('Die KI hat keinen brauchbaren Vorschlag geliefert. Gib ihr ein paar Stichworte und versuch es noch einmal.')).toBeVisible();
        expect(within(dialog).queryByRole('alert')).toBeNull();
        await userEvent.click(within(dialog).getByRole('button', { name: 'Neue Vorschläge' }));
        await offen[1].antworte({ message: 'Die Stichworte sind zu lang. Bitte kürzen.' }, 400);
        expect(within(dialog).getByRole('alert')).toHaveTextContent('Die Stichworte sind zu lang. Bitte kürzen.');
    });

    it('bricht beim Schließen ab und meldet nichts', async () => {
        const { dialog } = await oeffne();
        await userEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        expect(offen[0].signal.aborted).toBe(true);
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Antwort schreiben' })).toBeNull());
        expect(screen.queryByText(/konnten nicht geholt/)).toBeNull();
    });

    it('erklärt per Info-Knopf, was an die KI geht', async () => {
        render(<ToastProvider><AntwortSchreiben anfrage={() => ({ verlauf: '', stichworte: '', betreff: '' })} onUebernehmen={vi.fn()} /></ToastProvider>);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Antwort schreiben' }));
        expect(await screen.findByText(/^Die Mail, auf die du antwortest, der Betreff und deine Stichworte gehen an die KI\. Bekannte Namen/)).toBeInTheDocument();
        expect(screen.getByText(/Gesendet wird nichts, bis du selbst auf Senden klickst\./)).toBeInTheDocument();
    });
});
