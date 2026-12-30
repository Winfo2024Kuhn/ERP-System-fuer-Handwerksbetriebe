import { fireEvent, render as rtlRender, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from './ui/toast';
import { Dialog } from './ui/dialog';
import { EmailComposeForm } from './EmailComposeForm';

/**
 * Fenster des Formulars (Vorschau, Rückfragen, Projekt-Dateien) in einem umgebenden Dialog,
 * wie im E-Mail-Reiter: Name, Anfangsfokus, Escape schließt nur die oberste Ebene, Fokus
 * zurück zum Auslöser. Alle Daten sind Dummy-Daten (DSGVO).
 */
vi.mock('../lib/bildKomprimierung', () => ({
    komprimiereBildFuerEmail: async (datei: File) => datei,
    komprimiereBilderFuerEmail: async (dateien: File[]) => dateien,
}));
vi.mock('./ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: ({ url }: { url: string }) => <p>PDF {url}</p> }));

let gesendet: string[];
let adresseSpeichern: Promise<Response>;

beforeEach(() => {
    gesendet = [];
    adresseSpeichern = Promise.resolve(new Response('{}'));
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const pfad = String(input).split('?')[0];
        if (init?.method === 'POST') gesendet.push(pfad);
        if (pfad === '/api/kunden/5/emails' && init?.method === 'POST') return adresseSpeichern;
        const body = pfad === '/api/emails/absender-postfaecher'
            ? [{ id: 3, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: true, hauptpostfach: true }]
            : pfad === '/api/email/signatures/default' ? { html: '<p>Viele Grüße<br>Max Mustermann</p>' }
            : pfad === '/api/emails/send' ? { id: 900 }
            : pfad.startsWith('/api/emails/drafts') ? { id: 55 } : [];
        return new Response(JSON.stringify(body), { headers: { 'Content-Type': 'application/json' } });
    }));
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:vorschau'), revokeObjectURL: vi.fn() }));
});

afterEach(() => vi.unstubAllGlobals());

type Formular = Partial<React.ComponentProps<typeof EmailComposeForm>>;

function oeffne(props: Formular = {}) {
    const aussen = vi.fn();
    const onClose = vi.fn();
    rtlRender(
        <ToastProvider>
            <Dialog open onOpenChange={aussen} aria-label="Verlauf">
                <EmailComposeForm onClose={onClose} initialRecipient="max@example.org" initialSubject="Geländer" {...props} />
            </Dialog>
        </ToastProvider>,
    );
    return { aussen, onClose, user: userEvent.setup() };
}

const senden = () => screen.getByRole('button', { name: /E-Mail senden/ });
/** Klick auf die dunkle Fläche neben dem Fenster. */
const daneben = (fenster: HTMLElement) => fenster.parentElement!;

