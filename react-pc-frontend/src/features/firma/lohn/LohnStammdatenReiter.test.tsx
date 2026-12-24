import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import type { FirmaThemen } from '../firmaThemen';
import { LohnStammdatenReiter } from './LohnStammdatenReiter';
import { useLohnStammdaten } from './useLohnStammdaten';

afterEach(() => vi.unstubAllGlobals());

function Probe({ thema }: { thema: FirmaThemen['lohn-stammdaten'] }) {
    const lohn = useLohnStammdaten(true);
    return (
        <>
            <output>{JSON.stringify(lohn.stand)}</output>
            <LohnStammdatenReiter thema={thema} lohn={lohn} />
        </>
    );
}

const zeige = (thema: FirmaThemen['lohn-stammdaten']) =>
    render(<ToastProvider><ConfirmProvider><Probe thema={thema} /></ConfirmProvider></ToastProvider>);

type Antworten = Record<string, unknown[]>;
function stubbe(listen: Antworten, beimSchreiben: (url: string, init: RequestInit) => Response | Promise<Response> = () => new Response('{}', { status: 200 })) {
    const fetcher = vi.fn(async (url: string, init?: RequestInit) => {
        if (init?.method) return beimSchreiben(url, init);
        const liste = Object.entries(listen).find(([teil]) => url.includes(teil))?.[1] ?? [];
        return new Response(JSON.stringify(liste), { status: 200 });
    });
    vi.stubGlobal('fetch', fetcher);
    return { geschrieben: () => fetcher.mock.calls.filter(([, init]) => init?.method).map(([url, init]) => ({ url, methode: init!.method, body: init!.body ? JSON.parse(String(init!.body)) : null })) };
}

describe('Krankenkassen', () => {
    it('prüft Pflichtprozentsatz und übernimmt Komma numerisch', async () => {
        const user = userEvent.setup();
        const { geschrieben } = stubbe({});
        zeige('krankenkassen');
        await user.click(await screen.findByRole('button', { name: 'Neue Krankenkasse' }));
        const dialog = within(screen.getByRole('dialog', { name: 'Neue Krankenkasse' }));
        await user.type(dialog.getByRole('textbox', { name: 'Name *' }), 'Testkasse');
        await user.click(dialog.getByRole('button', { name: 'Speichern' }));
        expect(geschrieben()).toEqual([]);
        await user.type(dialog.getByRole('textbox', { name: 'Zusatzbeitrag in %' }), '8,5');
        await user.click(dialog.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(geschrieben()).toEqual([
            { url: '/api/lohn-stammdaten/krankenkassen', methode: 'POST', body: expect.objectContaining({ name: 'Testkasse', zusatzbeitragProzent: 8.5, aktiv: true }) },
        ]));
        expect(await screen.findByText('Krankenkasse gespeichert.')).toBeVisible();
        expect(screen.queryByRole('dialog')).toBeNull();
    });

    it('zeigt einen Netzwerkfehler und erhält den Stammdatenentwurf', async () => {
        const user = userEvent.setup();
        stubbe({}, () => { throw new Error('offline'); });
        zeige('krankenkassen');
        await user.click(await screen.findByRole('button', { name: 'Neue Krankenkasse' }));
        await user.type(screen.getByRole('textbox', { name: 'Name *' }), 'Testkasse');
        await user.type(screen.getByRole('textbox', { name: 'Zusatzbeitrag in %' }), '8,5');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Krankenkasse konnte nicht gespeichert werden.')).toBeVisible();
        expect(screen.getByRole('textbox', { name: 'Zusatzbeitrag in %' })).toHaveValue('8,5');
    });

    it('bearbeitet eine Kasse, schaltet sie aus und zeigt das Datum deutsch', async () => {
        const user = userEvent.setup();
        const { geschrieben } = stubbe({ krankenkassen: [{ id: 3, name: 'Musterkasse', zusatzbeitragProzent: 2.45, gueltigAb: '2026-01-01', aktiv: true }] });
        zeige('krankenkassen');
        expect(await screen.findByRole('cell', { name: '01.01.2026' })).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Musterkasse bearbeiten' }));
        await user.click(screen.getByRole('switch', { name: /Aktiv/ }));
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(geschrieben()).toEqual([
            { url: '/api/lohn-stammdaten/krankenkassen/3', methode: 'PUT', body: expect.objectContaining({ id: 3, zusatzbeitragProzent: 2.45, aktiv: false }) },
        ]));
    });
});

describe('SV-Sätze', () => {
    it('nennt den Satz im Klartext und legt mit heutigem Datum vor', async () => {
        const user = userEvent.setup();
        const { geschrieben } = stubbe({ 'sv-saetze': [{ id: 1, satzTyp: 'KV_GESAMT', prozent: 14.6, gueltigAb: '2026-01-01' }] });
        zeige('sv-saetze');
        expect(await screen.findByRole('cell', { name: 'Krankenversicherung (gesamt)' })).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Neuer Satz' }));
        await user.type(screen.getByRole('textbox', { name: 'Prozent *' }), '15');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(geschrieben()[0]?.body).toMatchObject({ satzTyp: 'KV_GESAMT', prozent: 15, gueltigAb: expect.stringMatching(/^\d{4}-\d\d-\d\d$/) }));
    });
});

describe('Gewerke', () => {
    it('zeigt, warum ein Gewerk der Firma nicht gelöscht werden kann', async () => {
        const user = userEvent.setup();
        const meldung = 'Dieses Gewerk ist in den Firmendaten eingetragen. Bitte dort zuerst ein anderes Gewerk wählen oder dieses Gewerk ausschalten.';
        stubbe({ '/gewerke': [{ id: 4, name: 'Metallbau', bgName: 'BGHM', bgSatzProzent: 1.13, aktiv: true }] },
            () => new Response(JSON.stringify({ status: 409, message: meldung }), { status: 409 }));
        zeige('gewerke');
        await user.click(await screen.findByRole('button', { name: 'Gewerk Metallbau löschen' }));
        await user.click(await screen.findByRole('button', { name: 'Löschen' }));
        expect(await screen.findByText(meldung)).toBeVisible();
        expect(screen.getByRole('cell', { name: 'Metallbau' })).toBeVisible();
    });
});

describe('Stand und Fehler', () => {
    it('zählt die geladenen Einträge für das Inhaltsverzeichnis', async () => {
        stubbe({ krankenkassen: [{ id: 1, name: 'A', zusatzbeitragProzent: 1 }], '/gewerke': [] });
        zeige('krankenkassen');
        await screen.findByRole('cell', { name: 'A' });
        await waitFor(() => expect(screen.getAllByRole('status')[0]).toHaveTextContent('"krankenkassen":"1 Kasse"'));
        expect(screen.getAllByRole('status')[0]).toHaveTextContent('"gewerke":"Noch keine Gewerke"');
    });

    it('unterscheidet einen Ladefehler von einer leeren Liste', async () => {
        const user = userEvent.setup();
        vi.stubGlobal('fetch', vi.fn(async () => new Response('{}', { status: 500 })));
        zeige('gewerke');
        const erneut = await screen.findByRole('button', { name: 'Erneut versuchen' });
        expect(screen.queryByText(/Noch keine Gewerke/, { selector: 'p,td' })).toBeNull();
        stubbe({ '/gewerke': [{ id: 4, name: 'Metallbau', bgName: 'BGHM', bgSatzProzent: 1.13, aktiv: true }] });
        await user.click(erneut);
        expect(await screen.findByRole('cell', { name: 'Metallbau' })).toBeVisible();
    });
});
