import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { LohnabrechnungNachtragenDialog } from './LohnabrechnungNachtragenDialog';

const HEUTE = new Date(2026, 2, 15); // 15.03.2026
const MAX = { id: 4, name: 'Max Mustermann' };

type Aufruf = { url: string; init?: RequestInit };
let aufrufe: Aufruf[];
let postAntwort: { status: number; body?: unknown };
/** Offene Vorschlags-Anfragen; der Test beantwortet sie gezielt (auch in anderer Reihenfolge). */
let vorschlaege: { form: FormData; antworte: (status: number, body: unknown) => void }[];

const VORSCHLAG = {
    kiVerfuegbar: true, seitenGesamt: 12, seiten: '3-4', bruttolohn: 2879.8, monat: 3, jahr: 2026,
    gefundenerName: 'Max Mustermann', hinweis: null as string | null,
};

beforeEach(() => {
    aufrufe = [];
    vorschlaege = [];
    postAntwort = { status: 201, body: { id: 1 } };
    let blobNr = 0;
    URL.createObjectURL = vi.fn(() => `blob:http://localhost/pdf-${++blobNr}`);
    URL.revokeObjectURL = vi.fn();
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, init });
        if (url === '/api/lohnabrechnungen/vorschlag') {
            return new Promise<Response>((resolve, reject) => {
                init?.signal?.addEventListener('abort', () => reject(new DOMException('abgebrochen', 'AbortError')));
                vorschlaege.push({
                    form: init?.body as FormData,
                    antworte: (status, body) => resolve(new Response(JSON.stringify(body), { status })),
                });
            });
        }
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

function zeichneMitAbbau() {
    return render(
        <ToastProvider>
            <LohnabrechnungNachtragenDialog mitarbeiter={MAX} vorgabe={{ jahr: 2026, monat: 3 }} zeitraumFest heute={HEUTE}
                onGespeichert={vi.fn()} onSchliessen={vi.fn()} />
        </ToastProvider>,
    );
}

