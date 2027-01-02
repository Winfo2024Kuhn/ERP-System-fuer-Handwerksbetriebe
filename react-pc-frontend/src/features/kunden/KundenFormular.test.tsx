import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import type { KundeDetail } from '../../types';
import { KundenFormular } from './KundenFormular';
import { LEITWEG_FEHLER, USTID_FEHLER } from '../../lib/kundenSteuerAngaben';

/** Geburtstag des Kunden im Kundenformular. Nur Dummy-Daten. */

const KUNDE: KundeDetail = {
    id: 7,
    kundennummer: '1007',
    name: 'Muster GmbH',
    ansprechspartner: 'Max Mustermann',
    plz: '12345',
    ort: 'Musterstadt',
    zahlungsziel: 8,
    kundenEmails: [],
};

let gespeichert: Record<string, unknown>[];
let skontoVorgabe: unknown;
let serverAntwort: { status: number; body: unknown } | null;

beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true, toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 14, 10, 0));
    gespeichert = [];
    serverAntwort = null;
    skontoVorgabe = { modus: 'AUS', prozent: null, tage: null };
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/kunden/7' && init?.method === 'PUT') {
            const body = JSON.parse(String(init.body));
            gespeichert.push(body);
            if (serverAntwort) {
                const { status, body: fehler } = serverAntwort;
                return Promise.resolve({ ok: false, status, json: () => Promise.resolve(fehler) });
            }
            return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(body) });
        }
        if (url === '/api/firma/skonto') return Promise.resolve(Response.json(skontoVorgabe));
        if (url === '/api/kunden/next-kundennummer') {
            return Promise.resolve({ ok: false, status: 500, json: () => Promise.resolve({}) });
        }
        return Promise.resolve({ ok: false, status: 404, json: () => Promise.resolve({}) });
    }));
});

afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
});

function renderFormular(kunde: KundeDetail, onSave = vi.fn()) {
    render(
        <ToastProvider>
            <KundenFormular kunde={kunde} isCreating={false} onSave={onSave} onCancel={vi.fn()} onBestehendenOeffnen={vi.fn()} />
        </ToastProvider>
    );
    return onSave;
}

describe('KundenFormular – Geburtstag', () => {
    it('zeigt das freiwillige Feld mit Hinweis vorab und schickt den Geburtstag mit', async () => {
        const user = userEvent.setup();
        const onSave = renderFormular({ ...KUNDE, geburtstag: '1980-12-17' });

        expect(screen.getByLabelText('Geburtstag')).toHaveTextContent('17.12.1980');
        expect(screen.getByLabelText('Geburtstag')).toHaveAccessibleDescription(
            'Freiwillig, erscheint im Kalender ohne Alter.');

        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onSave).toHaveBeenCalled());
        expect(gespeichert[0].geburtstag).toBe('1980-12-17');
    });

    it('hat kein Feld „Ansprechpartner“ mehr, verweist auf den Reiter und schickt keinen Namen mit', async () => {
        const user = userEvent.setup();
        const onSave = renderFormular({ ...KUNDE, ansprechpartnerAnzahl: 1, anredeAnschreiben: 'HERR' });
        expect(screen.queryByLabelText('Ansprechpartner')).not.toBeInTheDocument();
        expect(screen.getByText('Anrede und Geburtstag gehören zum Kunden selbst. Ansprechpartner stehen in der Kundenakte im Reiter „Ansprechpartner“.')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onSave).toHaveBeenCalled());
        expect(gespeichert[0]).not.toHaveProperty('ansprechspartner');
    });

    it('schickt ohne Geburtstag null statt eines leeren Textes', async () => {
        const user = userEvent.setup();
        const onSave = renderFormular({ ...KUNDE });
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onSave).toHaveBeenCalled());
        expect(gespeichert[0].geburtstag).toBeNull();
    });

    it('nimmt im Kalender keinen Tag nach heute an', async () => {
        const user = userEvent.setup();
        renderFormular({ ...KUNDE });
        await user.click(screen.getByLabelText('Geburtstag'));
        expect(screen.getByRole('button', { name: '15.12.2026' })).toBeDisabled();
        expect(screen.getByRole('button', { name: '14.12.2026' })).toBeEnabled();
    });

    it('lehnt einen Geburtstag in der Zukunft per Toast ab, ohne zu speichern', async () => {
        const user = userEvent.setup();
        const onSave = renderFormular({ ...KUNDE, geburtstag: '2027-01-01' });
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Der Geburtstag darf nicht in der Zukunft liegen.')).toBeInTheDocument();
        expect(gespeichert).toHaveLength(0);
        expect(onSave).not.toHaveBeenCalled();
    });

    it('zeigt die Feldmeldung des Servers zum Geburtstag als Toast', async () => {
        const user = userEvent.setup();
        serverAntwort = {
            status: 400,
            body: {
                status: 400,
                message: 'Die Eingaben sind unvollstaendig oder ungueltig.',
                fields: [{ field: 'geburtstag', label: 'Geburtstag', message: 'Der Geburtstag darf nicht in der Zukunft liegen.' }],
            },
        };
        const onSave = renderFormular({ ...KUNDE, geburtstag: '1980-12-17' });
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Der Geburtstag darf nicht in der Zukunft liegen.')).toBeInTheDocument();
        expect(screen.queryByText('Die Eingaben sind unvollstaendig oder ungueltig.')).not.toBeInTheDocument();
        expect(onSave).not.toHaveBeenCalled();
    });
});

