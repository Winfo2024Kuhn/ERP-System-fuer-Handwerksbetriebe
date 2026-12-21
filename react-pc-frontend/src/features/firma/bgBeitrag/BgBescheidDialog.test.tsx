import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import { BgBescheidDialog, type BgDialogModus } from './BgBescheidDialog';
import type { BgBescheid, BgJahr } from './bgBeitragTypen';

const kiAktiv = vi.hoisted(() => ({ wert: true }));
vi.mock('../../ki/useKiAktiv', () => ({ useKiFunktionAktiv: () => kiAktiv.wert }));

const HEUTE = new Date(2026, 3, 12);
const BESCHEID: BgBescheid = {
    id: 7, jahr: 2025, beitrag: 3786, lohnsumme: 176900, satzProzent: 2.1402, pdfName: 'BGHM-Bescheid-2025.pdf',
    eingetragenAm: '2026-04-12T09:30:00', geaendertAm: '2026-04-12T09:30:00', anzahlFassungen: 0,
};
const JAHRE: BgJahr[] = [
    { jahr: 2026, lohnsummeErp: 50000, hochgerechnetProzent: 2.14, hochgerechnetBeitrag: 1070, bescheid: null },
    { jahr: 2025, lohnsummeErp: 176900, hochgerechnetProzent: 1.85, hochgerechnetBeitrag: 3272.65, bescheid: null },
    { jahr: 2024, lohnsummeErp: 160000, hochgerechnetProzent: 1.85, hochgerechnetBeitrag: 2960, bescheid: { ...BESCHEID, id: 6, jahr: 2024 } },
];
const pdf = new File(['%PDF'], 'BGHM-Bescheid-2025.pdf', { type: 'application/pdf' });

type Aufruf = { url: string; init?: RequestInit };
let aufrufe: Aufruf[];
let jahrAbrufe: number[];
let vorschlag: unknown;