const speichernKnopf = () => screen.getByRole('button', { name: 'Lohnabrechnung speichern' });
const posts = () => aufrufe.filter(a => a.init?.method === 'POST' && a.url === '/api/lohnabrechnungen');
const pdf = (name = 'sammel-november.pdf') => new File(['%PDF'], name, { type: 'application/pdf' });
const ablegen = (datei: File) => fireEvent.drop(screen.getByRole('dialog'), { dataTransfer: { types: ['Files'], files: [datei] } });
const bruttoFeld = () => screen.getByRole('textbox', { name: 'Bruttolohn in €' });
const seitenFeld = () => screen.getByRole('textbox', { name: 'Seiten für diesen Mitarbeiter' });
async function beantworte(nr: number, body: unknown, status = 200) {
    await act(async () => { vorschlaege[nr].antworte(status, body); });
}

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

    it('nimmt nur PDFs an: Meldung am Feld und als Toast', async () => {
        zeichne();
        const eingabe = screen.getByLabelText('PDF der Lohnabrechnung auswählen');
        await userEvent.upload(eingabe, new File(['x'], 'foto.jpg', { type: 'image/jpeg' }), { applyAccept: false });
        // einmal am Feld, einmal als Toast
        expect(screen.getAllByText('Bitte eine PDF-Datei auswählen.')).toHaveLength(2);
        expect(screen.getByRole('button', { name: 'PDF auswählen' })).toBeVisible();
        expect(vorschlaege).toHaveLength(0);
    });

    it('zeigt beim Ablegen die PDF daneben, lässt die KI lesen und speichert Vorschlag samt Seiten', async () => {
        zeichne();
        expect(screen.getByText('PDF hierher ziehen')).toBeVisible();
        expect(screen.getByText(/Zum Auslesen geht die PDF an die KI\./)).toBeVisible();
        expect(screen.queryByRole('textbox', { name: 'Seiten für diesen Mitarbeiter' })).toBeNull();

        ablegen(pdf());

        expect(await screen.findByText('KI liest die PDF …')).toBeVisible();
        expect(speichernKnopf()).toBeDisabled();
        expect(speichernKnopf()).toHaveAttribute('title', 'Die KI liest die PDF noch. Bitte kurz warten.');
        expect(screen.getByText('sammel-november.pdf')).toBeVisible();
        expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/pdf-1');
        expect(vorschlaege).toHaveLength(1);
        expect(vorschlaege[0].form.get('mitarbeiterId')).toBe('4');
        expect(vorschlaege[0].form.get('jahr')).toBe('2026');
        expect(vorschlaege[0].form.get('monat')).toBe('3');

        await beantworte(0, VORSCHLAG);

        expect(bruttoFeld()).toHaveValue('2.879,80');
        expect(seitenFeld()).toHaveValue('3-4');
        expect(screen.getByText('von 12 Seiten')).toBeVisible();
        expect(screen.getAllByText('Vorschlag der KI. Bitte prüfen.')).toHaveLength(2);
        expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/pdf-1#page=3');
        expect(speichernKnopf()).toBeEnabled();

        await userEvent.clear(bruttoFeld());
        await userEvent.type(bruttoFeld(), '2.879,90');
        expect(screen.getAllByText('Vorschlag der KI. Bitte prüfen.')).toHaveLength(1);

        await userEvent.click(speichernKnopf());
        expect(await screen.findByText('Lohnabrechnung für Max Mustermann, März 2026 gespeichert.')).toBeVisible();
        const form = posts()[0].init?.body as FormData;
        expect(form.get('bruttolohn')).toBe('2879.90');
        expect(form.get('seiten')).toBe('3-4');
        expect((form.get('datei') as File).name).toBe('sammel-november.pdf');
    });

    it('überschreibt keine selbst eingetragenen Werte und zeigt den Hinweis der KI im Dialog', async () => {
        zeichne();
        await userEvent.type(bruttoFeld(), '3000');
        ablegen(pdf());
        await beantworte(0, { ...VORSCHLAG, hinweis: 'Die Abrechnung ist laut PDF für Februar 2026. Bitte Monat prüfen.' });

        expect(bruttoFeld()).toHaveValue('3000');
        expect(seitenFeld()).toHaveValue('3-4');
        expect(screen.getAllByText('Vorschlag der KI. Bitte prüfen.')).toHaveLength(1);
        expect(screen.getByText('Die Abrechnung ist laut PDF für Februar 2026. Bitte Monat prüfen.')).toBeVisible();
    });

    it('verwirft die späte Antwort zu einer inzwischen ersetzten PDF', async () => {
        zeichne();
        ablegen(pdf('alt.pdf'));
        await screen.findByText('alt.pdf');
        ablegen(pdf('neu.pdf'));
        await screen.findByText('neu.pdf');
        expect(vorschlaege).toHaveLength(2);

        await beantworte(1, { ...VORSCHLAG, seiten: '5', bruttolohn: 3100 });
        await beantworte(0, VORSCHLAG);

        expect(seitenFeld()).toHaveValue('5');
        expect(bruttoFeld()).toHaveValue('3.100,00');
    });

    it('bleibt bei einem Fehler der KI bedienbar: Toast, Hinweis, selbst eintragen', async () => {
        zeichne();
        ablegen(pdf());
        await beantworte(0, { message: 'Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.' }, 400);

        expect(screen.getAllByText('Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.')).toHaveLength(2);
        expect(screen.queryByText('KI liest die PDF …')).toBeNull();
        await userEvent.type(bruttoFeld(), '3000');
        expect(speichernKnopf()).toBeEnabled();
    });

    it('bricht die laufende KI-Anfrage ab, wenn der Dialog zugeht', async () => {
        const { unmount } = zeichneMitAbbau();
        ablegen(pdf());
        await screen.findByText('KI liest die PDF …');
        const signal = aufrufe.find(a => a.url === '/api/lohnabrechnungen/vorschlag')?.init?.signal;
        expect(signal?.aborted).toBe(false);
        unmount();
        expect(signal?.aborted).toBe(true);
    });

    it('fragt die KI erst, wenn ein Mitarbeiter gewählt ist', async () => {
        zeichne({ mitarbeiter: undefined, zeitraumFest: false, vorgabe: { jahr: 2026, monat: 2 } });
        const auswahl = screen.getByRole('combobox', { name: 'Mitarbeiter' });
        await waitFor(() => expect(auswahl).toBeEnabled());
        ablegen(pdf());
        await screen.findByText('sammel-november.pdf');
        expect(vorschlaege).toHaveLength(0);

        await userEvent.click(auswahl);
        await userEvent.click(screen.getByRole('option', { name: 'Max Mustermann' }));
        await waitFor(() => expect(vorschlaege).toHaveLength(1));
        await beantworte(0, VORSCHLAG);
        // Monat aus der PDF übernommen, weil der Zeitraum frei und unberührt war
        expect(screen.getByRole('combobox', { name: 'Monat' })).toHaveTextContent('März');
    });

    it('prüft die Seiten vor dem Senden', async () => {
        zeichne();
        ablegen(pdf());
        await beantworte(0, VORSCHLAG);
        await userEvent.clear(seitenFeld());
        await userEvent.type(seitenFeld(), '3-14');
        await userEvent.click(speichernKnopf());
        expect(screen.getByText('Seite 14 gibt es in der PDF nicht. Sie hat 12 Seiten.')).toBeVisible();
        expect(posts()).toHaveLength(0);
    });

    it('verlangt bei einer PDF mit mehreren Seiten die Seiten des Mitarbeiters', async () => {
        zeichne();
        ablegen(pdf());
        await beantworte(0, { ...VORSCHLAG, kiVerfuegbar: false, seiten: null, bruttolohn: null, hinweis: 'Ohne KI bitte Seiten und Bruttolohn selbst eintragen.' });
        await userEvent.type(bruttoFeld(), '3000');
        expect(speichernKnopf()).toBeDisabled();
        expect(speichernKnopf()).toHaveAttribute('title', 'Bitte die Seiten für Max Mustermann angeben.');
        await userEvent.type(seitenFeld(), '2');
        expect(speichernKnopf()).toBeEnabled();
    });

    it('lässt die Seiten bei einer einseitigen PDF frei', async () => {
        zeichne();
        ablegen(pdf());
        await beantworte(0, { ...VORSCHLAG, seitenGesamt: 1, seiten: null });
        expect(seitenFeld()).toHaveValue('');
        expect(speichernKnopf()).toBeEnabled();
    });

    it('nimmt die PDF wieder weg und mit ihr Seiten und Vorschlag', async () => {
        zeichne();
        ablegen(pdf());
        await beantworte(0, VORSCHLAG);
        await userEvent.click(screen.getByRole('button', { name: 'PDF entfernen' }));
        expect(screen.getByText('PDF hierher ziehen')).toBeVisible();
        expect(screen.queryByRole('textbox', { name: 'Seiten für diesen Mitarbeiter' })).toBeNull();
        expect(bruttoFeld()).toHaveValue('');
        expect(screen.queryByText('Vorschlag der KI. Bitte prüfen.')).toBeNull();
    });

    it('erklärt Seiten und den Vorschlag der KI per Info-Knopf', async () => {
        zeichne();
        ablegen(pdf());
        await beantworte(0, VORSCHLAG);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Seiten' }));
        expect(await screen.findByText(/schneidet das Programm genau diese Seiten aus der PDF aus/)).toBeVisible();
        expect(screen.getByText(/den Knopf „Sammel-PDF zuordnen“/)).toBeVisible();
        expect(screen.queryByText(/Leer lassen heißt/)).toBeNull();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Vorschlag der KI' }));
        const info = await screen.findByRole('dialog', { name: 'Vorschlag der KI' });
        expect(within(info).getByText(/Lohnabrechnungen auslesen/)).toBeVisible();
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
