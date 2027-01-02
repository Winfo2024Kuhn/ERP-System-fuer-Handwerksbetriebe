import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { KundeAnlegenForm } from './KundeAnlegenForm';
import { ToastProvider } from './ui/toast';
import { LEITWEG_FEHLER } from '../lib/kundenSteuerAngaben';

// DSGVO: ausschließlich Dummy-Daten in Tests.

/** Was das Formular an POST /api/kunden geschickt hat. */
let gesendet: Record<string, unknown>[];
let skontoVorgabe: unknown;
let postAntwort: { status: number; body: unknown } | null;

function antwort(body: unknown, status = 200) {
    return Promise.resolve({
        ok: status >= 200 && status < 300,
        status,
        json: () => Promise.resolve(body),
    });
}

beforeEach(() => {
    gesendet = [];
    postAntwort = null;
    skontoVorgabe = { modus: 'AUS', prozent: null, tage: null };
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/kunden/next-kundennummer') return antwort({ kundennummer: 'K-2001' });
        if (url === '/api/firma/skonto') return antwort(skontoVorgabe);
        if (url.startsWith('/api/kunden/duplikat-check')) return antwort({ duplikate: [], harterTreffer: false });
        if (url === '/api/kunden' && init?.method === 'POST') {
            gesendet.push(JSON.parse(String(init.body)));
            if (postAntwort) return antwort(postAntwort.body, postAntwort.status);
            return antwort({ id: 77, kundennummer: 'K-2001', name: 'Max Mustermann' }, 201);
        }
        return antwort([]);
    }));
});

afterEach(() => {
    vi.unstubAllGlobals();
});

function zeigeFormular(onSuccess = vi.fn()) {
    render(<ToastProvider><KundeAnlegenForm onSuccess={onSuccess} onBack={vi.fn()} /></ToastProvider>);
    return onSuccess;
}

/** Name und Adresse ausfüllen – das Telefon-Feld bekommt dabei die Ortsvorwahl vorgeschlagen. */
async function fuelleKundeAus() {
    const onSuccess = vi.fn();
    zeigeFormular(onSuccess);
    fireEvent.change(screen.getByLabelText('Kundenname *'), { target: { value: 'Max Mustermann' } });
    fireEvent.change(screen.getByLabelText('PLZ'), { target: { value: '97070' } });
    fireEvent.change(screen.getByLabelText('Ort'), { target: { value: 'Würzburg' } });
    const telefon = screen.getByPlaceholderText('0511 12 34 56');
    await waitFor(() => expect(telefon).toHaveValue('0931 '));
    return { telefon, onSuccess };
}

describe('KundeAnlegenForm – vorgeschlagene Ortsvorwahl', () => {
    it('speichert eine unberührte Vorwahl nicht als Telefonnummer', async () => {
        const { onSuccess } = await fuelleKundeAus();

        await userEvent.click(screen.getByRole('button', { name: 'Kunde speichern' }));

        await waitFor(() => expect(onSuccess).toHaveBeenCalled());
        expect(gesendet).toHaveLength(1);
        expect(gesendet[0].telefon).toBeNull();
        expect(gesendet[0].mobiltelefon).toBeNull();
    });

    it('speichert eine ergänzte Nummer unverändert', async () => {
        const { telefon, onSuccess } = await fuelleKundeAus();
        fireEvent.change(telefon, { target: { value: '0931 123456' } });

        await userEvent.click(screen.getByRole('button', { name: 'Kunde speichern' }));

        await waitFor(() => expect(onSuccess).toHaveBeenCalled());
        expect(gesendet[0].telefon).toBe('0931 123456');
    });
});

describe('KundeAnlegenForm – Zahlungsziel', () => {
    it('übernimmt ein frei eingetipptes Zahlungsziel', async () => {
        const { onSuccess } = await fuelleKundeAus();
        const feld = screen.getByLabelText('Zahlungsziel (Tage)');
        fireEvent.change(feld, { target: { value: '' } });
        expect(feld).toHaveValue('');
        fireEvent.change(feld, { target: { value: '30' } });

        await userEvent.click(screen.getByRole('button', { name: 'Kunde speichern' }));

        await waitFor(() => expect(onSuccess).toHaveBeenCalled());
        expect(gesendet[0].zahlungsziel).toBe(30);
    });

    it('legt mit leerem Zahlungsziel nichts an', async () => {
        const { onSuccess } = await fuelleKundeAus();
        fireEvent.change(screen.getByLabelText('Zahlungsziel (Tage)'), { target: { value: '' } });

        await userEvent.click(screen.getByRole('button', { name: 'Kunde speichern' }));

        expect(await screen.findByText('Das Zahlungsziel muss zwischen 1 und 365 Tagen liegen.')).toBeInTheDocument();
        expect(onSuccess).not.toHaveBeenCalled();
        expect(gesendet).toHaveLength(0);
    });
});