beforeEach(() => {
    aufrufe = [];
    jahrAbrufe = [];
    kiAktiv.wert = true;
    vorschlag = { kiVerfuegbar: true, jahr: 2025, beitrag: 3786, lohnsumme: 175000, hinweis: null };
    URL.createObjectURL = vi.fn(() => 'blob:http://localhost/pdf-1');
    URL.revokeObjectURL = vi.fn();
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, init });
        if (url.endsWith('/pdf')) return Promise.resolve({ ok: true, status: 200, blob: () => Promise.resolve(new Blob(['%PDF'])) });
        const jahrTreffer = /^\/api\/firma\/bg-beitraege\/(\d+)$/.exec(url);
        if (jahrTreffer) {
            jahrAbrufe.push(Number(jahrTreffer[1]));
            const zeile = JAHRE.find(j => j.jahr === Number(jahrTreffer[1]))
                ?? { jahr: Number(jahrTreffer[1]), lohnsummeErp: 0, hochgerechnetProzent: 1.85, hochgerechnetBeitrag: 0, bescheid: null };
            return Promise.resolve(new Response(JSON.stringify(zeile), { status: 200 }));
        }
        if (url.endsWith('/vorschlag')) return Promise.resolve(new Response(JSON.stringify(vorschlag), { status: 200 }));
        return Promise.resolve(new Response(JSON.stringify({ ...BESCHEID, beitrag: 3800 }), { status: init?.method === 'POST' ? 201 : 200 }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

function zeichne(modus: BgDialogModus) {
    const onGespeichert = vi.fn();
    const onSchliessen = vi.fn();
    render(<ToastProvider><ConfirmProvider>
        <BgBescheidDialog modus={modus} heute={HEUTE} onGespeichert={onGespeichert} onSchliessen={onSchliessen} />
    </ConfirmProvider></ToastProvider>);
    return { onGespeichert, onSchliessen };
}

const dialog = (name: string) => screen.getByRole('dialog', { name });
const feld = (name: string) => screen.getByRole('textbox', { name });
const speichern = () => screen.getByRole('button', { name: 'Bescheid speichern' });
const schreibende = () => aufrufe.filter(a => a.init?.method === 'POST' || a.init?.method === 'PUT').filter(a => !a.url.endsWith('/vorschlag'));

describe('BG-Bescheid eintragen', () => {
    it('belegt Vorjahr und Löhne vor, zeigt den Satz live und verlangt eine PDF', async () => {
        const user = userEvent.setup();
        zeichne({ art: 'eintragen', jahr: null });
        expect(dialog('BG-Bescheid eintragen')).toBeVisible();
        expect(screen.getByRole('combobox', { name: 'Jahr' })).toHaveTextContent('2025');
        await waitFor(() => expect(feld('Lohnsumme laut Bescheid in €')).toHaveValue('176.900,00'));
        expect(jahrAbrufe).toEqual([2025]);

        await user.type(feld('Beitrag laut Bescheid in €'), '3786');
        expect(screen.getByText(/Daraus ergibt sich ein Satz von/).textContent).toMatch(/2,14\s%/);

        await user.click(speichern());
        expect(await screen.findAllByText('Bitte den Bescheid als PDF anhängen.')).not.toHaveLength(0);
        expect(schreibende()).toHaveLength(0);

        await user.upload(screen.getByLabelText('PDF des Bescheids auswählen'), pdf);
        await user.click(speichern());
        await waitFor(() => expect(schreibende()).toHaveLength(1));
        expect(schreibende()[0].url).toBe('/api/firma/bg-bescheide');
        expect((schreibende()[0].init?.body as FormData).get('beitrag')).toBe('3786.00');
    });

    it('meldet leere Beträge am Feld und sendet nichts', async () => {
        const user = userEvent.setup();
        zeichne({ art: 'eintragen', jahr: 2026 });
        await user.upload(screen.getByLabelText('PDF des Bescheids auswählen'), pdf);
        await user.click(speichern());
        expect(await screen.findAllByText('Bitte den Beitrag laut Bescheid eintragen (größer als 0 €).')).not.toHaveLength(0);
        expect(schreibende()).toHaveLength(0);
    });

    it('warnt, wenn das Jahr laut Server schon einen Bescheid hat', async () => {
        zeichne({ art: 'eintragen', jahr: 2024 });
        expect(await screen.findByText('Für 2024 ist schon ein Bescheid eingetragen. Der bisherige bleibt als frühere Fassung erhalten.')).toBeVisible();
        expect(jahrAbrufe).toEqual([2024]);
    });

    it('lädt beim Jahreswechsel das neue Jahr und belegt die Lohnsumme neu, solange sie nicht selbst geändert ist', async () => {
        const user = userEvent.setup();
        zeichne({ art: 'eintragen', jahr: null });
        await waitFor(() => expect(feld('Lohnsumme laut Bescheid in €')).toHaveValue('176.900,00'));

        await user.click(screen.getByRole('combobox', { name: 'Jahr' }));
        await user.click(screen.getByRole('option', { name: '2024' }));
        await waitFor(() => expect(feld('Lohnsumme laut Bescheid in €')).toHaveValue('160.000,00'));
        expect(await screen.findByText(/Für 2024 ist schon ein Bescheid eingetragen/)).toBeVisible();

        await user.clear(feld('Lohnsumme laut Bescheid in €'));
        await user.type(feld('Lohnsumme laut Bescheid in €'), '150000');
        await user.click(screen.getByRole('combobox', { name: 'Jahr' }));
        await user.click(screen.getByRole('option', { name: '2026' }));
        await waitFor(() => expect(jahrAbrufe.at(-1)).toBe(2026));
        expect(feld('Lohnsumme laut Bescheid in €')).toHaveValue('150000');
        expect(screen.queryByText(/Für 2026 ist schon ein Bescheid eingetragen/)).toBeNull();
    });
});

describe('Mit KI auslesen', () => {
    it('gibt es erst mit PDF und füllt danach nur unberührte Felder', async () => {
        const user = userEvent.setup();
        zeichne({ art: 'eintragen', jahr: null });
        expect(screen.queryByRole('button', { name: 'Mit KI auslesen' })).toBeNull();

        await user.upload(screen.getByLabelText('PDF des Bescheids auswählen'), pdf);
        expect(aufrufe.some(a => a.url.endsWith('/vorschlag'))).toBe(false);
        await user.click(screen.getByRole('button', { name: 'Mit KI auslesen' }));

        expect(await screen.findByText('Von der KI gelesen. Bitte prüfen.')).toBeVisible();
        expect(feld('Beitrag laut Bescheid in €')).toHaveValue('3.786,00');
        expect(feld('Lohnsumme laut Bescheid in €')).toHaveValue('175.000,00');
    });

    it('fragt nach, bevor sie selbst geänderte Werte ersetzt', async () => {
        const user = userEvent.setup();
        zeichne({ art: 'eintragen', jahr: null });
        await user.type(feld('Beitrag laut Bescheid in €'), '3700');
        await user.upload(screen.getByLabelText('PDF des Bescheids auswählen'), pdf);
        await user.click(screen.getByRole('button', { name: 'Mit KI auslesen' }));
        const frage = await screen.findByRole('dialog', { name: 'Werte der KI übernehmen?', hidden: true });
        await user.click(within(frage).getByRole('button', { name: 'Eigene Werte behalten' }));
        expect(feld('Beitrag laut Bescheid in €')).toHaveValue('3700');
    });

    it('fehlt ohne eingerichtete KI', async () => {
        kiAktiv.wert = false;
        const user = userEvent.setup();
        zeichne({ art: 'eintragen', jahr: null });
        await user.upload(screen.getByLabelText('PDF des Bescheids auswählen'), pdf);
        expect(screen.queryByRole('button', { name: 'Mit KI auslesen' })).toBeNull();
    });
});

describe('BG-Bescheid korrigieren', () => {
    it('übernimmt die gespeicherten Werte und speichert ohne neue PDF', async () => {
        const user = userEvent.setup();
        const { onGespeichert, onSchliessen } = zeichne({ art: 'korrigieren', bescheid: BESCHEID });
        expect(dialog('BG-Bescheid korrigieren')).toBeVisible();
        expect(feld('Beitrag laut Bescheid in €')).toHaveValue('3.786,00');
        expect(speichern()).toBeDisabled();

        await user.clear(feld('Beitrag laut Bescheid in €'));
        await user.type(feld('Beitrag laut Bescheid in €'), '3800');
        await user.click(speichern());

        await waitFor(() => expect(onGespeichert).toHaveBeenCalled());
        expect(onSchliessen).toHaveBeenCalled();
        const put = schreibende()[0];
        expect(put.url).toBe('/api/firma/bg-bescheide/7');
        expect(put.init?.method).toBe('PUT');
        expect((put.init?.body as FormData).has('datei')).toBe(false);
        expect(await screen.findByText('BG-Bescheid für 2025 gespeichert.')).toBeVisible();
    });

    it('sperrt das Speichern, wenn das neue Jahr laut Server schon einen anderen Bescheid hat', async () => {
        const user = userEvent.setup();
        zeichne({ art: 'korrigieren', bescheid: BESCHEID });
        await user.click(screen.getByRole('combobox', { name: 'Jahr' }));
        await user.click(screen.getByRole('option', { name: '2024' }));
        expect(await screen.findByText('Für 2024 ist schon ein Bescheid eingetragen. Bitte dort korrigieren.')).toBeVisible();
        expect(speichern()).toBeDisabled();
        expect(feld('Lohnsumme laut Bescheid in €')).toHaveValue('176.900,00');
    });
});
