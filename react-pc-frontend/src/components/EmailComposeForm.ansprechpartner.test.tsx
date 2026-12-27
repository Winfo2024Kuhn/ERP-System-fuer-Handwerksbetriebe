import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ComponentProps } from 'react';
import { ToastProvider } from './ui/toast';
import { EmailComposeForm } from './EmailComposeForm';

/** Auswahl „Ansprechpartner“ im Mailformular: Empfänger, Anrede, Hinweise. Nur Dummy-Daten. */
const leer = { telefon: null, mobiltelefon: null, notiz: null, geburtstag: null };
const MAX = { ...leer, id: 1, anrede: 'HERR', vorname: 'Max', nachname: 'Mustermann', aufgabe: 'Bauleitung', email: 'max@musterbau.example', hauptansprechpartner: true };
const ERIKA = { ...leer, id: 2, anrede: 'FRAU', vorname: 'Erika', nachname: 'Musterfrau', aufgabe: null, email: 'erika@musterbau.example', hauptansprechpartner: false };
const OTTO = { ...leer, id: 3, anrede: null, vorname: 'Otto', nachname: 'Muster', aufgabe: 'Buchhaltung', email: null, hauptansprechpartner: false };
const KUNDENADRESSE = 'info@musterbau.example';
const TEXT = '<p>Sehr geehrter Herr Max Mustermann,</p><p>anbei unser Angebot.</p>';

let personen: unknown;
let personenStatus: number;
let abrufe: string[];

const json = (body: unknown, status = 200) => new Response(status === 204 ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

beforeEach(() => {
    personen = [MAX, ERIKA, OTTO];
    personenStatus = 200;
    abrufe = [];
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        abrufe.push(url);
        if (url === '/api/kunden/7/ansprechpartner') return json(personen, personenStatus);
        if (url === '/api/projekte/42') return json({ id: 42, bauvorhaben: 'Musterbau', kunde: 'Musterbau GmbH', kundenId: 7, kundenEmails: [KUNDENADRESSE] });
        if (url === '/api/anfragen/8') return json({ id: 8, bauvorhaben: 'Geländer', kundenName: 'Musterbau GmbH', kundenId: 7, kundenEmails: [KUNDENADRESSE] });
        if (url === '/api/emails/drafts/5') return json({ id: 5, recipient: 'erika@musterbau.example', subject: 'Angebot', body: TEXT, projektId: 42, attachments: [] });
        if (url.startsWith('/api/emails/drafts')) return json({ id: 1 });
        if (url.startsWith('/api/email/signatures/default')) return json({ html: '<p>Sehr geehrter Herr Max Mustermann,</p>' });
        if (url.startsWith('/api/email/dokument-absender')) return json({ aktiv: false, address: null });
        return json([]);
    }));
});
afterEach(() => vi.unstubAllGlobals());

function zeige(props: Partial<ComponentProps<typeof EmailComposeForm>> = {}) {
    render(<ToastProvider><EmailComposeForm onClose={() => { }} projektId={42} initialBody={TEXT} initialSubject="Angebot" variant="modal" {...props} /></ToastProvider>);
    return userEvent.setup();
}
const auswahl = () => screen.findByRole('combobox', { name: 'Ansprechpartner' });
const kaertchen = () => screen.queryAllByTestId('empfaenger-kaertchen').map(k => k.textContent);
const nachricht = () => document.querySelector<HTMLElement>('[contenteditable="true"]')!;
async function waehle(user: ReturnType<typeof userEvent.setup>, name: string) {
    await user.click(await auswahl());
    await user.click(await screen.findByRole('option', { name }));
}

