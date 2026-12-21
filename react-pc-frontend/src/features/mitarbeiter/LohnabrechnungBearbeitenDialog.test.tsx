import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { LohnabrechnungBearbeitenDialog } from './LohnabrechnungBearbeitenDialog';
import type { Lohnabrechnung } from './mitarbeiterTypen';

const ABRECHNUNG: Lohnabrechnung = {
    id: 5, mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', steuerberaterId: 2, steuerberaterName: 'Steuerbüro Muster',
    jahr: 2026, monat: 11, originalDateiname: 'Lohn_2026_11.pdf', downloadUrl: '/api/lohnabrechnungen/5/download',
    bruttolohn: 2879.8, nettolohn: 2000, importDatum: '2026-12-01', status: 'IMPORTIERT', hatPdf: true,
};

const FASSUNGEN = [
    { id: 11, ersetztAm: '2026-12-01T10:15:00', ersetztVon: 'Max Mustermann', bruttolohn: 2779.8, nettolohn: 1950,
        originalDateiname: 'Lohn_alt.pdf', hatPdf: true, downloadUrl: '/api/lohnabrechnungen/fassungen/11/download' },
    { id: 10, ersetztAm: '2026-11-20T08:05:00', ersetztVon: null, bruttolohn: null, nettolohn: null,
        originalDateiname: null, hatPdf: false, downloadUrl: null },
];

type Aufruf = { url: string; init?: RequestInit };
let aufrufe: Aufruf[];
let putAntwort: { status: number; body: unknown };
let vorschlagAntwort: (body: unknown) => void;

