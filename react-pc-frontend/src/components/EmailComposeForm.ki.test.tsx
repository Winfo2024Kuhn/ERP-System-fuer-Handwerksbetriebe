import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from './ui/toast';
import { EmailComposeForm } from './EmailComposeForm';
import type { EmailComposeFormProps } from '../features/email/compose/emailComposeTypen';

/**
 * KI im Mailformular im Zusammenspiel: Vorlage bleibt außen vor, Zusammenhang geht mit,
 * Antwort-Vorschläge nur beim Antworten, offene Lücken halten das Senden auf.
 * DSGVO: nur Dummy-Daten.
 */
let anfragen: { url: string; body: Record<string, unknown> | null }[];
let kiAntwort: unknown;
/** Gesetzt: Die KI antwortet erst, wenn der Test sie auflöst. */
let kiWartet: Promise<Response> | null;

beforeEach(() => {
    anfragen = [];
    kiWartet = null;
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        anfragen.push({ url, body: typeof init?.body === 'string' ? JSON.parse(init.body) : null });
        if (url === '/api/email/beautify' && kiWartet) return kiWartet;
        const daten = url === '/api/email/beautify' || url === '/api/email/ki-antworten' ? kiAntwort
            : url.startsWith('/api/email/signatures') ? { html: '<p>Viele Grüße</p>' }
                : url.startsWith('/api/emails/drafts') ? { id: 55 } : /send|reply/.test(url) ? { id: 900 } : [];
        return new Response(JSON.stringify(daten), { status: 200 });
    }));
});
afterEach(() => vi.unstubAllGlobals());

const kiAnfrage = (url: string) => anfragen.find(a => a.url === url)?.body;
async function oeffne(props: Partial<EmailComposeFormProps>) {
    render(<ToastProvider><EmailComposeForm onClose={() => {}} initialRecipient="Erika Musterfrau <erika@example.org>" initialSubject="Termin" {...props} /></ToastProvider>);
    const editor = screen.getByRole('textbox', { name: 'Nachricht' });
    await waitFor(() => expect(editor).toHaveTextContent('Viele Grüße'));
    return editor;
}
const verbessere = async () => {
    await userEvent.click(screen.getByRole('button', { name: 'Text verbessern' }));
    await userEvent.click(await screen.findByRole('menuitem', { name: /Nur Rechtschreibung/ }));
};
const ANTWORT: Partial<EmailComposeFormProps> = {
    replyEmailId: 5, antwortPostfach: null, initialCc: ['chef@example.org'], replyQuote: '<div class="email-quote">Wann kommen Sie?</div>',
};