describe('EmailComposeForm – Auswahl „Ansprechpartner“', () => {
    it.each([['Projekt', { projektId: 42 }], ['Anfrage', { projektId: undefined, anfrageId: 8 }], ['nur Kunde', { projektId: undefined, kundeId: 7 }]])(
        'steht bei %s auf der Hauptperson und schlägt deren Adresse vor', async (_name, props) => {
            const user = zeige(props);
            expect(await auswahl()).toHaveTextContent('Max Mustermann · Bauleitung');
            await waitFor(() => expect(kaertchen().join()).toContain('max@musterbau.example'));
            expect(kaertchen()).toHaveLength(1);
            await user.click(await auswahl());
            expect((await screen.findAllByRole('option')).map(o => o.textContent)).toEqual(['Max Mustermann · Bauleitung', 'Erika Musterfrau', 'Otto Muster · Buchhaltung']);
        });

    it('ersetzt auch die vom Dokument vorgeschlagene Kundenadresse', async () => {
        zeige({ initialRecipient: KUNDENADRESSE, anfrage: { bauvorhaben: 'x', kundenEmails: [KUNDENADRESSE] }, kundeId: 7 });
        await waitFor(() => expect(kaertchen().join()).toContain('max@musterbau.example'));
        expect(kaertchen().join()).not.toContain(KUNDENADRESSE);
    });

    it('wechselt Empfänger und nur die Anrede im Text', async () => {
        const user = zeige();
        await waitFor(() => expect(kaertchen().join()).toContain('max@'));
        await waehle(user, 'Erika Musterfrau');
        await waitFor(() => expect(kaertchen().join()).toContain('erika@musterbau.example'));
        expect(kaertchen()).toHaveLength(1);
        const absaetze = [...nachricht().querySelectorAll('p')].map(p => p.textContent);
        expect(absaetze.slice(0, 2)).toEqual(['Sehr geehrte Frau Erika Musterfrau,', 'anbei unser Angebot.']);
        // Die Signatur bleibt, wie sie ist.
        expect(nachricht().querySelector('.email-signature')).toHaveTextContent('Sehr geehrter Herr Max Mustermann,');
    });

    it('erkennt eine Anrede, die aus dem Kundennamen gebildet wurde', async () => {
        const user = zeige({ initialBody: '<p>Sehr geehrte Familie Musterbau GmbH,</p><p>Text</p>' });
        await waehle(user, 'Erika Musterfrau');
        expect(nachricht()).toHaveTextContent('Sehr geehrte Frau Erika Musterfrau,');
    });

    it('lässt eine umgeschriebene Anrede stehen', async () => {
        const user = zeige();
        await auswahl();
        nachricht().querySelector('p')!.textContent = 'Hallo Max,';
        fireEvent.input(nachricht());
        await waehle(user, 'Erika Musterfrau');
        expect(nachricht().querySelector('p')).toHaveTextContent('Hallo Max,');
    });

    it('lässt den Empfänger bei einer Person ohne E-Mail stehen und sagt es', async () => {
        const user = zeige();
        await waitFor(() => expect(kaertchen().join()).toContain('max@'));
        await waehle(user, 'Otto Muster · Buchhaltung');
        expect(screen.getByText('Für Otto Muster ist keine E-Mail-Adresse hinterlegt. Die Mail geht weiter an den Empfänger oben.')).toBeInTheDocument();
        expect(kaertchen().join()).toContain('max@musterbau.example');
        expect(nachricht().querySelector('p')).toHaveTextContent('Sehr geehrte Damen und Herren,');
        // Danach gilt die zuletzt gesetzte Adresse weiter als Vorschlag.
        await waehle(user, 'Erika Musterfrau');
        await waitFor(() => expect(kaertchen()).toHaveLength(1));
        expect(kaertchen().join()).toContain('erika@');
    });

    it('nimmt ohne E-Mail der Hauptperson weiter die Kundenadresse', async () => {
        personen = [{ ...MAX, email: null }, ERIKA];
        zeige();
        await auswahl();
        await waitFor(() => expect(kaertchen().join()).toContain(KUNDENADRESSE));
        expect(screen.getByText('Für Max Mustermann ist keine E-Mail-Adresse hinterlegt. Die Mail geht weiter an den Empfänger oben.')).toBeInTheDocument();
    });

    it('bittet um einen Empfänger, wenn es gar keine Adresse gibt', async () => {
        personen = [OTTO];
        const user = zeige({ projektId: undefined, kundeId: 7 });
        await waehle(user, 'Otto Muster · Buchhaltung');
        expect(screen.getByText('Für Otto Muster ist keine E-Mail-Adresse hinterlegt. Trag oben einen Empfänger ein.')).toBeInTheDocument();
    });

    it('ergänzt die Adresse, wenn der Nutzer selbst welche eingetragen hat', async () => {
        const user = zeige({ initialRecipient: 'bau@anders.example' });
        await auswahl();
        expect(kaertchen().join()).toContain('bau@anders.example');
        await waehle(user, 'Erika Musterfrau');
        await waitFor(() => expect(kaertchen()).toHaveLength(2));
        expect(kaertchen().join()).toMatch(/bau@anders\.example.*erika@musterbau\.example/);
    });

    it('fehlt beim Antworten, ohne Kunden und ohne Ansprechpartner', async () => {
        zeige({ replyEmailId: 3, initialRecipient: 'max@musterbau.example' });
        await waitFor(() => expect(abrufe).toContain('/api/projekte/42'));
        expect(screen.queryByRole('combobox', { name: 'Ansprechpartner' })).toBeNull();
        expect(abrufe).not.toContain('/api/kunden/7/ansprechpartner');
    });

    it('fehlt, wenn der Kunde keine Ansprechpartner hat', async () => {
        personen = [];
        zeige();
        await waitFor(() => expect(kaertchen().join()).toContain(KUNDENADRESSE));
        await waitFor(() => expect(abrufe).toContain('/api/kunden/7/ansprechpartner'));
        expect(screen.queryByRole('combobox', { name: 'Ansprechpartner' })).toBeNull();
    });

    it('meldet einen Ladefehler, die Mail bleibt schreibbar', async () => {
        personenStatus = 500;
        personen = {};
        zeige();
        expect(await screen.findByText('Ansprechpartner konnten nicht geladen werden.')).toBeInTheDocument();
        await waitFor(() => expect(kaertchen().join()).toContain(KUNDENADRESSE));
    });

    it('schreibt einen wieder geöffneten Entwurf nicht um und zeigt die Person zum Empfänger', async () => {
        const user = zeige({ draftId: 5, projektId: undefined, initialBody: undefined, initialSubject: undefined });
        expect(await auswahl()).toHaveTextContent('Erika Musterfrau');
        expect(kaertchen().join()).toContain('erika@musterbau.example');
        expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Max Mustermann,');
        await waehle(user, 'Max Mustermann · Bauleitung');
        await waitFor(() => expect(kaertchen().join()).toContain('max@musterbau.example'));
        expect(kaertchen()).toHaveLength(1);
    });

    it('erklärt per Info-Knopf, was die Auswahl ändert', async () => {
        const user = zeige();
        await auswahl();
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Ansprechpartner' }));
        const info = await screen.findByRole('dialog', { name: 'Ansprechpartner' });
        expect(within(info).getByText('Das Programm trägt die Adresse der Person ein und passt die Anrede im Text an.')).toBeInTheDocument();
        expect(within(info).getByText('Das PDF im Anhang ändert sich dadurch nicht. Hast du die Anrede selbst umgeschrieben, bleibt dein Text stehen.')).toBeInTheDocument();
    });
});

