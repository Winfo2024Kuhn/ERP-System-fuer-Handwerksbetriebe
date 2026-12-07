import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { SammelZuordnenDialog } from './SammelZuordnenDialog';

const HEUTE = new Date(2026, 11, 15); // 15.12.2026
const VORSCHLAG = {
    kiVerfuegbar: true, seitenGesamt: 6, monat: 11, jahr: 2026, hinweis: null,
    zuordnungen: [
        { mitarbeiterId: 7, gefundenerName: 'Max Mustermann', seiten: '1', bruttolohn: 2879.8, schonVorhanden: false },
        { mitarbeiterId: null, gefundenerName: 'Erika Musterfrau', seiten: '2-3', bruttolohn: 603, schonVorhanden: false },
        { mitarbeiterId: 9, gefundenerName: 'Moritz Muster', seiten: '4', bruttolohn: 1200, schonVorhanden: true },
    ],
};

type Aufruf = { url: string; init?: RequestInit };
let aufrufe: Aufruf[];
let speichernAntwort: { status: number; body: unknown };
let vorschlaege: { antworte: (body: unknown) => void }[];

beforeEach(() => {
    aufrufe = [];
    vorschlaege = [];
    speichernAntwort = { status: 201, body: [] };
    let blobNr = 0;
    URL.createObjectURL = vi.fn(() => `blob:http://localhost/pdf-${++blobNr}`);
    URL.revokeObjectURL = vi.fn();
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, init });
        if (url === '/api/mitarbeiter') {
            return Promise.resolve(new Response(JSON.stringify([
                { id: 7, vorname: 'Max', nachname: 'Mustermann', aktiv: true },
                { id: 8, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true },
                { id: 9, vorname: 'Moritz', nachname: 'Muster', aktiv: true },
                { id: 12, vorname: 'Erika', nachname: 'Alt', aktiv: false },
            ]), { status: 200 }));
        }
        if (url === '/api/lohnabrechnungen/sammel/vorschlag') {
            return new Promise<Response>((resolve, reject) => {
                init?.signal?.addEventListener('abort', () => reject(new DOMException('abgebrochen', 'AbortError')));
                vorschlaege.push({ antworte: body => resolve(new Response(JSON.stringify(body), { status: 200 })) });
            });
        }
        return Promise.resolve(new Response(JSON.stringify(speichernAntwort.body), { status: speichernAntwort.status }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

function zeichne() {
    const onGespeichert = vi.fn();
    const onSchliessen = vi.fn();
    const ergebnis = render(<ToastProvider><SammelZuordnenDialog heute={HEUTE} onGespeichert={onGespeichert} onSchliessen={onSchliessen} /></ToastProvider>);
    return { onGespeichert, onSchliessen, ...ergebnis };
}

const dialog = () => screen.getByRole('dialog', { name: 'Sammel-PDF zuordnen' });
const ablegen = () => fireEvent.drop(dialog(), {
    dataTransfer: { types: ['Files'], files: [new File(['%PDF'], 'sammel-november.pdf', { type: 'application/pdf' })] },
});
const zeile = (nr: number) => screen.getByRole('group', { name: `Zeile ${nr}` });
const speichernKnopf = () => screen.getByRole('button', { name: /Lohnabrechnung(en)? speichern$/ });
async function legeAbUndAntworte(body: unknown = VORSCHLAG) {
    ablegen();
    expect(await screen.findByText('KI liest die PDF …')).toBeVisible();
    await act(async () => vorschlaege[0].antworte(body));
}

describe('SammelZuordnenDialog', () => {
    it('sagt vor dem Ablegen, dass die KI die PDF liest, und sperrt Speichern ohne PDF', () => {
        zeichne();
        expect(dialog()).toBeVisible();
        expect(screen.getByText(/Zum Auslesen geht die PDF an die KI\./)).toBeVisible();
        expect(speichernKnopf()).toBeDisabled();
        expect(speichernKnopf()).toHaveAttribute('title', 'Bitte zuerst die Sammel-PDF ablegen.');
    });

    it('übernimmt Monat und Zeilen aus dem Vorschlag, lässt Vorhandene weg und speichert alle zusammen', async () => {
        const { onGespeichert, onSchliessen } = zeichne();
        await legeAbUndAntworte();
        expect(screen.getByRole('combobox', { name: 'Monat' })).toHaveTextContent('November');
        expect(within(zeile(1)).getByRole('combobox', { name: 'Mitarbeiter' })).toHaveTextContent('Max Mustermann');
        expect(within(zeile(1)).getByRole('textbox', { name: 'Seiten' })).toHaveValue('1');
        expect(within(zeile(1)).getByRole('textbox', { name: 'Bruttolohn in €' })).toHaveValue('2.879,80');
        expect(within(zeile(1)).getByText('Vorschlag der KI. Bitte prüfen.')).toBeVisible();
        // Den Namen aus der PDF immer zeigen, damit man die Zuordnung prüfen kann.
        expect(within(zeile(1)).getByText('In der PDF: Max Mustermann')).toBeVisible();
        expect(within(zeile(3)).getByText('In der PDF: Moritz Muster')).toBeVisible();
        expect(within(zeile(2)).getByText('In der PDF: Erika Musterfrau. Bitte Mitarbeiter wählen.')).toBeVisible();
        expect(within(zeile(3)).getByText('Moritz Muster hat für November schon eine Lohnabrechnung und wird nicht gespeichert.')).toBeVisible();
        expect(speichernKnopf()).toHaveAttribute('title', 'Bitte für Erika Musterfrau einen Mitarbeiter wählen.');

        await userEvent.click(within(zeile(2)).getByRole('combobox', { name: 'Mitarbeiter' }));
        await userEvent.click(screen.getByRole('option', { name: 'Erika Musterfrau' }));
        expect(speichernKnopf()).toHaveTextContent('2 Lohnabrechnungen speichern');
        await userEvent.click(speichernKnopf());

        expect(await screen.findByText('2 Lohnabrechnungen für November 2026 gespeichert.')).toBeVisible();
        const post = aufrufe.find(a => a.url === '/api/lohnabrechnungen/sammel');
        const form = post?.init?.body as FormData;
        expect(JSON.parse(form.get('zuordnungen') as string)).toEqual([
            { mitarbeiterId: 7, seiten: '1', bruttolohn: 2879.8 },
            { mitarbeiterId: 8, seiten: '2-3', bruttolohn: 603 },
        ]);
        expect(form.get('monat')).toBe('11');
        expect(onGespeichert).toHaveBeenCalledTimes(1);
        expect(onSchliessen).toHaveBeenCalledTimes(1);
    });

    it('bietet ausgeschiedene Mitarbeiter als eigene Gruppe unter den aktiven an', async () => {
        zeichne();
        await legeAbUndAntworte();
        await userEvent.click(within(zeile(2)).getByRole('combobox', { name: 'Mitarbeiter' }));
        const gruppe = screen.getByRole('group', { name: 'Ausgeschieden' });
        expect(within(gruppe).getAllByRole('option').map(o => o.textContent)).toEqual(['Erika Alt']);
        const alle = screen.getAllByRole('option').map(o => o.textContent);
        expect(alle.indexOf('Erika Alt')).toBe(alle.length - 1);
        await userEvent.click(screen.getByRole('option', { name: 'Erika Alt' }));
        expect(within(zeile(2)).getByRole('combobox', { name: 'Mitarbeiter' })).toHaveTextContent('Erika Alt');
        expect(speichernKnopf()).toHaveTextContent('2 Lohnabrechnungen speichern');
    });

    it('bleibt bei einer Ablehnung des Servers offen und zeigt seine Meldung', async () => {
        speichernAntwort = { status: 409, body: { message: 'Für Max Mustermann gibt es im November 2026 schon eine Lohnabrechnung.' } };
        const { onSchliessen } = zeichne();
        await legeAbUndAntworte({ ...VORSCHLAG, zuordnungen: [VORSCHLAG.zuordnungen[0]] });
        await userEvent.click(speichernKnopf());
        expect(await screen.findByText('Für Max Mustermann gibt es im November 2026 schon eine Lohnabrechnung.')).toBeVisible();
        expect(onSchliessen).not.toHaveBeenCalled();
        expect(dialog()).toBeVisible();
    });

    it('meldet doppelt vergebene Seiten an der Zeile und sperrt Speichern', async () => {
        zeichne();
        await legeAbUndAntworte({ ...VORSCHLAG, zuordnungen: [VORSCHLAG.zuordnungen[0], { ...VORSCHLAG.zuordnungen[1], mitarbeiterId: 8, seiten: '1-2' }] });
        expect(within(zeile(2)).getByText('Seite 1 ist zwei Mitarbeitern zugeordnet.')).toBeVisible();
        expect(speichernKnopf()).toBeDisabled();
    });

    it('springt in der Vorschau auf die erste Seite der gewählten Zeile', async () => {
        zeichne();
        await legeAbUndAntworte();
        await waitFor(() => expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/pdf-1#page=1'));
        await userEvent.click(within(zeile(2)).getByRole('textbox', { name: 'Seiten' }));
        expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/pdf-1#page=2');
    });

    it('fügt Zeilen hinzu und entfernt sie', async () => {
        zeichne();
        await legeAbUndAntworte({ ...VORSCHLAG, kiVerfuegbar: false, monat: null, jahr: null, hinweis: 'Ohne KI bitte die Zeilen selbst ausfüllen.', zuordnungen: [] });
        expect(screen.getByText('Ohne KI bitte die Zeilen selbst ausfüllen.')).toBeVisible();
        expect(screen.getAllByRole('group', { name: /^Zeile/ })).toHaveLength(1);
        await userEvent.click(screen.getByRole('button', { name: 'Zeile hinzufügen' }));
        expect(screen.getAllByRole('group', { name: /^Zeile/ })).toHaveLength(2);
        await userEvent.click(within(zeile(2)).getByRole('button', { name: 'Zeile entfernen' }));
        expect(screen.getAllByRole('group', { name: /^Zeile/ })).toHaveLength(1);
    });

    it('erklärt die Sammel-PDF per Info-Knopf', async () => {
        zeichne();
        await legeAbUndAntworte();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Sammel-PDF' }));
        const info = await screen.findByRole('dialog', { name: 'Sammel-PDF' });
        expect(within(info).getByText(/schneidet das Programm für jeden Mitarbeiter nur seine Seiten aus/)).toBeVisible();
        expect(within(info).getByText(/Gespeichert wird alles zusammen oder gar nichts\./)).toBeVisible();
    });
});
