import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ComponentProps } from 'react';
import { ToastProvider } from './ui/toast';
import { EmailComposeForm } from './EmailComposeForm';

/**
 * Wechsel von „Gehört zu“ im Mailformular: Die Mail darf nie unbemerkt an den vorigen
 * Kunden gehen. Kunde A (7) hat Projekt 42 und 43, Kunde B (9) Projekt 77. Nur Dummy-Daten.
 */
const leer = { telefon: null, mobiltelefon: null, notiz: null, geburtstag: null, aufgabe: null };
const MAX = { ...leer, id: 1, anrede: 'HERR', vorname: 'Max', nachname: 'Mustermann', email: 'max@musterbau.example', hauptansprechpartner: true };
const ERIKA = { ...leer, id: 2, anrede: 'FRAU', vorname: 'Erika', nachname: 'Musterfrau', email: 'Erika@Musterbau.example', hauptansprechpartner: false };
const OTTO = { ...leer, id: 30, anrede: 'HERR', vorname: 'Otto', nachname: 'Muster', email: 'otto@anders.example', hauptansprechpartner: true };
const TEXT = '<p>Sehr geehrter Herr Max Mustermann,</p><p>anbei unser Angebot.</p>';
const ENTWURF_TEXT = TEXT.replace('Sehr geehrter Herr Max Mustermann', 'Sehr geehrte Frau Erika Musterfrau');
const PRUEFEN = 'Anderer Kunde gewählt. Prüf den Empfänger und die Anrede.';
const LADEFEHLER = 'Die Kundendaten konnten nicht geladen werden. Prüf bitte den Empfänger.';

type Antwort = { body: unknown; status?: number };
let routen: Record<string, Antwort>;
/** Zurückgehaltene Antworten: `freigeben(url)` lässt sie ankommen. */
let gehalten: Record<string, Array<() => void>>;
let gesendet: number;

const json = ({ body, status = 200 }: Antwort) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const entwurf = (felder: object): Antwort => ({ body: { id: 5, recipient: 'erika@musterbau.example', subject: 'Angebot', body: ENTWURF_TEXT, projektId: 42, attachments: [], ...felder } });
const halte = (url: string) => { gehalten[url] = []; };
async function freigeben(url: string) {
    await waitFor(() => expect(gehalten[url]?.length).toBeGreaterThan(0));
    const offen = gehalten[url];
    delete gehalten[url];
    await act(async () => { offen.forEach(weiter => weiter()); });
}

beforeEach(() => {
    gehalten = {};
    gesendet = 0;
    routen = {
        '/api/projekte/42': { body: { id: 42, bauvorhaben: 'Treppe', kunde: 'Musterbau GmbH', kundenId: 7, kundenEmails: ['info@musterbau.example'] } },
        '/api/projekte/43': { body: { id: 43, bauvorhaben: 'Geländer', kunde: 'Musterbau GmbH', kundenId: 7, kundenEmails: ['bau43@musterbau.example'] } },
        '/api/projekte/77': { body: { id: 77, bauvorhaben: 'Balkon', kunde: 'Anders GmbH', kundenId: 9, kundenEmails: ['info@anders.example'] } },
        '/api/kunden/7/ansprechpartner': { body: [MAX, ERIKA] },
        '/api/kunden/9/ansprechpartner': { body: [OTTO] },
        '/api/emails/drafts/5': entwurf({}),
    };
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (gehalten[url]) await new Promise<void>(weiter => gehalten[url].push(weiter));
        if (routen[url]) return json(routen[url]);
        if (url.startsWith('/api/projekte/simple')) {
            return json({ body: [[42, 'Treppe'], [43, 'Geländer'], [77, 'Balkon']].map(([id, bauvorhaben]) => ({ id, bauvorhaben, auftragsnummer: `A-${id}`, kunde: 'x' })) });
        }
        if (url === '/api/emails/send') { gesendet++; return json({ body: {} }); }
        if (url.startsWith('/api/emails/drafts')) return json({ body: { id: 1 } });
        if (url.startsWith('/api/email/signatures/default')) return json({ body: { html: '<p>Signatur</p>' } });
        if (url.startsWith('/api/email/dokument-absender')) return json({ body: { aktiv: false, address: null } });
        return json({ body: [] });
    }));
});
afterEach(() => vi.unstubAllGlobals());