describe('KundenFormular – Neuanlage', () => {
    it('meldet per Toast, wenn die nächste Kundennummer nicht geladen werden kann', async () => {
        render(
            <ToastProvider>
                <KundenFormular kunde={{ ...KUNDE, id: 0, kundennummer: '' }} isCreating onSave={vi.fn()} onCancel={vi.fn()} onBestehendenOeffnen={vi.fn()} />
            </ToastProvider>
        );
        expect(await screen.findByText('Nächste Kundennummer konnte nicht geladen werden.')).toBeInTheDocument();
    });
});

describe('KundenFormular – E-Mail-Adressen', () => {
    it('behält beim Entfernen einer Adresse die übrigen Eingabefelder (stabile Schlüssel)', async () => {
        const user = userEvent.setup();
        renderFormular({ ...KUNDE, kundenEmails: ['max@example.com', 'buero@example.com'] });
        const zweites = screen.getByDisplayValue('buero@example.com');
        await user.click(screen.getAllByRole('button', { name: 'Entfernen' })[0]);
        expect(screen.queryByDisplayValue('max@example.com')).not.toBeInTheDocument();
        expect(screen.getByDisplayValue('buero@example.com')).toBe(zweites);
    });
});


describe('KundenFormular – Kundenart, USt-IdNr. und Leitweg-ID', () => {
    it('zeigt bei einer Firma „Firmenname“ und die USt-IdNr., beim Wechsel zur Behörde die Leitweg-ID', async () => {
        const user = userEvent.setup();
        renderFormular({ ...KUNDE, kundenart: 'FIRMA', ustIdNr: 'DE123456789' });
        expect(screen.getByRole('radio', { name: /Firma/ })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByLabelText('Firmenname *')).toHaveValue('Muster GmbH');
        expect(screen.getByLabelText('USt-IdNr.')).toHaveValue('DE123456789');
        expect(screen.queryByLabelText('Leitweg-ID')).not.toBeInTheDocument();

        await user.click(screen.getByRole('radio', { name: /Öffentlicher Auftraggeber/ }));
        expect(screen.getByLabelText('Name der Behörde / Einrichtung *')).toBeInTheDocument();
        expect(screen.getByLabelText('Leitweg-ID')).toBeInTheDocument();
    });

    it('schickt Kundenart und normalisierte Angaben mit', async () => {
        const user = userEvent.setup();
        const onSave = renderFormular({ ...KUNDE, kundenart: 'OEFFENTLICH' });
        await user.type(screen.getByLabelText('Leitweg-ID'), '04011000-1234512345-06');
        await user.type(screen.getByLabelText('USt-IdNr.'), 'de 123456789');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onSave).toHaveBeenCalled());
        expect(gespeichert[0]).toMatchObject({ kundenart: 'OEFFENTLICH', leitwegId: '04011000-1234512345-06', ustIdNr: 'DE123456789' });
    });

    it('schickt beim Wechsel zu Privat weder Leitweg-ID noch USt-IdNr.', async () => {
        const user = userEvent.setup();
        const onSave = renderFormular({ ...KUNDE, kundenart: 'OEFFENTLICH', leitwegId: '04011000-1234512345-06', ustIdNr: 'DE123456789' });
        await user.click(screen.getByRole('radio', { name: /Privatkunde/ }));
        expect(screen.getByLabelText('Kundenname *')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onSave).toHaveBeenCalled());
        expect(gespeichert[0]).toMatchObject({ kundenart: 'PRIVAT', leitwegId: null, ustIdNr: null });
    });

    it('speichert nicht bei falscher Leitweg-ID und meldet es am Feld und per Toast', async () => {
        const user = userEvent.setup();
        const onSave = renderFormular({ ...KUNDE, kundenart: 'OEFFENTLICH' });
        await user.type(screen.getByLabelText('Leitweg-ID'), '04011000-1234512345-07');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findAllByText(LEITWEG_FEHLER)).toHaveLength(2);
        expect(gespeichert).toHaveLength(0);
        expect(onSave).not.toHaveBeenCalled();
    });

    it('zeigt eine Ablehnung des Servers per Toast', async () => {
        const user = userEvent.setup();
        serverAntwort = { status: 400, body: { status: 400, message: USTID_FEHLER } };
        const onSave = renderFormular({ ...KUNDE, kundenart: 'FIRMA', ustIdNr: 'DE123456789' });
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByRole('alert')).toHaveTextContent(USTID_FEHLER);
        expect(onSave).not.toHaveBeenCalled();
    });

    it('belegt bei der Neuanlage einer Firma die Anrede „Firma“ vor', async () => {
        const user = userEvent.setup();
        render(
            <ToastProvider>
                <KundenFormular kunde={{ ...KUNDE, id: 0, kundennummer: '', anrede: '' }} isCreating onSave={vi.fn()} onCancel={vi.fn()} onBestehendenOeffnen={vi.fn()} />
            </ToastProvider>
        );
        expect(screen.getByRole('radio', { name: /Privatkunde/ })).toHaveAttribute('aria-checked', 'true');
        await user.click(screen.getByRole('radio', { name: /Firma/ }));
        expect(screen.getByText('Firma', { selector: 'span.truncate' })).toBeInTheDocument();
    });
});