beforeEach(() => {
    aufrufe = [];
    putAntwort = { status: 200, body: { id: 5 } };
    let blobNr = 0;
    URL.createObjectURL = vi.fn(() => `blob:http://localhost/pdf-${++blobNr}`);
    URL.revokeObjectURL = vi.fn();
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, init });
        if (url === '/api/lohnabrechnungen/5/download') {
            return Promise.resolve({ ok: true, status: 200, blob: () => Promise.resolve(new Blob(['%PDF'])) });
        }
        if (url === '/api/lohnabrechnungen/5/fassungen') {
            return Promise.resolve(new Response(JSON.stringify(FASSUNGEN), { status: 200 }));
        }
        if (url === '/api/lohnabrechnungen/fassungen/11/download') {
            return Promise.resolve({ ok: true, status: 200, blob: () => Promise.resolve(new Blob(['%PDF-alt'])) });
        }
        if (url === '/api/lohnabrechnungen/vorschlag') {
            return new Promise(resolve => { vorschlagAntwort = body => resolve(new Response(JSON.stringify(body), { status: 200 })); });
        }
        return Promise.resolve(new Response(JSON.stringify(putAntwort.body), { status: putAntwort.status }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

function zeichne(la: Lohnabrechnung = ABRECHNUNG) {
    const onGespeichert = vi.fn();
    const onSchliessen = vi.fn();
    render(<ToastProvider><LohnabrechnungBearbeitenDialog lohnabrechnung={la} onGespeichert={onGespeichert} onSchliessen={onSchliessen} /></ToastProvider>);
    return { onGespeichert, onSchliessen };
}

const speichernKnopf = () => screen.getByRole('button', { name: 'Lohnabrechnung speichern' });
const bruttoFeld = () => screen.getByRole('textbox', { name: 'Bruttolohn in €' });
const puts = () => aufrufe.filter(a => a.init?.method === 'PUT');

describe('LohnabrechnungBearbeitenDialog', () => {
    it('zeigt die gespeicherte Abrechnung gesperrt und vorbelegt, die PDF daneben', async () => {
        zeichne();
        expect(screen.getByRole('dialog', { name: 'Lohnabrechnung bearbeiten' })).toBeVisible();
        expect(screen.getByRole('combobox', { name: 'Mitarbeiter' })).toHaveTextContent('Max Mustermann');
        expect(screen.getByRole('combobox', { name: 'Mitarbeiter' })).toBeDisabled();
        expect(screen.getByRole('combobox', { name: 'Monat' })).toHaveTextContent('November');
        expect(screen.getByRole('combobox', { name: 'Monat' })).toBeDisabled();
        expect(screen.getByRole('combobox', { name: 'Jahr' })).toBeDisabled();
        expect(bruttoFeld()).toHaveValue('2.879,80');
        expect(screen.getByText('Lohn_2026_11.pdf')).toBeVisible();
        await waitFor(() => expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/pdf-1'));
        expect(speichernKnopf()).toBeDisabled();
        expect(speichernKnopf()).toHaveAttribute('title', 'Nichts geändert.');
        expect(screen.queryByRole('textbox', { name: 'Seiten für diesen Mitarbeiter' })).toBeNull();
    });

    it('speichert einen korrigierten Bruttolohn per PUT und meldet die Änderung', async () => {
        const { onGespeichert, onSchliessen } = zeichne();
        await userEvent.clear(bruttoFeld());
        await userEvent.type(bruttoFeld(), '2.978,80');
        await userEvent.click(speichernKnopf());

        expect(await screen.findByText('Lohnabrechnung für Max Mustermann, November 2026 gespeichert.')).toBeVisible();
        expect(puts()[0].url).toBe('/api/lohnabrechnungen/5');
        const form = puts()[0].init?.body as FormData;
        expect([...form.keys()]).toEqual(['bruttolohn']);
        expect(form.get('bruttolohn')).toBe('2978.80');
        expect(onGespeichert).toHaveBeenCalledTimes(1);
        expect(onSchliessen).toHaveBeenCalledTimes(1);
    });

    it('ersetzt die PDF: Ablage, KI-Vorschlag, Seiten und Datei gehen mit', async () => {
        zeichne();
        await userEvent.click(screen.getByRole('button', { name: 'PDF ersetzen' }));
        expect(screen.getByText('PDF hierher ziehen')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Bisherige PDF behalten' }));
        expect(screen.getByText('Lohn_2026_11.pdf')).toBeVisible();

        await userEvent.click(screen.getByRole('button', { name: 'PDF ersetzen' }));
        fireEvent.drop(screen.getByRole('dialog', { name: 'Lohnabrechnung bearbeiten' }), {
            dataTransfer: { types: ['Files'], files: [new File(['%PDF'], 'sammel.pdf', { type: 'application/pdf' })] },
        });
        expect(await screen.findByText('sammel.pdf')).toBeVisible();
        expect(screen.getByText('KI liest die PDF …')).toBeVisible();
        await act(async () => vorschlagAntwort({
            kiVerfuegbar: true, seitenGesamt: 12, seiten: '7', bruttolohn: 2978.8, monat: 11, jahr: 2026, gefundenerName: 'Max Mustermann', hinweis: null,
        }));
        expect(bruttoFeld()).toHaveValue('2.978,80');
        expect(screen.getByRole('textbox', { name: 'Seiten für diesen Mitarbeiter' })).toHaveValue('7');

        await userEvent.click(speichernKnopf());
        await waitFor(() => expect(puts()).toHaveLength(1));
        const form = puts()[0].init?.body as FormData;
        expect((form.get('datei') as File).name).toBe('sammel.pdf');
        expect(form.get('seiten')).toBe('7');
        expect(form.get('bruttolohn')).toBe('2978.80');
    });

    it('erklärt „PDF ersetzen“ per Info-Knopf', async () => {
        zeichne();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: PDF ersetzen' }));
        expect(await screen.findByText('Die neue PDF wird die aktuelle Fassung. Die bisherige PDF und der bisherige Bruttolohn bleiben als frühere Fassung gespeichert.')).toBeVisible();
        expect(screen.getByText(/Gelöscht wird nichts\./)).toBeVisible();
    });

    it('lädt frühere Fassungen erst beim Aufklappen und zeigt eine davon rechts', async () => {
        zeichne({ ...ABRECHNUNG, anzahlFassungen: 2 });
        const knopf = screen.getByRole('button', { name: 'Frühere Fassungen (2)' });
        expect(knopf).toHaveAttribute('aria-expanded', 'false');
        expect(aufrufe.some(a => a.url.endsWith('/fassungen'))).toBe(false);

        await userEvent.click(knopf);
        expect(knopf).toHaveAttribute('aria-expanded', 'true');
        const liste = await screen.findByRole('list', { name: 'Frühere Fassungen' });
        const eintraege = within(liste).getAllByRole('listitem');
        expect(eintraege[0]).toHaveTextContent('01.12.2026, 10:15 Uhr');
        expect(eintraege[0]).toHaveTextContent('Max Mustermann');
        expect(eintraege[0]).toHaveTextContent('2.779,80 €');
        expect(eintraege[1]).toHaveTextContent('ohne Bruttolohn');
        expect(within(eintraege[1]).queryByRole('button', { name: 'PDF ansehen' })).toBeNull();

        await userEvent.click(within(eintraege[0]).getByRole('button', { name: 'PDF ansehen' }));
        expect(screen.getByText('Frühere Fassung vom 01.12.2026, 10:15 Uhr')).toBeVisible();
        expect(screen.getByText('Lohn_alt.pdf')).toBeVisible();
        await waitFor(() => expect(aufrufe.some(a => a.url === '/api/lohnabrechnungen/fassungen/11/download')).toBe(true));

        await userEvent.click(screen.getByRole('button', { name: 'Zur aktuellen PDF' }));
        expect(screen.getByText('Lohn_2026_11.pdf')).toBeVisible();
        expect(screen.queryByText(/Frühere Fassung vom/)).toBeNull();
    });

    it('zeigt ohne frühere Fassungen keinen Knopf dafür', () => {
        zeichne({ ...ABRECHNUNG, anzahlFassungen: 0 });
        expect(screen.queryByRole('button', { name: /Frühere Fassungen/ })).toBeNull();
    });

    it('verlangt bei einer neuen PDF mit mehreren Seiten die Seiten', async () => {
        zeichne();
        await userEvent.click(screen.getByRole('button', { name: 'PDF ersetzen' }));
        fireEvent.drop(screen.getByRole('dialog', { name: 'Lohnabrechnung bearbeiten' }), {
            dataTransfer: { types: ['Files'], files: [new File(['%PDF'], 'sammel.pdf', { type: 'application/pdf' })] },
        });
        await screen.findByText('sammel.pdf');
        await act(async () => vorschlagAntwort({
            kiVerfuegbar: false, seitenGesamt: 3, seiten: null, bruttolohn: null, monat: null, jahr: null, gefundenerName: null, hinweis: null,
        }));
        expect(speichernKnopf()).toHaveAttribute('title', 'Bitte die Seiten für Max Mustermann angeben.');
    });

    it('bietet bei einer Abrechnung ohne PDF gleich die Ablage an', () => {
        zeichne({ ...ABRECHNUNG, hatPdf: false, downloadUrl: null, originalDateiname: null, status: 'VON_HAND', steuerberaterId: null });
        expect(screen.getByText('PDF hierher ziehen')).toBeVisible();
        expect(screen.getByText(/Zum Auslesen geht die PDF an die KI\./)).toBeVisible();
        expect(screen.queryByRole('button', { name: 'Bisherige PDF behalten' })).toBeNull();
        expect(aufrufe.some(a => a.url.includes('/download'))).toBe(false);
    });

    it('bleibt bei einem Fehler des Servers offen und behält die Eingabe', async () => {
        putAntwort = { status: 404, body: { message: 'Lohnabrechnung nicht gefunden.' } };
        const { onSchliessen } = zeichne();
        await userEvent.clear(bruttoFeld());
        await userEvent.type(bruttoFeld(), '3000');
        await userEvent.click(speichernKnopf());
        expect(await screen.findByText('Lohnabrechnung nicht gefunden.')).toBeVisible();
        expect(bruttoFeld()).toHaveValue('3000');
        expect(onSchliessen).not.toHaveBeenCalled();
    });
});