function zeige(props: Partial<ComponentProps<typeof EmailComposeForm>> = {}) {
    const onClose = vi.fn();
    render(<ToastProvider><EmailComposeForm onClose={onClose} projektId={42} initialBody={TEXT} initialSubject="Angebot" variant="modal" zuordnungWaehlbar {...props} /></ToastProvider>);
    return { user: userEvent.setup(), onClose };
}
type User = ReturnType<typeof userEvent.setup>;
const auswahl = () => screen.findByRole('combobox', { name: 'Ansprechpartner' });
const kaertchen = () => screen.queryAllByTestId('empfaenger-kaertchen').map(k => k.textContent).join();
const nachricht = () => document.querySelector<HTMLElement>('[contenteditable="true"]')!;
const sendeknopf = () => screen.getByRole('button', { name: 'E-Mail senden' });
const anSteht = (adresse: string) => waitFor(() => expect(kaertchen().toLowerCase()).toContain(adresse));
async function waehle(user: User, name: string) {
    await user.click(await auswahl());
    await user.click(await screen.findByRole('option', { name }));
}
async function wechsleZu(user: User, bauvorhaben: string) {
    await user.click(screen.getByRole('button', { name: 'Zuordnung wechseln' }));
    await user.click(await screen.findByRole('button', { name: new RegExp(bauvorhaben) }));
}

