import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { LohnabrechnungNachtragenDialog } from './LohnabrechnungNachtragenDialog';

const HEUTE = new Date(2026, 2, 15); // 15.03.2026
const MAX = { id: 4, name: 'Max Mustermann' };

type Aufruf = { url: string; init?: RequestInit };
let aufrufe: Aufruf[];
let postAntwort: { status: number; body?: unknown };

beforeEach(() => {
    aufrufe = [];
    postAntwort = { status: 201, body: { id: 1 } };
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, init });
        if (url === '/api/mitarbeiter') {
            return Promise.resolve(new Response(JSON.stringify([
                { id: 4, vorname: 'Max', nachname: 'Mustermann', aktiv: true },
                { id: 7, vorname: 'Erika', nachname: 'Ausgeschieden', aktiv: false },
            ]), { status: 200 }));
        }
        return Promise.resolve(new Response(JSON.stringify(postAntwort.body ?? {}), { status: postAntwort.status }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

function zeichne(props: Partial<Parameters<typeof LohnabrechnungNachtragenDialog>[0]> = {}) {
    const onGespeichert = vi.fn();
    const onSchliessen = vi.fn();
    render(
        <ToastProvider>
            <LohnabrechnungNachtragenDialog
                mitarbeiter={MAX} vorgabe={{ jahr: 2026, monat: 3 }} zeitraumFest heute={HEUTE}
                onGespeichert={onGespeichert} onSchliessen={onSchliessen} {...props}
            />
        </ToastProvider>,
    );
    return { onGespeichert, onSchliessen };
}

const speichernKnopf = () => screen.getByRole('button', { name: 'Lohnabrechnung speichern' });
const posts = () => aufrufe.filter(a => a.init?.method === 'POST');

describe('LohnabrechnungNachtragenDialog', () => {
    it('zeigt aus der Liste geöffnet Mitarbeiter und Monat fest und speichert den Bruttolohn', async () => {
        const { onGespeichert, onSchliessen } = zeichne();
        expect(screen.getByRole('dialog', { name: 'Lohnabrechnung nachtragen' })).toBeVisible();
        expect(screen.getByRole('combobox', { name: 'Mitarbeiter' })).toHaveTextContent('Max Mustermann');
        expect(screen.getByRole('combobox', { name: 'Mitarbeiter' })).toBeDisabled();
        expect(screen.getByRole('combobox', { name: 'Monat' })).toHaveTextContent('März');
        expect(screen.getByRole('combobox', { name: 'Monat' })).toBeDisabled();
        expect(speichernKnopf()).toBeDisabled();

        await userEvent.type(screen.getByRole('textbox', { name: 'Bruttolohn in €' }), '2.879,80');
        await userEvent.click(speichernKnopf());

        expect(await screen.findByText('Lohnabrechnung für Max Mustermann, März 2026 gespeichert.')).toBeVisible();
        const form = posts()[0].init?.body as FormData;
        expect(posts()[0].url).toBe('/api/lohnabrechnungen');
        expect(form.get('bruttolohn')).toBe('2879.80');
        expect(form.get('mitarbeiterId')).toBe('4');
        expect(form.get('monat')).toBe('3');
        expect(form.has('datei')).toBe(false);
        expect(onGespeichert).toHaveBeenCalledTimes(1);
        expect(onSchliessen).toHaveBeenCalledTimes(1);
    });

    it('erklärt den Bruttolohn per Info-Knopf', async () => {
        zeichne();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Bruttolohn' }));
        expect(await screen.findByText(/steht auf der Lohnabrechnung als Gesamtbrutto/)).toBeVisible();
        expect(screen.getByText('Der Lohn zählt ab sofort in der Erfolgsanalyse und im Stundensatz-Rechner mit.')).toBeVisible();
    });

    it('prüft den Betrag vor dem Senden und zeigt den Fehler am Feld', async () => {
        zeichne();
        await userEvent.type(screen.getByRole('textbox', { name: 'Bruttolohn in €' }), '12,345');
        await userEvent.click(speichernKnopf());
        expect(screen.getByRole('alert')).toHaveTextContent('Bitte den Bruttolohn mit höchstens zwei Nachkommastellen eingeben.');
        expect(posts()).toHaveLength(0);
    });

    it('zeigt die Meldung des Servers und behält die Eingaben', async () => {
        postAntwort = { status: 409, body: { message: 'Für März 2026 gibt es schon eine Lohnabrechnung.' } };
        const { onSchliessen } = zeichne();
        await userEvent.type(screen.getByRole('textbox', { name: 'Bruttolohn in €' }), '3000');
        await userEvent.click(speichernKnopf());
        expect(await screen.findByText('Für März 2026 gibt es schon eine Lohnabrechnung.')).toBeVisible();
        expect(screen.getByRole('textbox', { name: 'Bruttolohn in €' })).toHaveValue('3000');
        expect(speichernKnopf()).toBeEnabled();
        expect(onSchliessen).not.toHaveBeenCalled();
    });

    it('nimmt nur PDFs an und schickt die gewählte mit', async () => {
        zeichne();
        const eingabe = screen.getByLabelText('PDF der Lohnabrechnung auswählen');
        await userEvent.upload(eingabe, new File(['x'], 'foto.jpg', { type: 'image/jpeg' }), { applyAccept: false });
        expect(screen.getByRole('alert')).toHaveTextContent('Bitte eine PDF-Datei auswählen.');

        await userEvent.upload(eingabe, new File(['%PDF'], 'lohn-maerz.pdf', { type: 'application/pdf' }));
        expect(screen.getByText('lohn-maerz.pdf')).toBeVisible();
        expect(screen.queryByRole('alert')).toBeNull();

        await userEvent.type(screen.getByRole('textbox', { name: 'Bruttolohn in €' }), '3000');
        await userEvent.click(speichernKnopf());
        await waitFor(() => expect(posts()).toHaveLength(1));
        expect(((posts()[0].init?.body as FormData).get('datei') as File).name).toBe('lohn-maerz.pdf');
    });

    it('lässt ohne Vorgabe Mitarbeiter und Monat wählen, künftige Monate gesperrt', async () => {
        zeichne({ mitarbeiter: undefined, zeitraumFest: false, vorgabe: { jahr: 2026, monat: 2 } });
        const auswahl = screen.getByRole('combobox', { name: 'Mitarbeiter' });
        await waitFor(() => expect(auswahl).toBeEnabled());
        await userEvent.click(auswahl);
        expect(screen.getAllByRole('option').map(o => o.textContent)).toEqual(['Max Mustermann']);
        await userEvent.click(screen.getByRole('option', { name: 'Max Mustermann' }));

        await userEvent.click(screen.getByRole('combobox', { name: 'Monat' }));
        expect(screen.getByRole('option', { name: 'März' })).not.toHaveAttribute('aria-disabled', 'true');
        expect(screen.getByRole('option', { name: 'April' })).toHaveAttribute('aria-disabled', 'true');
        await userEvent.click(screen.getByRole('option', { name: 'Januar' }));

        await userEvent.type(screen.getByRole('textbox', { name: 'Bruttolohn in €' }), '1.500');
        await userEvent.click(speichernKnopf());
        expect(await screen.findByText('Lohnabrechnung für Max Mustermann, Januar 2026 gespeichert.')).toBeVisible();
        expect((posts()[0].init?.body as FormData).get('bruttolohn')).toBe('1500.00');
    });
});