describe('KundenFormular – Skonto', () => {
    const MIT_SKONTO: KundeDetail = { ...KUNDE, skontoRegel: 'EIGENES', skontoProzent: 3, skontoTage: 7 };

    it('speichert eigene Werte, wenn sie je Kunde einstellbar sind', async () => {
        skontoVorgabe = { modus: 'JE_KUNDE', prozent: 2, tage: 10 };
        const user = userEvent.setup();
        const onSave = renderFormular(MIT_SKONTO);
        const tage = await screen.findByLabelText('Tage für Skonto');
        await user.clear(tage);
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(screen.getByText('Trag beim Skonto Prozent und Tage ein.')).toBeInTheDocument();
        expect(gespeichert).toHaveLength(0);
        await user.type(tage, '14');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onSave).toHaveBeenCalled());
        expect(gespeichert[0]).toMatchObject({ skontoRegel: 'EIGENES', skontoProzent: 3, skontoTage: 14 });
    });

    it.each(['AUS', 'FUER_ALLE'])('schickt bei %s kein Skonto mit, sonst käme eine Ablehnung', async modus => {
        skontoVorgabe = { modus, prozent: 2, tage: 10 };
        const user = userEvent.setup();
        const onSave = renderFormular(MIT_SKONTO);
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onSave).toHaveBeenCalled());
        expect(Object.keys(gespeichert[0]).filter(feld => feld.startsWith('skonto'))).toEqual([]);
    });
});

describe('KundenFormular – Ladezustand', () => {
    it('sperrt den Knopf und zeigt „Speichert …“, solange gespeichert wird', async () => {
        const user = userEvent.setup();
        vi.stubGlobal('fetch', vi.fn(() => new Promise(() => {})));
        renderFormular({ ...KUNDE });
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByRole('button', { name: 'Speichert …' })).toBeDisabled();
    });
});