describe('EmailComposeForm – Wechsel zu einem anderen Kunden', () => {
    it('setzt nach A → B → A Person, Empfänger und Anrede gemeinsam zurück', async () => {
        const { user } = zeige();
        await waehle(user, 'Erika Musterfrau');
        await anSteht('erika@musterbau.example');
        await wechsleZu(user, 'Balkon');
        await anSteht('otto@anders.example');
        await waitFor(() => expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Otto Muster,'));

        await wechsleZu(user, 'Treppe');
        await anSteht('max@musterbau.example');
        expect(kaertchen()).not.toContain('anders.example');
        expect(await auswahl()).toHaveTextContent('Max Mustermann');
        await waitFor(() => expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Max Mustermann,'));
    });

    it('sperrt das Senden, bis Vorgang und Ansprechpartner des neuen Kunden da sind', async () => {
        const { user } = zeige();
        await anSteht('max@musterbau.example');
        halte('/api/projekte/77');
        halte('/api/kunden/9/ansprechpartner');
        await wechsleZu(user, 'Balkon');
        expect(sendeknopf()).toBeDisabled();
        expect(sendeknopf()).toHaveAccessibleDescription('Die Kundendaten werden noch geladen.');
        await freigeben('/api/projekte/77');
        expect(sendeknopf()).toBeDisabled();
        // Kein Zwischenstand mit der allgemeinen Adresse, bevor die Hauptperson bekannt ist.
        expect(kaertchen()).not.toContain('info@anders.example');
        await freigeben('/api/kunden/9/ansprechpartner');
        await anSteht('otto@anders.example');
        expect(kaertchen()).not.toContain('musterbau.example');
        expect(sendeknopf()).toBeEnabled();
    });

    it('verwirft die späte Antwort eines Kunden, zu dem die Mail nicht mehr gehört', async () => {
        const { user } = zeige();
        await waehle(user, 'Erika Musterfrau');
        halte('/api/projekte/77');
        await wechsleZu(user, 'Balkon');
        await wechsleZu(user, 'Treppe');
        await freigeben('/api/projekte/77');
        await waitFor(() => expect(sendeknopf()).toBeEnabled());
        expect(await auswahl()).toHaveTextContent('Erika Musterfrau');
        expect(kaertchen().toLowerCase()).toContain('erika@musterbau.example');
        expect(nachricht()).toHaveTextContent('Sehr geehrte Frau Erika Musterfrau,');
    });

    it.each([['gewählte', true], ['vorgeschlagene', false]])('lässt die %s Adresse nach fehlgeschlagenem Laden nicht stehen und sagt es', async (_name, gewaehlt) => {
        const { user } = zeige();
        if (gewaehlt) await waehle(user, 'Erika Musterfrau');
        await anSteht('@musterbau.example');
        routen['/api/projekte/77'] = { body: {}, status: 500 };
        await wechsleZu(user, 'Balkon');
        expect(await screen.findByText(LADEFEHLER)).toBeInTheDocument();
        expect(kaertchen()).toBe('');
        expect(sendeknopf()).toBeDisabled();
        await waitFor(() => expect(nachricht()).toHaveTextContent('Sehr geehrte Damen und Herren,'));

        // Noch einmal auswählen lädt neu.
        routen['/api/projekte/77'] = { body: { id: 77, bauvorhaben: 'Balkon', kundenId: 9, kundenEmails: ['info@anders.example'] } };
        await wechsleZu(user, 'Balkon');
        await anSteht('otto@anders.example');
        await waitFor(() => expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Otto Muster,'));
    });

    it('nimmt die allgemeine Adresse des neuen Kunden, wenn nur seine Ansprechpartner fehlen', async () => {
        const { user } = zeige();
        await waehle(user, 'Erika Musterfrau');
        routen['/api/kunden/9/ansprechpartner'] = { body: {}, status: 500 };
        await wechsleZu(user, 'Balkon');
        await anSteht('info@anders.example');
        expect(kaertchen()).not.toMatch(/musterbau/i);
        await waitFor(() => expect(nachricht()).toHaveTextContent('Sehr geehrte Damen und Herren,'));
    });

    it('leert den Empfänger, wenn beim neuen Kunden keine Adresse hinterlegt ist', async () => {
        const { user } = zeige();
        await anSteht('max@musterbau.example');
        routen['/api/projekte/77'] = { body: { id: 77, bauvorhaben: 'Balkon', kundenId: 9, kundenEmails: [] } };
        routen['/api/kunden/9/ansprechpartner'] = { body: [] };
        await wechsleZu(user, 'Balkon');
        await waitFor(() => expect(kaertchen()).toBe(''));
    });

    it('lässt von Hand eingetragene Empfänger stehen und tauscht nur die Adresse aus der Auswahl', async () => {
        const { user } = zeige({ initialRecipient: 'bau@eigen.example' });
        await waehle(user, 'Erika Musterfrau');
        await anSteht('erika@musterbau.example');
        await wechsleZu(user, 'Balkon');
        await anSteht('otto@anders.example');
        expect(kaertchen()).toContain('bau@eigen.example');
        expect(kaertchen()).not.toMatch(/musterbau/i);
    });

    it('rührt einen rein von Hand eingetragenen Empfänger nicht an', async () => {
        const { user } = zeige({ initialRecipient: 'bau@eigen.example' });
        await auswahl();
        await wechsleZu(user, 'Balkon');
        await waitFor(async () => expect(await auswahl()).toHaveTextContent('Otto Muster'));
        expect(kaertchen()).toContain('bau@eigen.example');
        expect(kaertchen()).not.toContain('otto@');
    });
});

describe('EmailComposeForm – Anrede beim Kundenwechsel ohne eigene Wahl', () => {
    it('ersetzt die Anrede der nur vorausgewählten Hauptperson', async () => {
        const { user } = zeige();
        await anSteht('max@musterbau.example');
        await wechsleZu(user, 'Balkon');
        await waitFor(() => expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Otto Muster,'));
        expect(nachricht()).toHaveTextContent('anbei unser Angebot.');
        expect(nachricht()).not.toHaveTextContent('Mustermann');
    });

    it('auch dann, wenn die Ansprechpartner des ersten Kunden nie geladen wurden', async () => {
        routen['/api/kunden/7/ansprechpartner'] = { body: {}, status: 500 };
        const { user } = zeige();
        await anSteht('info@musterbau.example');
        await wechsleZu(user, 'Balkon');
        await waitFor(() => expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Otto Muster,'));
    });

    it('lässt eine selbst geschriebene Anrede stehen', async () => {
        const { user } = zeige({ initialBody: '<p>Hallo Max,</p><p>Text</p>' });
        await anSteht('max@musterbau.example');
        await wechsleZu(user, 'Balkon');
        await anSteht('otto@anders.example');
        expect(nachricht()).toHaveTextContent('Hallo Max,');
    });
});

describe('EmailComposeForm – anderes Projekt desselben Kunden', () => {
    it('behält gewählte Person, Adresse und Anrede, auch bei später Antwort', async () => {
        const { user } = zeige();
        await waehle(user, 'Erika Musterfrau');
        await anSteht('erika@musterbau.example');
        halte('/api/projekte/43');
        await wechsleZu(user, 'Geländer');
        expect(sendeknopf()).toBeDisabled();
        await freigeben('/api/projekte/43');
        await waitFor(() => expect(sendeknopf()).toBeEnabled());
        expect(kaertchen().toLowerCase()).toContain('erika@musterbau.example');
        expect(kaertchen()).not.toContain('bau43@');
        expect(await auswahl()).toHaveTextContent('Erika Musterfrau');
        expect(nachricht()).toHaveTextContent('Sehr geehrte Frau Erika Musterfrau,');
    });
});

describe('EmailComposeForm – „Adresse speichern?“ nach dem Senden', () => {
    it('fragt nicht bei einer Adresse, die beim Ansprechpartner steht', async () => {
        const { user, onClose } = zeige({ kundeId: 7, initialRecipient: 'ERIKA@musterbau.example' });
        await auswahl();
        await user.click(sendeknopf());
        await waitFor(() => expect(gesendet).toBe(1));
        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(screen.queryByText('E-Mail-Adresse speichern?')).toBeNull();
    });

    it('fragt weiter bei einer unbekannten Adresse', async () => {
        const { user } = zeige({ kundeId: 7, initialRecipient: 'neu@musterbau.example' });
        await auswahl();
        await user.click(sendeknopf());
        expect(await screen.findByText('E-Mail-Adresse speichern?')).toBeInTheDocument();
    });
});

describe('EmailComposeForm – Kundenwechsel im wieder geöffneten Entwurf', () => {
    const oeffne = (props: Partial<ComponentProps<typeof EmailComposeForm>> = {}) =>
        zeige({ draftId: 5, projektId: undefined, initialBody: undefined, initialSubject: undefined, ...props });
    const fehler = () => { routen['/api/projekte/77'] = { body: {}, status: 500 }; };
    const ohneAdresse = () => {
        routen['/api/projekte/77'] = { body: { id: 77, bauvorhaben: 'Balkon', kundenId: 9, kundenEmails: [] } };
        routen['/api/kunden/9/ansprechpartner'] = { body: [] };
    };
    /** Bis die Antwort von Projekt 77 im Formular verarbeitet ist. */
    const wechsleUndWarte = async (user: User) => {
        await screen.findByRole('button', { name: 'Zuordnung wechseln' });
        await act(async () => { await new Promise(fertig => setTimeout(fertig, 50)); });
        const vorher = vi.mocked(fetch).mock.calls.filter(([url]) => url === '/api/projekte/77').length;
        await wechsleZu(user, 'Balkon');
        await waitFor(() => expect(vi.mocked(fetch).mock.calls.filter(([url]) => url === '/api/projekte/77').length).toBeGreaterThan(vorher));
        await act(async () => { await new Promise(fertig => setTimeout(fertig, 50)); });
    };

    describe.each([['schon beim Öffnen bekannt', true], ['erst aus dem Entwurf', false]])('Antwort, %s', (_name, sofort) => {
        it.each([['Kunde B geladen', () => undefined], ['Laden fehlgeschlagen', fehler], ['Kunde B ohne Adresse', ohneAdresse]])(
            'ändert Empfänger, CC und Anrede nicht: %s', async (_fall, vorbereiten) => {
                routen['/api/emails/drafts/5'] = entwurf({ replyEmailId: 3, recipient: 'info@musterbau.example', cc: 'max@musterbau.example' });
                vorbereiten();
                const { user } = oeffne(sofort ? { replyEmailId: 3, projektId: 42 } : {});
                await anSteht('info@musterbau.example');
                await wechsleUndWarte(user);
                expect(kaertchen()).toBe('info@musterbau.example,max@musterbau.example');
                expect(nachricht()).toHaveTextContent('Sehr geehrte Frau Erika Musterfrau,');
                expect(screen.queryByText(PRUEFEN)).toBeNull();
                expect(sendeknopf()).toBeEnabled();
            });
    });

    it('schlägt auch bei einer Antwort ohne Empfänger keinen vor', async () => {
        routen['/api/emails/drafts/5'] = entwurf({ replyEmailId: 3, recipient: '' });
        const { user } = oeffne();
        await wechsleUndWarte(user);
        expect(kaertchen()).toBe('');
    });

    it.each([['Kunde B geladen', () => undefined], ['Laden fehlgeschlagen', fehler], ['Kunde B ohne Adresse', ohneAdresse]])(
        'lässt gespeicherten Empfänger und Anrede stehen und bittet ums Prüfen: %s', async (_fall, vorbereiten) => {
            vorbereiten();
            const { user } = oeffne();
            expect(await auswahl()).toHaveTextContent('Erika Musterfrau');
            expect(screen.queryByText(PRUEFEN)).toBeNull();
            await wechsleUndWarte(user);
            expect(await screen.findByText(PRUEFEN)).toBeInTheDocument();
            expect(kaertchen()).toBe('erika@musterbau.example');
            expect(nachricht()).toHaveTextContent('Sehr geehrte Frau Erika Musterfrau,');
        });

    it('zeigt niemanden vom alten Kunden und niemanden als gewählt, an den die Mail nicht geht', async () => {
        const { user } = oeffne();
        await auswahl();
        await wechsleUndWarte(user);
        expect(await auswahl()).toHaveTextContent('Ansprechpartner wählen');
        await user.click(await auswahl());
        expect((await screen.findAllByRole('option')).map(o => o.textContent)).toEqual(['Otto Muster']);
    });

    it('bittet auch dann ums Prüfen, wenn der erste Kunde noch gar nicht geladen war', async () => {
        halte('/api/projekte/42');
        const { user } = oeffne();
        await anSteht('erika@musterbau.example');
        await wechsleUndWarte(user);
        expect(await screen.findByText(PRUEFEN)).toBeInTheDocument();
        expect(kaertchen()).toBe('erika@musterbau.example');
    });

    it('lässt einen ergänzten Entwurf unverändert', async () => {
        const { user } = oeffne();
        await auswahl();
        await user.type(screen.getByLabelText('Empfänger'), 'bau@eigen.example,');
        await anSteht('bau@eigen.example');
        await wechsleUndWarte(user);
        expect(kaertchen()).toBe('erika@musterbau.example,bau@eigen.example');
        expect(await screen.findByText(PRUEFEN)).toBeInTheDocument();
    });

    it('trägt danach die gewählte Person ein; der Hinweis bleibt, bis die alte Adresse weg ist', async () => {
        const { user } = oeffne();
        await auswahl();
        await wechsleUndWarte(user);
        await waehle(user, 'Otto Muster');
        await anSteht('otto@anders.example');
        expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Otto Muster,');
        expect(screen.getByText(PRUEFEN)).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: /erika@musterbau\.example.*entfernen/i }));
        expect(kaertchen()).toBe('otto@anders.example');
        expect(screen.queryByText(PRUEFEN)).toBeNull();
    });

    it('zieht eine im Entwurf neu gewählte Person beim Wechsel wie sonst mit', async () => {
        const { user } = oeffne();
        await waehle(user, 'Max Mustermann');
        await anSteht('max@musterbau.example');
        await wechsleUndWarte(user);
        expect(kaertchen()).toBe('otto@anders.example');
        expect(nachricht()).toHaveTextContent('Sehr geehrter Herr Otto Muster,');
        expect(screen.queryByText(PRUEFEN)).toBeNull();
    });

    it('nimmt den Hinweis zurück, wenn die Mail wieder zum ersten Kunden gehört', async () => {
        const { user } = oeffne();
        await auswahl();
        await wechsleUndWarte(user);
        expect(await screen.findByText(PRUEFEN)).toBeInTheDocument();
        await wechsleZu(user, 'Treppe');
        await waitFor(() => expect(screen.queryByText(PRUEFEN)).toBeNull());
        expect(kaertchen()).toBe('erika@musterbau.example');
        expect(await auswahl()).toHaveTextContent('Erika Musterfrau');
    });

    it.each([['nur im Entwurf', undefined], ['auch von der Seite bekannt', 42]])('schlägt bei einem Entwurf ohne Empfänger wie bei neuen Mails vor, auch nach einem Ladefehler (Projekt %s)', async (_name, projektId) => {
        routen['/api/emails/drafts/5'] = entwurf({ recipient: '' });
        halte('/api/emails/drafts/5');
        const { user } = oeffne({ projektId });
        await freigeben('/api/emails/drafts/5');
        await anSteht('max@musterbau.example');
        fehler();
        await wechsleUndWarte(user);
        expect(kaertchen()).toBe('');
        routen['/api/projekte/77'] = { body: { id: 77, bauvorhaben: 'Balkon', kundenId: 9, kundenEmails: ['info@anders.example'] } };
        await wechsleZu(user, 'Balkon');
        await anSteht('otto@anders.example');
        expect(screen.queryByText(PRUEFEN)).toBeNull();
    });
});