describe('EmailComposeForm – Vorschau der Anhänge', () => {
    it.each([
        ['angebot.pdf', 'application/pdf'],
        ['foto.png', 'image/png'],
    ])('%s: eigenes Fenster mit Dateinamen, Escape schließt nur dieses und der Fokus kehrt zurück', async (name, type) => {
        const { user, aussen } = oeffne({ initialAttachments: [new File(['x'], name, { type })] });
        const ausloeser = await screen.findByRole('button', { name: `Vorschau für ${name}` });
        await user.click(ausloeser);
        expect(screen.getByRole('dialog', { name })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Vorschau schließen' })).toHaveFocus();

        await user.keyboard('{Escape}');
        expect(screen.queryByRole('dialog', { name })).toBeNull();
        expect(aussen).not.toHaveBeenCalled();
        await waitFor(() => expect(ausloeser).toHaveFocus());
    });

    it('gesperrter Anhang: weder Vorschau noch Herunterladen, eigene Datei daneben bleibt ansehbar', async () => {
        const rechnung = new File(['%PDF'], 'rechnung.pdf', { type: 'application/pdf' });
        const { user } = oeffne({ initialAttachments: [rechnung], anhangVorschauGesperrt: 'Erst nach dem Senden.' });
        await user.upload(document.querySelector<HTMLInputElement>('input[type="file"]')!,
            new File(['%PDF'], 'plan.pdf', { type: 'application/pdf' }));

        await user.click(await screen.findByRole('button', { name: 'Vorschau für plan.pdf' }));
        expect(screen.getByRole('dialog', { name: 'plan.pdf' })).toBeInTheDocument();
        await user.keyboard('{Escape}');
        expect(screen.getByRole('button', { name: 'rechnung.pdf entfernen' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /PDF-Vorschau öffnen|Vorschau für rechnung|Herunterladen|Neuer Tab/ })).toBeNull();
    });
});

describe('EmailComposeForm – Rückfrage vor dem Senden', () => {
    const FRAGE = 'Kein Projekt und keine Anfrage verknüpft';

    it('Hauptknopf hat den Fokus; Escape bricht nur die Rückfrage ab', async () => {
        const { user, aussen } = oeffne({ zuordnungWaehlbar: true });
        await user.click(senden());
        await screen.findByRole('dialog', { name: FRAGE });
        expect(screen.getByRole('button', { name: 'Projekt oder Anfrage auswählen' })).toHaveFocus();

        await user.keyboard('{Escape}');
        expect(screen.queryByRole('dialog', { name: FRAGE })).toBeNull();
        expect(aussen).not.toHaveBeenCalled();
        await waitFor(() => expect(senden()).toHaveFocus());
        expect(gesendet).not.toContain('/api/emails/send');
    });

    it('Klick daneben bricht ab, Klick ins Fenster nicht', async () => {
        const { user } = oeffne({ zuordnungWaehlbar: true });
        await user.click(senden());
        const frage = await screen.findByRole('dialog', { name: FRAGE });
        await user.click(screen.getByText(/gehört bisher zu keinem Vorgang/));
        expect(frage).toBeInTheDocument();
        await user.click(daneben(frage));
        expect(screen.queryByRole('dialog', { name: FRAGE })).toBeNull();
        expect(gesendet).not.toContain('/api/emails/send');
    });

    it('„Lücke ausfüllen“ setzt den Fokus ins Textfeld, nicht zurück auf „Senden“', async () => {
        const { user } = oeffne();
        const nachricht = screen.getByRole('textbox', { name: 'Nachricht' });
        await waitFor(() => expect(nachricht).toHaveTextContent('Viele Grüße'));
        nachricht.innerHTML = '<p>Wir kommen am [Termin eintragen].</p>';
        fireEvent.input(nachricht);
        await user.click(senden());
        await user.click(await screen.findByRole('button', { name: 'Lücke ausfüllen' }));
        await waitFor(() => expect(nachricht).toHaveFocus());
        await new Promise(fertig => setTimeout(fertig, 0));
        expect(nachricht).toHaveFocus();
        expect(String(window.getSelection())).toBe('[Termin eintragen]');
    });

    it('„Projekt oder Anfrage auswählen“ stellt den Fokus ins Suchfeld', async () => {
        const { user } = oeffne({ zuordnungWaehlbar: true });
        await user.click(senden());
        await user.click(await screen.findByRole('button', { name: 'Projekt oder Anfrage auswählen' }));
        await new Promise(fertig => setTimeout(fertig, 0));
        expect(screen.getByPlaceholderText(/^Suchen/)).toHaveFocus();
    });
});

describe('EmailComposeForm – zwei Rückfragen hintereinander', () => {
    async function mitLuecke() {
        const { user } = oeffne({ zuordnungWaehlbar: true });
        const nachricht = screen.getByRole('textbox', { name: 'Nachricht' });
        await waitFor(() => expect(nachricht).toHaveTextContent('Viele Grüße'));
        nachricht.innerHTML = '<p>Wir kommen am [Termin eintragen].</p>';
        fireEvent.input(nachricht);
        await user.click(senden());
        await screen.findByRole('dialog', { name: 'Da fehlt noch etwas' });
        return user;
    }
    const ZWEITE = 'Kein Projekt und keine Anfrage verknüpft';

    it('stellt den Fokus bei der zweiten Frage auf den Hauptknopf und danach zurück auf „Senden“', async () => {
        const user = await mitLuecke();
        await user.click(screen.getByRole('button', { name: 'Trotzdem senden' }));
        await screen.findByRole('dialog', { name: ZWEITE });
        expect(screen.getByRole('button', { name: 'Projekt oder Anfrage auswählen' })).toHaveFocus();
        await user.keyboard('{Escape}');
        await waitFor(() => expect(senden()).toHaveFocus());
        expect(gesendet).not.toContain('/api/emails/send');
    });

    it('ein Doppelklick auf „Trotzdem senden“ beantwortet nur die erste Frage', async () => {
        const user = await mitLuecke();
        await user.dblClick(screen.getByRole('button', { name: 'Trotzdem senden' }));
        expect(await screen.findByRole('dialog', { name: ZWEITE })).toBeInTheDocument();
        expect(gesendet).not.toContain('/api/emails/send');
        // Ein neuer Klick zählt wieder.
        await user.click(document.body);
        await user.click(screen.getByRole('button', { name: 'Trotzdem senden' }));
        await waitFor(() => expect(gesendet).toContain('/api/emails/send'));
    });
});

describe('EmailComposeForm – Adresse speichern', () => {
    const FRAGE = 'E-Mail-Adresse speichern?';

    it('Hauptknopf hat den Fokus; Escape heißt „Nicht speichern“ und lässt den umgebenden Dialog stehen', async () => {
        const { user, aussen, onClose } = oeffne({ kundeId: 5 });
        await user.click(senden());
        const frage = await screen.findByRole('dialog', { name: FRAGE });
        expect(screen.getByRole('button', { name: 'Beim Kunden speichern' })).toHaveFocus();
        await user.click(daneben(frage));
        expect(frage).toBeInTheDocument();

        await user.keyboard('{Escape}');
        expect(onClose).toHaveBeenCalledTimes(1);
        expect(aussen).not.toHaveBeenCalled();
        expect(gesendet).not.toContain('/api/kunden/5/emails');
    });

    it('bleibt offen, solange gespeichert wird', async () => {
        let antworten: (antwort: Response) => void = () => undefined;
        adresseSpeichern = new Promise(fertig => { antworten = fertig; });
        const { user, onClose } = oeffne({ kundeId: 5 });
        await user.click(senden());
        await user.click(await screen.findByRole('button', { name: 'Beim Kunden speichern' }));
        await user.keyboard('{Escape}');
        expect(screen.getByRole('dialog', { name: FRAGE })).toBeInTheDocument();
        expect(onClose).not.toHaveBeenCalled();
        antworten(new Response('{}'));
        await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1));
    });
});

describe('EmailComposeForm – Dateien aus dem Vorgang', () => {
    it.each([
        ['Projekt', { projektId: 41 }],
        ['Anfrage', { anfrageId: 42 }],
    ])('%s: Fenster mit Namen, Escape schließt nur dieses und der Fokus kehrt zurück', async (art, bezug) => {
        const { user, aussen } = oeffne(bezug);
        const ausloeser = await screen.findByRole('button', { name: `Dateien aus ${art} hinzufügen` });
        await user.click(ausloeser);
        const fenster = screen.getByRole('dialog', { name: `${art}-Dateien` });
        expect(fenster).toContainElement(document.activeElement as HTMLElement);
        await user.keyboard('{Escape}');
        expect(screen.queryByRole('dialog', { name: `${art}-Dateien` })).toBeNull();
        expect(aussen).not.toHaveBeenCalled();
        await waitFor(() => expect(ausloeser).toHaveFocus());
    });
});