describe('EmailComposeForm – KI', () => {
    it('schickt Vorgang, Kunde und Empfänger als Bezug, aber keinen Text aus der Vorlage', async () => {
        kiAntwort = { body: '<div data-fest="1"></div><p>Wir kommen am Dienstag.</p>', fehlendePunkte: [] };
        const editor = await oeffne({ projektId: 41, projekt: { bauvorhaben: 'Balkon Musterweg' } as never, kundeId: 7, initialBody: '<p>Angebot anbei.</p>' });
        await verbessere();
        expect(await screen.findAllByText('Schreib erst etwas Eigenes dazu. Den Text aus der Vorlage ändert die KI nicht.')).toHaveLength(2);
        expect(kiAnfrage('/api/email/beautify')).toBeUndefined();

        editor.querySelector('.email-signature')!.insertAdjacentHTML('beforebegin', '<p>komen dienstag</p>');
        await verbessere();
        await waitFor(() => expect(editor).toHaveTextContent('Angebot anbei.Wir kommen am Dienstag.'));
        expect(kiAnfrage('/api/email/beautify')).toEqual({
            body: '<div data-fest="1"></div><p>komen dienstag</p>', context: null, stil: 'RECHTSCHREIBUNG',
            bezug: { projektId: 41, kundeId: 7, adressen: ['Erika Musterfrau <erika@example.org>'] },
        });
    });

    it.each([
        ['nach der Antwort', () => new Response(JSON.stringify({ body: '<p>Wir kommen am Dienstag.</p>', fehlendePunkte: [] }), { status: 200 }), 'Wir kommen am Dienstag.'],
        ['nach einem Fehler', () => new Response(null, { status: 502 }), 'komen dienstag'],
    ])('sperrt Feld und Leiste, solange die KI schreibt, und gibt sie %s wieder frei', async (_fall, antwort, erwartet) => {
        let antworte!: (r: Response) => void;
        kiWartet = new Promise(resolve => { antworte = resolve; });
        const editor = await oeffne({});
        const leiste = screen.getByRole('toolbar', { name: 'Formatierung' });
        editor.querySelector('.email-signature')!.insertAdjacentHTML('beforebegin', '<p>komen dienstag</p>');
        expect(editor.closest('[inert]')).toBeNull();

        await verbessere();
        await waitFor(() => expect(editor.closest('[inert]')).toHaveAttribute('aria-busy', 'true'));
        expect(leiste.closest('[inert]')).not.toBeNull();
        const senden = screen.getByRole('button', { name: /E-Mail senden/ });
        expect(senden).toBeDisabled();
        expect(senden).toHaveAccessibleDescription('Die KI schreibt noch.');

        antworte(antwort());
        await waitFor(() => expect(editor.closest('[inert]')).toBeNull());
        expect(leiste.closest('[inert]')).toBeNull();
        expect(senden).toBeEnabled();
        expect(editor).toHaveTextContent(erwartet);
    });

    it('zeigt „Rückgängig“ im Kopf, bis der Text zurückgeholt oder weitergeschrieben ist', async () => {
        kiAntwort = { body: '<p>Wir kommen am Dienstag.</p>', fehlendePunkte: [] };
        const editor = await oeffne({});
        const knopf = () => screen.queryAllByRole('button', { name: 'Rückgängig' }).find(k => !k.closest('[data-pc-toasts]'));
        editor.querySelector('.email-signature')!.insertAdjacentHTML('beforebegin', '<p>komen dienstag</p>');
        expect(knopf()).toBeUndefined();

        await verbessere();
        await waitFor(() => expect(knopf()).toBeDefined());
        await userEvent.click(knopf()!);
        expect(editor).toHaveTextContent('komen dienstag');
        expect(knopf()).toBeUndefined();
        expect(editor).toHaveFocus();

        await verbessere();
        await waitFor(() => expect(knopf()).toBeDefined());
        editor.querySelector('p')!.append(' Bis dann');
        fireEvent.input(editor);
        expect(knopf()).toBeUndefined();
    });

    it('bietet „Antwort schreiben“ nur beim Antworten an', async () => {
        await oeffne({});
        expect(screen.queryByRole('button', { name: 'Antwort schreiben' })).toBeNull();
    });

    it('auch nicht beim Weiterleiten', async () => {
        await oeffne({ weitergeleitetVonEmailId: 5, replyQuote: ANTWORT.replyQuote });
        expect(screen.queryByRole('button', { name: 'Antwort schreiben' })).toBeNull();
    });

    it('fragt vor dem Senden nach, solange eine Lücke offen ist', async () => {
        kiAntwort = { vorschlaege: [{ titel: 'Zusagen', body: '<p>Wir kommen am [Termin eintragen].</p>' }] };
        const editor = await oeffne(ANTWORT);
        await userEvent.click(await screen.findByRole('button', { name: 'Antwort schreiben' }));
        await userEvent.click(await screen.findByRole('button', { name: 'Übernehmen: Zusagen' }));
        expect(kiAnfrage('/api/email/ki-antworten')).toEqual({
            verlauf: 'Wann kommen Sie?', stichworte: null, betreff: 'Termin',
            bezug: { adressen: ['Erika Musterfrau <erika@example.org>', 'chef@example.org'] },
        });

        const senden = () => userEvent.click(screen.getByRole('button', { name: /E-Mail senden/ }));
        const gesendet = () => anfragen.some(a => a.url === '/api/emails/5/reply');
        await senden();
        const frage = await screen.findByRole('dialog', { name: 'Da fehlt noch etwas' });
        expect(frage).toHaveTextContent('[Termin eintragen]');
        await userEvent.click(within(frage).getByRole('button', { name: 'Lücke ausfüllen' }));
        expect(screen.queryByRole('dialog', { name: 'Da fehlt noch etwas' })).toBeNull();
        expect(gesendet()).toBe(false);

        editor.querySelector('p')!.textContent = 'Wir kommen am Dienstag.';
        await senden();
        await waitFor(() => expect(gesendet()).toBe(true));
    });

    it('sendet mit offener Lücke erst nach „Trotzdem senden“', async () => {
        const editor = await oeffne(ANTWORT);
        editor.querySelector('p')!.textContent = 'Preis: [Preis eintragen]';
        await userEvent.click(screen.getByRole('button', { name: /E-Mail senden/ }));
        await userEvent.click(await screen.findByRole('button', { name: 'Trotzdem senden' }));
        await waitFor(() => expect(anfragen.some(a => a.url === '/api/emails/5/reply')).toBe(true));
    });
});