describe('KundeAnlegenForm – Kundenart', () => {
    it('legt ohne Auswahl einen Privatkunden ohne USt-IdNr. und Leitweg-ID an', async () => {
        const { onSuccess } = await fuelleKundeAus();
        expect(screen.getByRole('radio', { name: /Privatkunde/ })).toHaveAttribute('aria-checked', 'true');
        expect(screen.queryByLabelText('Leitweg-ID')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', { name: 'Kunde speichern' }));

        await waitFor(() => expect(onSuccess).toHaveBeenCalled());
        expect(gesendet[0]).toMatchObject({ kundenart: 'PRIVAT', ustIdNr: null, leitwegId: null });
    });

    it('legt einen öffentlichen Auftraggeber mit Leitweg-ID und Anrede „Firma“ an', async () => {
        const user = userEvent.setup();
        const onSuccess = zeigeFormular();
        await user.click(screen.getByRole('radio', { name: /Öffentlicher Auftraggeber/ }));
        await user.type(screen.getByLabelText('Name der Behörde / Einrichtung *'), 'Stadt Musterstadt');
        await user.type(screen.getByLabelText('Leitweg-ID'), '04011000-1234512345-06');
        expect(screen.getByText('Firma', { selector: 'span.truncate' })).toBeInTheDocument();

        await user.click(screen.getByRole('button', { name: 'Kunde speichern' }));

        await waitFor(() => expect(onSuccess).toHaveBeenCalled());
        expect(gesendet[0]).toMatchObject({ kundenart: 'OEFFENTLICH', leitwegId: '04011000-1234512345-06', ustIdNr: null, anrede: 'FIRMA' });
    });

    it('schickt bei einer Firma die USt-IdNr. normalisiert und keine Leitweg-ID', async () => {
        const user = userEvent.setup();
        const onSuccess = zeigeFormular();
        await user.click(screen.getByRole('radio', { name: /Firma/ }));
        await user.type(screen.getByLabelText('Firmenname *'), 'Mustermann GmbH');
        await user.type(screen.getByLabelText('USt-IdNr.'), 'de 123 456 789');
        await user.click(screen.getByRole('button', { name: 'Kunde speichern' }));
        await waitFor(() => expect(onSuccess).toHaveBeenCalled());
        expect(gesendet[0]).toMatchObject({ kundenart: 'FIRMA', ustIdNr: 'DE123456789', leitwegId: null });
    });

    it('legt mit falscher Leitweg-ID nichts an und meldet es am Feld und per Toast', async () => {
        const user = userEvent.setup();
        const onSuccess = zeigeFormular();
        await user.click(screen.getByRole('radio', { name: /Öffentlicher Auftraggeber/ }));
        await user.type(screen.getByLabelText('Name der Behörde / Einrichtung *'), 'Stadt Musterstadt');
        await user.type(screen.getByLabelText('Leitweg-ID'), '04011000-1234512345-07');
        await user.click(screen.getByRole('button', { name: 'Kunde speichern' }));
        expect(await screen.findAllByText(LEITWEG_FEHLER)).toHaveLength(2);
        expect(gesendet).toHaveLength(0);
        expect(onSuccess).not.toHaveBeenCalled();
    });

    it('zeigt eine Ablehnung des Servers per Toast', async () => {
        const user = userEvent.setup();
        postAntwort = { status: 400, body: { status: 400, message: LEITWEG_FEHLER } };
        const onSuccess = zeigeFormular();
        await user.type(screen.getByLabelText('Kundenname *'), 'Max Mustermann');
        await user.click(screen.getByRole('button', { name: 'Kunde speichern' }));
        expect(await screen.findByRole('alert')).toHaveTextContent(LEITWEG_FEHLER);
        expect(onSuccess).not.toHaveBeenCalled();
    });
});

describe('KundeAnlegenForm – Skonto', () => {
    it('legt den Kunden mit „Kein Skonto“ an', async () => {
        skontoVorgabe = { modus: 'JE_KUNDE', prozent: 2, tage: 10 };
        const user = userEvent.setup();
        const onSuccess = zeigeFormular();
        await user.type(screen.getByLabelText('Kundenname *'), 'Max Mustermann');
        await user.click(await screen.findByRole('combobox', { name: 'Skonto' }));
        await user.click(screen.getByRole('option', { name: 'Kein Skonto' }));
        await user.click(screen.getByRole('button', { name: 'Kunde speichern' }));
        await waitFor(() => expect(onSuccess).toHaveBeenCalled());
        expect(gesendet[0]).toMatchObject({ skontoRegel: 'KEIN', skontoProzent: null, skontoTage: null });
    });
});

describe('KundeAnlegenForm – Ladezustand', () => {
    it('sperrt den Knopf und zeigt „Speichert …“, solange angelegt wird', async () => {
        const user = userEvent.setup();
        vi.stubGlobal('fetch', vi.fn((url: string) => (url === '/api/kunden'
            ? new Promise(() => {})
            : antwort({ kundennummer: 'K-2001', duplikate: [] }))));
        zeigeFormular();
        await user.type(screen.getByLabelText('Kundenname *'), 'Max Mustermann');
        await user.click(screen.getByRole('button', { name: 'Kunde speichern' }));
        expect(await screen.findByRole('button', { name: 'Speichert …' })).toBeDisabled();
    });
});

describe('KundeAnlegenForm – Ansprechpartner', () => {
    it('fragt keinen Ansprechpartner ab, sagt wohin er gehört und schickt keinen mit', async () => {
        const { onSuccess } = await fuelleKundeAus();
        expect(screen.queryByLabelText('Ansprechpartner')).not.toBeInTheDocument();
        expect(screen.getByText(/in der Kundenakte im Reiter „Ansprechpartner“/)).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Kunde speichern' }));
        await waitFor(() => expect(onSuccess).toHaveBeenCalled());
        expect(gesendet[0]).not.toHaveProperty('ansprechspartner');
    });
});