describe('EmailComposeForm – Zuordnung wechselt zu einem anderen Kunden', () => {
    it('nimmt Empfänger und Anrede der gewählten Person des vorigen Kunden nicht mit', async () => {
        const basis = vi.mocked(fetch).getMockImplementation()!;
        vi.mocked(fetch).mockImplementation(async (input, init) => {
            const url = String(input);
            if (url === '/api/kunden/9/ansprechpartner') return json([{ ...OTTO, id: 30, anrede: 'HERR', email: 'otto@anders.example', hauptansprechpartner: true }]);
            if (url === '/api/projekte/77') return json({ id: 77, bauvorhaben: 'Balkon', kunde: 'Anders GmbH', kundenId: 9, kundenEmails: ['info@anders.example'] });
            if (url.startsWith('/api/projekte/simple')) return json([{ id: 77, bauvorhaben: 'Balkon', auftragsnummer: 'A-77', kunde: 'Anders GmbH' }]);
            return basis(input, init);
        });
        const user = zeige({ zuordnungWaehlbar: true });
        await waehle(user, 'Erika Musterfrau');
        await user.click(screen.getByRole('button', { name: 'Zuordnung wechseln' }));
        await user.click(await screen.findByText('Balkon'));

        await waitFor(() => expect(kaertchen().join()).toContain('otto@anders.example'));
        expect(kaertchen()).toHaveLength(1);
        expect(await auswahl()).toHaveTextContent('Otto Muster');
        await waitFor(() => expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Otto Muster,'));
    });
});
