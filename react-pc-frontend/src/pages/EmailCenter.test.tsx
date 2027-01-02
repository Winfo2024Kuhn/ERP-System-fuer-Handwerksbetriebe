import { EMAILS_REFRESH_EVENT } from '../lib/notificationRefresh';
import { render, screen, waitFor, act, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import EmailCenter from './EmailCenter';

// Eigener Benutzer für die Kennzeichnung fremder Entwürfe; Standard: keine Anmeldung.
const anmeldung = vi.hoisted(() => ({ wert: null as null | { user: { displayName: string }; isAdmin: boolean } }));
vi.mock('../auth/AuthContext', async (original) => ({
    ...(await original<typeof import('../auth/AuthContext')>()),
    useOptionalAuth: () => anmeldung.wert,
}));

// ---- Mock data ----
// Die Liste zeigt neueste zuerst. Feste, verschiedene Zeitstempel halten die Reihenfolge 1, 2, 3 stabil;
// je Mail ein eigenes new Date() vertauschte sie, wenn dazwischen eine Millisekunde verging.
const jetzt = Date.now();
const mockEmails = [
    {
        id: 1, type: 'EMAIL', direction: 'IN' as const,
        subject: 'Angebot für Treppe', sender: 'Max Mustermann',
        fromAddress: 'max@example.com', body: 'Hallo, hier ist das Angebot.',
        sentAt: new Date(jetzt).toISOString(), isRead: false,
        zuordnungTyp: 'KEINE', attachments: []
    },
    {
        id: 2, type: 'EMAIL', direction: 'IN' as const,
        subject: 'Rechnung 2024-001', sender: 'Erika Musterfrau',
        fromAddress: 'erika@example.com', body: 'Anbei die Rechnung.',
        sentAt: new Date(jetzt - 1).toISOString(), isRead: true,
        zuordnungTyp: 'KEINE', attachments: []
    },
    {
        id: 3, type: 'EMAIL', direction: 'OUT' as const,
        subject: 'Re: Terminbestätigung', sender: 'Test Firma',
        fromAddress: 'info@test.com', recipient: 'kunde@example.com',
        body: 'Termin bestätigt.', sentAt: new Date(jetzt - 2).toISOString(),
        isRead: true, zuordnungTyp: 'KEINE', attachments: []
    }
];

const mockStats = {
    inboxCount: 2, sentCount: 1, trashCount: 0, spamCount: 0,
    newsletterCount: 0, unassignedCount: 1, inquiriesCount: 0,
    projectCount: 0, offerCount: 0, supplierCount: 0, taxAdvisorCount: 0
};

// ---- Test helpers ----
// Folder-Endpoints werden mit Pagination-Query (`?offset=0&limit=50`) aufgerufen.
// Der Mock matcht daher gegen den Pfad ohne Query-String.
function stripQuery(url: string): string {
    const idx = url.indexOf('?');
    return idx === -1 ? url : url.substring(0, idx);
}

function mockFetchResponses(overrides: Record<string, unknown> = {}) {
    const responses: Record<string, unknown> = {
        '/api/emails/inbox': mockEmails.filter(e => e.direction === 'IN'),
        '/api/emails/stats': mockStats,
        '/api/emails/sent': mockEmails.filter(e => e.direction === 'OUT'),
        '/api/emails/trash': [],
        '/api/emails/spam': [],
        '/api/emails/newsletter': [],
        '/api/emails/tax-advisors': [],
        '/api/emails/absender-postfaecher': [{ id: 1, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: false, hauptpostfach: true }],
        ...overrides
    };

    return vi.fn((url: string, options?: RequestInit) => {
        const method = options?.method || 'GET';

        // Handle action endpoints
        if (method === 'POST' || method === 'DELETE') {
            return Promise.resolve({ ok: true, json: () => Promise.resolve({}) });
        }

        // Erst mit voller URL probieren (fuer Endpoints mit Pflicht-Query wie /search?q=),
        // dann Fallback auf den Pfad ohne Query (Pagination-Endpoints).
        const data = responses[url] ?? responses[stripQuery(url)];
        if (data !== undefined) {
            return Promise.resolve({
                ok: true,
                json: () => Promise.resolve(data)
            });
        }
        return Promise.resolve({ ok: false, status: 404, json: () => Promise.resolve({}) });
    });
}

function renderEmailCenter(folder = 'inbox') {
    return render(
        <MemoryRouter initialEntries={[`/emails/${folder}`]}>
            <ConfirmProvider>
                <ToastProvider>
                    <Routes>
                        <Route path="/emails/:folder" element={<EmailCenter />} />
                        <Route path="/emails/:folder/:emailId" element={<EmailCenter />} />
                        <Route path="/anfragen" element={<p>Anfragen-Seite</p>} />
                    </Routes>
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>
    );
}

// ---- Tests ----
describe('EmailCenter', () => {
    let fetchMock: ReturnType<typeof mockFetchResponses>;

    beforeEach(() => {
        fetchMock = mockFetchResponses();
        global.fetch = fetchMock as unknown as typeof fetch;
        vi.useFakeTimers({ shouldAdvanceTime: true });
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.useRealTimers();
    });

    describe('Postfächer', () => {
        it('zeigt an jeder Mail ein Schild mit dem Postfach', async () => {
            global.fetch = mockFetchResponses({
                '/api/emails/inbox': [{
                    ...mockEmails[0],
                    postfaecher: [
                        { id: 3, emailAdresse: 'info@musterbetrieb.example', anzeigename: 'Musterbetrieb' },
                        { id: 7, emailAdresse: 'max@musterbetrieb.example', anzeigename: null },
                    ],
                }],
            }) as unknown as typeof fetch;
            renderEmailCenter();
            const schild = await screen.findByTestId('postfach-schild');
            expect(within(schild).getByText('info@')).toBeInTheDocument();
            expect(within(schild).getByText('max@').parentElement).toHaveAttribute('title', 'max@musterbetrieb.example');
        });

        it('leitet mit festem Absender und weitergeleitetVonEmailId weiter', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const original = {
                ...mockEmails[0], htmlBody: '<p>Hallo, hier ist das Angebot.</p>',
                antwortPostfach: { id: 3, emailAdresse: 'info@musterbetrieb.example', anzeigename: 'Musterbetrieb' },
            };
            global.fetch = mockFetchResponses({
                '/api/emails/inbox': [original],
                '/api/emails/1': original,
                '/api/emails/1/thread': { rootEmailId: 1, focusedEmailId: 1, emails: [original] },
            }) as unknown as typeof fetch;
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await user.click(await screen.findByRole('menuitem', { name: /Weiterleiten/ }));
            expect(await screen.findByTestId('absender-fest')).toHaveTextContent('Musterbetrieb <info@musterbetrieb.example>');
            expect(screen.getByText(/Weiterleitungen gehen über das Postfach raus/)).toBeInTheDocument();
        });

        it('bietet beim Weiterleiten alle Anhänge der Original-Mail an, auch Inline-Anhänge', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const original = {
                ...mockEmails[0], htmlBody: '<p>Hallo, hier ist das Angebot.</p>',
                antwortPostfach: { id: 3, emailAdresse: 'info@musterbetrieb.example', anzeigename: 'Musterbetrieb' },
                attachments: [
                    { id: 21, originalFilename: 'Angebot-Treppe.pdf', fileSize: 120 * 1024, inline: false },
                    { id: 22, originalFilename: 'signatur-logo.png', fileSize: 4 * 1024, inline: true },
                ],
            };
            global.fetch = mockFetchResponses({
                '/api/emails/inbox': [{ ...mockEmails[0], attachments: [] }],
                '/api/emails/1': original,
                '/api/emails/1/thread': { rootEmailId: 1, focusedEmailId: 1, emails: [original] },
            }) as unknown as typeof fetch;
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await user.click(await screen.findByRole('menuitem', { name: /Weiterleiten/ }));

            const liste = await screen.findByTestId('weiterleitung-anhaenge');
            expect(within(liste).getByText('Angebot-Treppe.pdf')).toBeInTheDocument();
            expect(within(liste).getByText('signatur-logo.png')).toBeInTheDocument();
        });

        it('öffnet einen Weiterleitungs-Entwurf mit festem Absender statt „Senden von“', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const entwurf = {
                id: 55, recipient: 'kollege@example.org', subject: 'WG: Angebot für Treppe', body: '<p>Bitte ansehen.</p>',
                replyEmailId: null, weitergeleitetVonEmailId: 1, attachments: [], updatedAt: '2026-10-10T09:00:00',
            };
            global.fetch = mockFetchResponses({
                '/api/emails/drafts': [entwurf],
                '/api/emails/drafts/55': entwurf,
                '/api/emails/1': { ...mockEmails[0], antwortPostfach: { id: 3, emailAdresse: 'info@musterbetrieb.example', anzeigename: 'Musterbetrieb' } },
            }) as unknown as typeof fetch;
            renderEmailCenter('drafts');
            await user.click(await screen.findByText('kollege@example.org'));
            expect(await screen.findByTestId('absender-fest')).toHaveTextContent('Musterbetrieb <info@musterbetrieb.example>');
            expect(screen.getByText(/Weiterleitungen gehen über das Postfach raus/)).toBeInTheDocument();
            expect(screen.queryByRole('combobox', { name: 'Senden von' })).not.toBeInTheDocument();
        });
    });

    describe('Rendering', () => {
        it('zeigt Posteingang-Ordner und E-Mails an', async () => {
            renderEmailCenter();
            await waitFor(() => {
                expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument();
                expect(screen.getByText('Rechnung 2024-001')).toBeInTheDocument();
            });
        });

        it('zeigt Ordner-Sidebar mit Zählern', async () => {
            renderEmailCenter();
            await waitFor(() => {
                expect(screen.getByText('Posteingang')).toBeInTheDocument();
                expect(screen.getByText('Gesendet')).toBeInTheDocument();
                expect(screen.getByText('Papierkorb')).toBeInTheDocument();
                expect(screen.getByText('Spam')).toBeInTheDocument();
            });
        });

        it('zeigt die Zahl der Ungelesenen am Filter und markiert über „Mehr“ alle als gelesen', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const basis = mockFetchResponses();
            let alleGelesen = false;
            const mock = vi.fn((url: string, options?: RequestInit) => {
                if (url.startsWith('/api/emails/mark-all-read')) {
                    alleGelesen = true;
                    return Promise.resolve(new Response(JSON.stringify({ updated: 2 })));
                }
                if (alleGelesen && url === '/api/emails/stats') return Promise.resolve(new Response(JSON.stringify({ ...mockStats, inboxCount: 0 })));
                return basis(url, options);
            });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();
            // 2 meldet der Server für den ganzen Ordner, geladen ist nur eine davon.
            await user.click(await screen.findByRole('radio', { name: 'Ungelesen 2' }));
            expect(screen.getByRole('radio', { name: 'Ungelesen 2' })).toBeChecked();
            await user.click(screen.getByRole('radio', { name: 'Alle' }));
            await user.click(screen.getByRole('button', { name: 'Mehr' }));
            await user.click(await screen.findByRole('menuitem', { name: 'Alle als gelesen markieren' }));
            expect(mock).toHaveBeenCalledWith('/api/emails/mark-all-read?folder=inbox', { method: 'POST' });
            expect(await screen.findByText('2 E-Mails als gelesen markiert')).toBeInTheDocument();
            expect(await screen.findByRole('radio', { name: 'Ungelesen' })).toBeInTheDocument();
        });

        it('bietet „Alle als gelesen markieren“ auch an, wenn die Ungelesenen noch nicht geladen sind', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({ '/api/emails/inbox': [mockEmails[1]] });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();
            await screen.findByRole('radio', { name: 'Ungelesen 2' });
            await user.click(screen.getByRole('button', { name: 'Mehr' }));
            await user.click(await screen.findByRole('menuitem', { name: 'Alle als gelesen markieren' }));
            expect(mock).toHaveBeenCalledWith('/api/emails/mark-all-read?folder=inbox', { method: 'POST' });
        });

        it('senkt die Zahl sofort, wenn eine ungelesene Mail geöffnet wird, ohne auf die neuen Ordnerzahlen zu warten', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const basis = mockFetchResponses({ '/api/emails/1': { ...mockEmails[0], isRead: true } });
            let statsAufrufe = 0;
            vi.stubGlobal('fetch', vi.fn((url: string, options?: RequestInit) =>
                url === '/api/emails/stats' && statsAufrufe++ > 0 ? new Promise(() => {}) : basis(url, options)));
            renderEmailCenter();
            await screen.findByRole('radio', { name: 'Ungelesen 2' });
            await user.click(screen.getByText('Angebot für Treppe'));
            expect(await screen.findByRole('radio', { name: 'Ungelesen 1' })).toBeInTheDocument();
        });

        describe('gleichzeitiges Markieren', () => {
            /** `mark-read` hängt, bis der Test antwortet; die Ordnerzahlen kommen nur beim ersten Mal. */
            function mitHaengendemMarkieren() {
                const basis = mockFetchResponses({ '/api/emails/1': { ...mockEmails[0], isRead: true } });
                const offen: ((status: number) => Promise<void>)[] = [];
                let statsAufrufe = 0;
                const mock = vi.fn((url: string, options?: RequestInit) => {
                    if (url === '/api/emails/1/mark-read') {
                        return new Promise(resolve => {
                            offen.push(status => act(async () => { resolve(new Response(null, { status })); }));
                        });
                    }
                    if (url === '/api/emails/stats' && statsAufrufe++ > 0) return new Promise(() => {});
                    return basis(url, options);
                });
                vi.stubGlobal('fetch', mock);
                return { offen, user: userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null }) };
            }
            const mailZeile = () => screen.getAllByTestId('email-listenzeile')[0];

            it('schickt beim Doppelklick nur ein „gelesen“ und zieht nur einmal ab', async () => {
                const { offen, user } = mitHaengendemMarkieren();
                renderEmailCenter();
                await screen.findByRole('radio', { name: 'Ungelesen 2' });
                await user.dblClick(mailZeile());
                await user.click(screen.getByText('Rechnung 2024-001'));
                await user.click(mailZeile());
                for (const antworten of [...offen]) await antworten(200);
                expect(await screen.findByRole('radio', { name: 'Ungelesen 1' })).toBeInTheDocument();
                expect(offen).toHaveLength(1);
            });

            it('versucht es nach einem Fehlschlag beim nächsten Klick noch einmal', async () => {
                vi.spyOn(console, 'error').mockImplementation(() => {});
                const { offen, user } = mitHaengendemMarkieren();
                renderEmailCenter();
                await screen.findByRole('radio', { name: 'Ungelesen 2' });
                await user.click(mailZeile());
                await offen[0](500);
                expect(await screen.findByText('E-Mail konnte nicht als gelesen markiert werden.')).toBeInTheDocument();
                expect(screen.getByRole('radio', { name: 'Ungelesen 2' })).toBeInTheDocument();
                await user.click(mailZeile());
                expect(offen).toHaveLength(2);
                await offen[1](200);
                expect(await screen.findByRole('radio', { name: 'Ungelesen 1' })).toBeInTheDocument();
            });

            it('markiert eine später wieder ungelesene Mail erneut', async () => {
                const { offen, user } = mitHaengendemMarkieren();
                renderEmailCenter();
                await screen.findByRole('radio', { name: 'Ungelesen 2' });
                await user.click(mailZeile());
                await offen[0](200);
                await screen.findByRole('radio', { name: 'Ungelesen 1' });
                // Der Server liefert die Mail beim stillen Neuladen wieder als ungelesen.
                await act(async () => { window.dispatchEvent(new Event(EMAILS_REFRESH_EVENT)); });
                await waitFor(() => expect(mailZeile().querySelector('.font-bold')).not.toBeNull());
                await user.click(mailZeile());
                await waitFor(() => expect(offen).toHaveLength(2));
            });
        });

        it('meldet, wenn „Alle als gelesen markieren“ scheitert, und zeigt wieder die alte Zahl', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const basis = mockFetchResponses();
            vi.stubGlobal('fetch', vi.fn((url: string, options?: RequestInit) =>
                url.startsWith('/api/emails/mark-all-read') ? Promise.resolve(new Response(null, { status: 500 })) : basis(url, options)));
            renderEmailCenter();
            await screen.findByRole('radio', { name: 'Ungelesen 2' });
            await user.click(screen.getByRole('button', { name: 'Mehr' }));
            await user.click(await screen.findByRole('menuitem', { name: 'Alle als gelesen markieren' }));
            expect(await screen.findByText('Fehler beim Markieren als gelesen')).toBeInTheDocument();
            expect(await screen.findByRole('radio', { name: 'Ungelesen 2' })).toBeInTheDocument();
        });

        it('erklärt im (i) des Ordners, dass „gelesen“ je Benutzer gilt', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();
            await user.click(await screen.findByRole('button', { name: 'Mehr zu: Posteingang' }));
            expect(await screen.findByRole('dialog', { name: 'Posteingang' })).toHaveTextContent(/Für deine Kollegen bleibt sie fett/);
        });

        it('dreht die Liste über „Mehr“ auf „Älteste zuerst“', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();
            await screen.findByText('Angebot für Treppe');
            const betreffe = () => screen.getAllByTestId('email-listenzeile').map(z => /Angebot für Treppe|Rechnung 2024-001/.exec(z.textContent ?? '')?.[0]);
            expect(betreffe()).toEqual(['Angebot für Treppe', 'Rechnung 2024-001']);
            await user.click(screen.getByRole('button', { name: 'Mehr' }));
            await user.click(await screen.findByRole('menuitemradio', { name: 'Älteste zuerst' }));
            expect(betreffe()).toEqual(['Rechnung 2024-001', 'Angebot für Treppe']);
            expect(screen.getByText('Älteste E-Mails zuerst')).toBeInTheDocument();
        });

        it('ruft inbox und stats Endpoints auf', async () => {
            renderEmailCenter();
            await waitFor(() => {
                expect(fetchMock).toHaveBeenCalledWith(expect.stringMatching(/^\/api\/emails\/inbox(\?|$)/));
                expect(fetchMock).toHaveBeenCalledWith('/api/emails/stats');
            });
        });
    });

    describe('Zuordnung in der Liste', () => {
        it('zeigt statt des Enum-Texts einen Link zur Anfrage', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            fetchMock = mockFetchResponses({
                '/api/emails/inbox': [{
                    ...mockEmails[0], zuordnungTyp: 'ANFRAGE', anfrageId: 12, anfrageName: 'Garagentor Mustermann',
                }],
            });
            global.fetch = fetchMock as unknown as typeof fetch;
            renderEmailCenter();

            const link = await screen.findByRole('link', { name: 'Anfrage · Garagentor Mustermann öffnen' });
            expect(link).toHaveAttribute('href', '/anfragen?anfrageId=12');
            expect(screen.queryByText('ANFRAGE')).not.toBeInTheDocument();

            await user.click(link);
            expect(await screen.findByText('Anfragen-Seite')).toBeInTheDocument();
        });
    });

    describe('Folder-Navigation', () => {
        it('wechselt zu Gesendet-Ordner', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();
            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());

            await user.click(screen.getByText('Gesendet'));

            await waitFor(() => {
                expect(fetchMock).toHaveBeenCalledWith(expect.stringMatching(/^\/api\/emails\/sent(\?|$)/));
            });
        });

        it('zeigt Steuerberater unter Lieferanten und lädt den neuen Ordner', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();
            await waitFor(() => expect(screen.getByText('Lieferanten')).toBeInTheDocument());

            const lieferanten = screen.getByText('Lieferanten');
            const steuerberater = screen.getByText('Steuerberater');
            expect(lieferanten.compareDocumentPosition(steuerberater) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();

            await user.click(steuerberater);
            await waitFor(() => {
                expect(fetchMock).toHaveBeenCalledWith(expect.stringMatching(/^\/api\/emails\/tax-advisors(\?|$)/));
            });
        });
    });

    describe('E-Mail-Auswahl', () => {
        it('zeigt E-Mail-Details bei Klick', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();

            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());
            await user.click(screen.getByText('Angebot für Treppe'));

            await waitFor(() => {
                // Subject should appear in detail pane
                const headings = screen.getAllByText('Angebot für Treppe');
                expect(headings.length).toBeGreaterThanOrEqual(1);
            });
        });
    });

    describe('Suche', () => {
        it('zeigt Suchfeld an', async () => {
            renderEmailCenter();
            await waitFor(() => {
                expect(screen.getByPlaceholderText(/durchsuchen …$/)).toBeInTheDocument();
            });
        });

        it('sucht ab 2 Zeichen auf dem Server im geöffneten Ordner, nicht in den geladenen Mails', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({
                '/api/emails/suche': { eintraege: [{ ...mockEmails[1], id: 77, subject: 'Rechnung 2019-003', folder: 'inbox' }], hatMehr: false, seite: 0, seitenGroesse: 25 },
            });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();

            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());
            await user.type(screen.getByRole('searchbox', { name: 'E-Mails durchsuchen' }), 'Rechnung');

            // Eine ältere Mail, die gar nicht geladen war, kommt vom Server.
            expect(await screen.findByText('Rechnung 2019-003')).toBeInTheDocument();
            expect(screen.queryByText('Angebot für Treppe')).not.toBeInTheDocument();
            expect(screen.getByText('1 Treffer', { selector: '[data-testid="such-status"]' })).toBeInTheDocument();
            const aufrufe = mock.mock.calls.map(([url]) => String(url)).filter(url => url.startsWith('/api/emails/suche'));
            expect(aufrufe).toEqual(['/api/emails/suche?q=Rechnung&ordner=inbox&page=0&size=25']);
            // Im Ordner-Modus kein Ordner-Schild.
            expect(screen.queryByTestId('email-ordner-chip')).not.toBeInTheDocument();
        });

        it('meldet „keine Treffer“ mit dem Suchbegriff und bietet die Suche in allen Ordnern an', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            vi.stubGlobal('fetch', mockFetchResponses({ '/api/emails/suche': { eintraege: [], hatMehr: false, seite: 0, seitenGroesse: 25 } }));
            renderEmailCenter();
            await screen.findByText('Angebot für Treppe');
            await user.type(screen.getByRole('searchbox', { name: 'E-Mails durchsuchen' }), 'müller geländer');
            expect(await screen.findByText('Keine E-Mails zu „müller geländer“ gefunden.')).toBeInTheDocument();
            await user.click(screen.getByRole('button', { name: 'In allen Ordnern suchen' }));
            expect(screen.getByRole('radio', { name: 'Alle Ordner' })).toBeChecked();
        });
    });

    describe('Suche in Entwürfen', () => {
        it('findet Entwürfe über den Text, auch über Absätze hinweg, und blendet die übrigen aus', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            global.fetch = mockFetchResponses({
                '/api/emails/drafts': [
                    {
                        id: 71, recipient: 'max.mustermann@example.com', subject: 'Angebot Treppe',
                        body: '<p>Maße für die</p><p><strong>Treppe</strong> &amp; Geländer</p>', updatedAt: '2026-10-10T09:00:00',
                    },
                    {
                        id: 72, recipient: 'erika.musterfrau@example.com', subject: 'Rechnung 2026-014',
                        body: '<p>Anbei die Rechnung.</p>', updatedAt: '2026-10-11T09:00:00',
                    },
                ],
            }) as unknown as typeof fetch;
            renderEmailCenter('drafts');
            await screen.findByText('Angebot Treppe');
            expect(screen.getByText('Rechnung 2026-014')).toBeInTheDocument();

            await user.type(screen.getByPlaceholderText(/durchsuchen …$/), 'die Treppe & Geländer');

            await waitFor(() => expect(screen.queryByText('Rechnung 2026-014')).not.toBeInTheDocument());
            expect(screen.getByText('Angebot Treppe')).toBeInTheDocument();
            expect(screen.getByText('Maße für die Treppe & Geländer')).toBeInTheDocument();
        });

        it('trifft keine HTML-Tags im Entwurfstext', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            global.fetch = mockFetchResponses({
                '/api/emails/drafts': [{
                    id: 73, recipient: 'max.mustermann@example.com', subject: 'Aufmaß Balkon',
                    body: '<p><strong>Bitte</strong> prüfen.</p>', updatedAt: '2026-10-10T09:00:00',
                }],
            }) as unknown as typeof fetch;
            renderEmailCenter('drafts');
            await screen.findByText('Aufmaß Balkon');

            await user.type(screen.getByPlaceholderText(/durchsuchen …$/), 'strong');

            await waitFor(() => expect(screen.queryByText('Aufmaß Balkon')).not.toBeInTheDocument());
        });
    });

    describe('Globale Suche', () => {
        it('sucht in allen Ordnern und zeigt an jedem Treffer, wo er liegt', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({
                '/api/emails/suche': {
                    eintraege: [
                        { ...mockEmails[0], id: 81, subject: 'Treppe Mustermann', folder: 'trash' },
                        { ...mockEmails[2], id: 82, subject: 'Re: Treppe Mustermann', folder: 'sent' },
                    ],
                    hatMehr: false, seite: 0, seitenGroesse: 25,
                },
            });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();
            await screen.findByText('Angebot für Treppe');

            await user.click(screen.getByRole('searchbox', { name: 'E-Mails durchsuchen' }));
            await user.click(screen.getByRole('radio', { name: 'Alle Ordner' }));
            await user.type(screen.getByRole('searchbox', { name: 'E-Mails durchsuchen' }), 'Treppe');

            const chips = await screen.findAllByTestId('email-ordner-chip');
            expect(chips.map(chip => chip.textContent)).toEqual(['Liegt in: Papierkorb', 'Liegt in: Gesendet']);
            expect(mock.mock.calls.map(([url]) => String(url))).toContain('/api/emails/suche?q=Treppe&ordner=alle&page=0&size=25');
            // Während der Suche: kein Lese-Filter und keine Sortierung, beides wirkt auf Treffer nicht.
            expect(screen.queryByRole('radiogroup', { name: 'Lesestatus' })).not.toBeInTheDocument();
            expect(screen.queryByRole('button', { name: 'Mehr' })).not.toBeInTheDocument();
        });
    });

    describe('AssignModal – Manuelle Suche (Zuordnung)', () => {
        it('ruft /api/projekte/suche auf bei Projekt-Suche', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const projektResults = [
                { id: 10, bauvorhaben: 'BV Muster Musterstadt', kunde: 'Muster GmbH', auftragsnummer: '2026-003', abgeschlossen: false }
            ];
            fetchMock = mockFetchResponses({
                '/api/emails/1/possible-assignments': { projekte: [], anfragen: [] },
            });
            // Also handle the search endpoint
            const originalMock = fetchMock;
            global.fetch = vi.fn((url: string, options?: RequestInit) => {
                if (typeof url === 'string' && url.startsWith('/api/projekte/suche?q=')) {
                    return Promise.resolve({ ok: true, json: () => Promise.resolve(projektResults) });
                }
                return originalMock(url, options);
            }) as unknown as typeof fetch;

            renderEmailCenter();
            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());

            // Select email to show detail pane
            await user.click(screen.getByText('Angebot für Treppe'));
            await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await waitFor(() => expect(screen.getByRole('menuitem', { name: 'Zuordnen' })).toBeInTheDocument());

            // Open assign modal
            await user.click(screen.getByRole('menuitem', { name: 'Zuordnen' }));
            await waitFor(() => expect(screen.getByText('E-Mail zuordnen')).toBeInTheDocument());

            // Type in manual search
            const searchInput = screen.getByPlaceholderText('Projekt suchen...');
            await user.type(searchInput, 'muster');

            // Advance debounce timer
            await act(async () => { vi.advanceTimersByTime(400); });

            // Should call correct endpoint
            await waitFor(() => {
                expect(global.fetch).toHaveBeenCalledWith(
                    expect.stringContaining('/api/projekte/suche?q=muster')
                );
            });

            // Should show result
            await waitFor(() => {
                expect(screen.getByText('BV Muster Musterstadt')).toBeInTheDocument();
                expect(screen.getByText('Muster GmbH')).toBeInTheDocument();
            });
        });

        it('ruft /api/anfragen auf bei Anfrage-Suche', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const anfrageResults = [
                { id: 20, bauvorhaben: 'Geländer Müller', kundenName: 'Müller Bau', anfragesnummer: 'ANF-2026-005' }
            ];
            fetchMock = mockFetchResponses({
                '/api/emails/1/possible-assignments': { projekte: [], anfragen: [] },
            });
            const originalMock = fetchMock;
            global.fetch = vi.fn((url: string, options?: RequestInit) => {
                if (typeof url === 'string' && url.startsWith('/api/anfragen?q=')) {
                    return Promise.resolve({ ok: true, json: () => Promise.resolve(anfrageResults) });
                }
                return originalMock(url, options);
            }) as unknown as typeof fetch;

            renderEmailCenter();
            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());

            await user.click(screen.getByText('Angebot für Treppe'));
            await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await waitFor(() => expect(screen.getByRole('menuitem', { name: 'Zuordnen' })).toBeInTheDocument());

            await user.click(screen.getByRole('menuitem', { name: 'Zuordnen' }));
            await waitFor(() => expect(screen.getByText('E-Mail zuordnen')).toBeInTheDocument());

            // Switch to Anfrage tab (inside the modal, find by exact text match)
            const allButtons = screen.getAllByRole('button');
            const anfrageTab = allButtons.find(btn => {
                const text = btn.textContent || '';
                return text.includes('Anfrage') && !text.includes('Anfragen');
            });
            await user.click(anfrageTab!);

            // Type search
            const searchInput = screen.getByPlaceholderText('Anfrage suchen...');
            await user.type(searchInput, 'müller');

            await act(async () => { vi.advanceTimersByTime(400); });

            await waitFor(() => {
                expect(global.fetch).toHaveBeenCalledWith(
                    expect.stringContaining('/api/anfragen?q=m')
                );
            });

            // Should show result with kundenName displayed
            await waitFor(() => {
                expect(screen.getByText('Geländer Müller')).toBeInTheDocument();
                expect(screen.getByText('Müller Bau')).toBeInTheDocument();
                expect(screen.getByText('ANF-2026-005')).toBeInTheDocument();
            });
        });

        it('zeigt keine Ergebnisse bei leerem Suchfeld', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            fetchMock = mockFetchResponses({
                '/api/emails/1/possible-assignments': { projekte: [], anfragen: [] },
            });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderEmailCenter();
            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());

            await user.click(screen.getByText('Angebot für Treppe'));
            await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await waitFor(() => expect(screen.getByRole('menuitem', { name: 'Zuordnen' })).toBeInTheDocument());

            await user.click(screen.getByRole('menuitem', { name: 'Zuordnen' }));
            await waitFor(() => expect(screen.getByText('E-Mail zuordnen')).toBeInTheDocument());

            // Don't type anything – no search API call should be made
            await act(async () => { vi.advanceTimersByTime(400); });

            const searchCalls = fetchMock.mock.calls.filter(
                (call: [string, ...unknown[]]) => typeof call[0] === 'string' && (call[0].includes('/api/projekte/suche') || call[0].includes('/api/anfragen?q='))
            );
            expect(searchCalls).toHaveLength(0);
        });
    });

    describe('Optimistic Updates', () => {
        it('entfernt E-Mail sofort aus Liste bei Spam-Markierung', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();

            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());

            // Select email to show detail pane
            await user.click(screen.getByText('Angebot für Treppe'));

            await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await user.click(await screen.findByRole('menuitem', { name: 'Als Spam markieren' }));

            // Email should be optimistically removed
            await waitFor(() => {
                expect(screen.queryByText('Angebot für Treppe')).not.toBeInTheDocument();
            });

            // Spam geht über mark-spam, nicht über move-to-folder
            expect(fetchMock).toHaveBeenCalledWith('/api/emails/1/mark-spam', {
                method: 'POST'
            });
        });

        it('legt die geöffnete Mail mit einem Klick in den Papierkorb, öffnet die nächste und holt sie per „Rückgängig“ zurück', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({ '/api/emails/1': mockEmails[0], '/api/emails/2': mockEmails[1] });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();

            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.click(within(await screen.findByTestId('email-detail-header')).getByRole('button', { name: 'In den Papierkorb (Entf)' }));

            expect(await screen.findByText('E-Mail in den Papierkorb gelegt.')).toBeInTheDocument();
            expect(screen.queryByText('Angebot für Treppe')).not.toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb', expect.objectContaining({ method: 'POST', body: JSON.stringify({ ids: [1] }) }));
            // Die nächste Mail der Liste ist offen.
            expect(await screen.findByRole('heading', { name: 'Rechnung 2024-001' })).toBeInTheDocument();

            await user.click(screen.getByRole('button', { name: 'Rückgängig' }));
            expect(await screen.findByText('E-Mail ist wieder da.')).toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb/zurueckholen', expect.objectContaining({ method: 'POST', body: JSON.stringify({ ids: [1] }) }));
            expect(await screen.findByText('Angebot für Treppe')).toBeInTheDocument();
        });

        it('löscht mit der Entf-Taste die geöffnete Mail, aber nicht beim Tippen im Suchfeld', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({ '/api/emails/1': mockEmails[0], '/api/emails/2': mockEmails[1] });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            await screen.findByRole('heading', { name: 'Angebot für Treppe' });

            await user.click(screen.getByRole('searchbox', { name: 'E-Mails durchsuchen' }));
            await user.keyboard('{Backspace}{Delete}');
            expect(mock).not.toHaveBeenCalledWith('/api/emails/papierkorb', expect.anything());

            (document.activeElement as HTMLElement).blur();
            await user.keyboard('{Delete}');
            expect(await screen.findByText('E-Mail in den Papierkorb gelegt.')).toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb', expect.objectContaining({ body: JSON.stringify({ ids: [1] }) }));
        });

        it('löscht über den Knopf in der Listenzeile, ohne die Mail zu öffnen', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses();
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();
            await screen.findByText('Rechnung 2024-001');
            const zeile = screen.getByText('Rechnung 2024-001').closest('[data-testid="email-listenzeile"]') as HTMLElement;
            await user.click(within(zeile).getByRole('button', { name: 'In den Papierkorb (Entf)' }));
            expect(await screen.findByText('E-Mail in den Papierkorb gelegt.')).toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb', expect.objectContaining({ body: JSON.stringify({ ids: [2] }) }));
            expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument();
            expect(screen.queryByText('Rechnung 2024-001')).not.toBeInTheDocument();
        });

        it('markiert per Sammelleiste nur nicht zugeordnete Mails als Spam und meldet es ohne „Modell lernt“', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const zugeordnet = { ...mockEmails[1], zuordnungTyp: 'PROJEKT', projektId: 41, projektName: 'Garagentor Mustermann' };
            const mock = mockFetchResponses({
                '/api/emails/inbox': [mockEmails[0], zugeordnet],
                '/api/emails/1': mockEmails[0], '/api/emails/2': zugeordnet,
            });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.keyboard('{Control>}');
            await user.click(screen.getByText('Rechnung 2024-001'));
            await user.keyboard('{/Control}');
            await user.click(await screen.findByRole('button', { name: 'Als Spam markieren (1)' }));

            expect(await screen.findByText('Als Spam markiert.')).toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/1/mark-spam', { method: 'POST' });
            expect(mock).not.toHaveBeenCalledWith('/api/emails/2/mark-spam', expect.anything());
        });

        it('zeigt keinen Spam-Knopf in der Sammelleiste, wenn alle markierten Mails zugeordnet sind', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const projekt = { zuordnungTyp: 'PROJEKT', projektId: 41, projektName: 'Garagentor Mustermann' };
            vi.stubGlobal('fetch', mockFetchResponses({
                '/api/emails/inbox': [{ ...mockEmails[0], ...projekt }, { ...mockEmails[1], ...projekt }],
            }));
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.keyboard('{Control>}');
            await user.click(screen.getByText('Rechnung 2024-001'));
            await user.keyboard('{/Control}');
            await screen.findByRole('button', { name: 'Absender sperren (2)' });
            expect(screen.queryByRole('button', { name: /Als Spam markieren/ })).not.toBeInTheDocument();
        });

        it('sperrt den Absender ohne Löschen: Rückfrage nennt den Spam-Ordner, danach lädt die Liste neu', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({ '/api/emails/1': mockEmails[0] });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            const kopf = await screen.findByTestId('email-detail-header');
            await within(kopf).findByRole('heading', { name: 'Angebot für Treppe' });
            await user.click(within(kopf).getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await user.click(await screen.findByRole('menuitem', { name: 'Absender sperren' }));

            const dialog = await screen.findByRole('dialog', { name: 'Absender sperren?' });
            expect(dialog).toHaveTextContent('Alle E-Mails von „max@example.com“ landen ab jetzt im Spam-Ordner, auch die bereits vorhandenen. Es wird nichts gelöscht.');
            const listenAbrufe = () => mock.mock.calls.filter(([url]) => String(url).startsWith('/api/emails/inbox')).length;
            const vorher = listenAbrufe();
            await user.click(within(dialog).getByRole('button', { name: 'Absender sperren' }));

            expect(await screen.findByText('Absender gesperrt. Seine E-Mails liegen jetzt im Spam-Ordner.')).toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/1/block-sender', { method: 'POST' });
            await waitFor(() => expect(listenAbrufe()).toBeGreaterThan(vorher));
        });
    });

    describe('Auto-Polling', () => {
        it('hält den 30-Sekunden-Takt, auch wenn sich die Liste zwischendurch ändert', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();
            const betreff = String(mockEmails.find(e => e.direction === 'IN')?.subject);
            await user.click(await screen.findByText(betreff));
            const kopf = await screen.findByTestId('email-detail-header');
            await within(kopf).findByRole('heading', { name: betreff });
            const listenAbrufe = () => fetchMock.mock.calls.filter(c => String(c[0]).startsWith('/api/emails/inbox?')).length;

            await act(async () => { vi.advanceTimersByTime(20000); });
            await user.click(within(kopf).getByRole('button', { name: 'In den Papierkorb (Entf)' }));
            expect(await screen.findByText('E-Mail in den Papierkorb gelegt.')).toBeInTheDocument();
            const vorher = listenAbrufe();

            await act(async () => { vi.advanceTimersByTime(10500); });
            await waitFor(() => expect(listenAbrufe()).toBeGreaterThan(vorher));
        });

        it('aktualisiert E-Mails nach 30 Sekunden', async () => {
            renderEmailCenter();

            const inboxMatcher = (c: [string, ...unknown[]]) =>
                typeof c[0] === 'string' && c[0].startsWith('/api/emails/inbox');

            await waitFor(() => expect(fetchMock.mock.calls.some(inboxMatcher)).toBe(true));

            const callsBefore = fetchMock.mock.calls.filter(inboxMatcher).length;

            // Advance timers by 30 seconds
            await act(async () => {
                vi.advanceTimersByTime(30000);
            });

            await waitFor(() => {
                const callsAfter = fetchMock.mock.calls.filter(inboxMatcher).length;
                expect(callsAfter).toBeGreaterThan(callsBefore);
            });
        });

        it('kürzt die Liste nicht, wenn mehr als 200 geladen sind: der stille Abruf fragt höchstens 200 an, „Weitere laden“ bleibt', async () => {
            const spam = Array.from({ length: 260 }, (_, i) => ({
                ...mockEmails[0], id: 5000 + i, folder: 'spam', subject: `Werbung ${i + 1}`, sentAt: '2026-12-01T09:00:00',
            }));
            const basis = mockFetchResponses();
            const listenAbrufe: string[] = [];
            const neuOben = { ...mockEmails[0], id: 9999, folder: 'spam', subject: 'Neu oben', sentAt: '2026-12-13T09:00:00' };
            let mitNeuer = false;
            const mock = vi.fn((url: string, options?: RequestInit) => {
                if (url.startsWith('/api/emails/spam?')) {
                    listenAbrufe.push(url);
                    const params = new URL(url, 'http://x').searchParams;
                    const offset = Number(params.get('offset'));
                    const limit = Math.min(Number(params.get('limit')), 200); // Server-Grenze
                    return Promise.resolve({ ok: true, json: () => Promise.resolve((mitNeuer ? [neuOben, ...spam] : spam).slice(offset, offset + limit)) });
                }
                return basis(url, options);
            });
            global.fetch = mock as unknown as typeof fetch;
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            renderEmailCenter('spam');

            await screen.findByText('Werbung 50');
            for (const letzte of [100, 150, 200, 250]) {
                await user.click(await screen.findByRole('button', { name: 'Weitere laden' }));
                await screen.findByText(`Werbung ${letzte}`);
            }
            // Inzwischen ist oben eine neue Mail dazugekommen: die ersten 200 haben sich um eins verschoben.
            mitNeuer = true;

            await act(async () => { vi.advanceTimersByTime(30000); });

            await screen.findByText('Neu oben');
            expect(listenAbrufe.at(-1)).toContain('limit=200');
            expect(screen.getAllByText(/^Werbung \d+$/)).toHaveLength(250);
            expect(screen.getAllByText('Werbung 200')).toHaveLength(1);
            expect(screen.getByRole('button', { name: 'Weitere laden' })).toBeInTheDocument();
        });

        it('aktualisiert Stats nach 30 Sekunden', async () => {
            renderEmailCenter();

            await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/emails/stats'));

            const callsBefore = fetchMock.mock.calls.filter(c => c[0] === '/api/emails/stats').length;

            await act(async () => {
                vi.advanceTimersByTime(30000);
            });

            await waitFor(() => {
                const callsAfter = fetchMock.mock.calls.filter(c => c[0] === '/api/emails/stats').length;
                expect(callsAfter).toBeGreaterThan(callsBefore);
            });
        });
    });

    describe('E-Mails abrufen', () => {
        const neueMail = { ...mockEmails[0], id: 77, subject: 'Mail ist raus', isRead: true };

        /** Der Abruf hängt, bis der Test ihn freigibt; erst danach kennt der Server die neue Mail. */
        function mitAbruf(overrides: Record<string, unknown> = {}) {
            const basis = mockFetchResponses(overrides);
            const stand = { fertig: false };
            let antworten!: () => void;
            const mock = vi.fn((url: string, options?: RequestInit) => {
                if (url === '/api/emails/abrufen') {
                    return new Promise(resolve => {
                        antworten = () => { stand.fertig = true; resolve(new Response(JSON.stringify({ status: 'FERTIG', meldung: 'Alles geholt.' }))); };
                    });
                }
                if (stand.fertig && url.startsWith('/api/emails/inbox?')) {
                    return Promise.resolve({ ok: true, json: () => Promise.resolve([neueMail, ...mockEmails.slice(0, 2)]) });
                }
                return basis(url, options);
            });
            global.fetch = mock as unknown as typeof fetch;
            const aufrufe = (anfang: string) => mock.mock.calls.filter(([url]) => url.startsWith(anfang)).length;
            return { aufrufe, gibFrei: () => act(async () => { antworten(); }) };
        }
        const nutzer = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });

        it('zeigt danach die neue Mail und frische Zahlen, die geöffnete Mail bleibt', async () => {
            const { aufrufe, gibFrei } = mitAbruf({ '/api/emails/2': mockEmails[1] });
            const user = nutzer();
            renderEmailCenter();
            await user.click(await screen.findByText('Rechnung 2024-001'));
            const kopf = await screen.findByRole('heading', { name: 'Rechnung 2024-001' });
            await user.click(screen.getByRole('button', { name: 'E-Mails abrufen' }));
            const zahlenVorher = aufrufe('/api/emails/stats');
            await gibFrei();

            expect(await screen.findByText('Mail ist raus')).toBeInTheDocument();
            expect(aufrufe('/api/emails/stats')).toBeGreaterThan(zahlenVorher);
            expect(kopf).toBeInTheDocument();
        });

        it('zeigt nach einem Ordnerwechsel nicht die Liste des alten Ordners, zurück im Posteingang aber die neue Mail', async () => {
            const { aufrufe, gibFrei } = mitAbruf();
            const user = nutzer();
            renderEmailCenter();
            await screen.findByText('Angebot für Treppe');
            await user.click(screen.getByRole('button', { name: 'E-Mails abrufen' }));
            await user.click(screen.getByRole('button', { name: /^Gesendet/ }));
            await screen.findByText('Re: Terminbestätigung');
            const gesendetVorher = aufrufe('/api/emails/sent');
            const posteingangVorher = aufrufe('/api/emails/inbox');
            await gibFrei();

            await waitFor(() => expect(aufrufe('/api/emails/sent')).toBeGreaterThan(gesendetVorher));
            expect(aufrufe('/api/emails/inbox')).toBe(posteingangVorher);
            expect(screen.getByText('Re: Terminbestätigung')).toBeInTheDocument();
            expect(screen.queryByText('Mail ist raus')).not.toBeInTheDocument();

            await user.click(screen.getByRole('button', { name: /^Posteingang/ }));
            expect(await screen.findByText('Mail ist raus')).toBeInTheDocument();
        });

        it('lässt Suchbegriff und Treffer stehen und holt die Treffer still neu', async () => {
            const { aufrufe, gibFrei } = mitAbruf({ '/api/emails/suche': { eintraege: [mockEmails[1]], hatMehr: false } });
            const user = nutzer();
            renderEmailCenter();
            const feld = await screen.findByRole('searchbox', { name: 'E-Mails durchsuchen' });
            await user.type(feld, 'rechnung');
            await act(async () => { await vi.advanceTimersByTimeAsync(400); });
            await screen.findByText('1 Treffer', { selector: '[data-testid="such-status"]' });
            await user.click(screen.getByRole('button', { name: 'E-Mails abrufen' }));
            const sucheVorher = aufrufe('/api/emails/suche');
            await gibFrei();

            await waitFor(() => expect(aufrufe('/api/emails/suche')).toBeGreaterThan(sucheVorher));
            expect(feld).toHaveValue('rechnung');
            expect(screen.getByText('Rechnung 2024-001')).toBeInTheDocument();
        });
    });

    describe('Späte Antworten der Mail-Liste', () => {
        const nutzer = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });

        /** Hält den Inhalt der Posteingang-Antworten zurück, für die `haelt` zutrifft. */
        function mitHaengenderAntwort(posteingang: (url: string) => unknown, haelt: (url: string) => boolean, overrides: Record<string, unknown> = {}) {
            const basis = mockFetchResponses(overrides);
            const offen: (() => void)[] = [];
            const mock = vi.fn((url: string, options?: RequestInit) => {
                if (!url.startsWith('/api/emails/inbox?')) return basis(url, options);
                const daten = posteingang(url);
                return Promise.resolve({
                    ok: true,
                    json: () => haelt(url) ? new Promise(resolve => { offen.push(() => resolve(daten)); }) : Promise.resolve(daten),
                });
            });
            global.fetch = mock as unknown as typeof fetch;
            return { offen, gibFrei: () => act(async () => { offen.splice(0).forEach(frei => frei()); }) };
        }

        it('verwirft die Liste des alten Ordners, auch wenn ihr Inhalt erst nach dem Wechsel ankommt', async () => {
            const { offen, gibFrei } = mitHaengenderAntwort(() => mockEmails.slice(0, 2), () => true);
            renderEmailCenter();
            await waitFor(() => expect(offen).toHaveLength(1));
            await nutzer().click(screen.getByRole('button', { name: /^Gesendet/ }));
            await screen.findByText('Re: Terminbestätigung');
            await gibFrei();
            expect(screen.getByText('Re: Terminbestätigung')).toBeInTheDocument();
            expect(screen.queryByText('Angebot für Treppe')).not.toBeInTheDocument();
        });

        it('hängt nachgeladene Mails nicht an die Liste eines anderen Ordners', async () => {
            const viele = Array.from({ length: 60 }, (_, i) => ({ ...mockEmails[0], id: 5000 + i, subject: `Anfrage ${i + 1}` }));
            const { offen, gibFrei } = mitHaengenderAntwort(
                url => { const offset = Number(new URL(url, 'http://x').searchParams.get('offset')); return viele.slice(offset, offset + 50); },
                url => url.includes('offset=50'));
            const user = nutzer();
            renderEmailCenter();
            await user.click(await screen.findByRole('button', { name: 'Weitere laden' }));
            await waitFor(() => expect(offen).toHaveLength(1));
            await user.click(screen.getByRole('button', { name: /^Gesendet/ }));
            await screen.findByText('Re: Terminbestätigung');
            await gibFrei();
            expect(screen.queryByText('Anfrage 55')).not.toBeInTheDocument();
        });

        it('überschreibt die frischere Liste nicht mit einem älteren Ladevorgang desselben Ordners', async () => {
            let abruf = 0;
            const neu = { ...mockEmails[0], id: 77, subject: 'Mail ist raus' };
            const { offen, gibFrei } = mitHaengenderAntwort(
                () => (++abruf === 1 ? mockEmails.slice(0, 2) : [neu, ...mockEmails.slice(0, 2)]), () => abruf === 1);
            renderEmailCenter();
            await waitFor(() => expect(offen).toHaveLength(1));
            await act(async () => { window.dispatchEvent(new Event('emails:refresh')); });
            await waitFor(() => expect(abruf).toBeGreaterThan(1));
            await gibFrei();
            expect(await screen.findByText('Mail ist raus')).toBeInTheDocument();
        });

        it('mischt beim stillen Neuladen keine Mails des vorigen Ordners unter, solange der neue noch lädt', async () => {
            const liste = (anzahl: number, ab: number, name: string) =>
                Array.from({ length: anzahl }, (_, i) => ({ ...mockEmails[0], id: ab + i, subject: `${name} ${i + 1}` }));
            const werbung = liste(250, 5000, 'Werbung');
            const anfragen = liste(260, 7000, 'Anfrage');
            const seite = (alle: unknown[], url: string) => {
                const params = new URL(url, 'http://x').searchParams;
                const offset = Number(params.get('offset'));
                return alle.slice(offset, offset + Number(params.get('limit')));
            };
            let abruf = 0;
            const { offen, gibFrei } = mitHaengenderAntwort(url => { abruf++; return seite(anfragen, url); }, () => abruf === 1);
            const basis = global.fetch;
            global.fetch = ((url: string, options?: RequestInit) => url.startsWith('/api/emails/spam?')
                ? Promise.resolve({ ok: true, json: () => Promise.resolve(seite(werbung, url)) }) : basis(url, options)) as unknown as typeof fetch;
            const user = nutzer();
            renderEmailCenter('spam');
            for (const letzte of [100, 150, 200, 250]) {
                await user.click(await screen.findByRole('button', { name: 'Weitere laden' }));
                await screen.findByText(`Werbung ${letzte}`);
            }
            await user.click(screen.getByRole('button', { name: /^Posteingang/ }));
            await waitFor(() => expect(offen).toHaveLength(1));
            await act(async () => { window.dispatchEvent(new Event('emails:refresh')); });
            await waitFor(() => expect(abruf).toBeGreaterThan(1));
            await gibFrei();
            expect(await screen.findByText('Anfrage 1')).toBeInTheDocument();
            expect(screen.queryAllByText(/^Werbung/)).toHaveLength(0);
        });

        it('beendet die Ladeanzeige eines Ordners nicht, weil ein verlassener Ordner fertig ist', async () => {
            const { offen, gibFrei } = mitHaengenderAntwort(() => mockEmails.slice(0, 2), () => true);
            const user = nutzer();
            renderEmailCenter('sent');
            await screen.findByText('Re: Terminbestätigung');
            await user.click(screen.getByRole('button', { name: /^Posteingang/ }));
            await waitFor(() => expect(offen).toHaveLength(1));
            const basis = global.fetch;
            global.fetch = ((url: string, options?: RequestInit) => url.startsWith('/api/emails/spam?')
                ? new Promise(() => {}) : basis(url, options)) as unknown as typeof fetch;
            await user.click(screen.getByRole('button', { name: /^Spam/ }));
            await gibFrei();
            expect(screen.queryByText('Angebot für Treppe')).not.toBeInTheDocument();
            expect(screen.queryByText('Re: Terminbestätigung')).not.toBeInTheDocument();
        });
    });

    describe('Neue E-Mail schreiben', () => {
        it('öffnet Compose-Dialog bei Klick auf Neue E-Mail', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();

            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());

            const newEmailBtn = screen.getByRole('button', { name: /Neue E-Mail/i });
            await user.click(newEmailBtn);

            // Compose form should appear - look for "E-Mail senden" or "Abbrechen" button
            await waitFor(() => {
                expect(screen.getByText('E-Mail senden')).toBeInTheDocument();
            });
        });
    });

    describe('Resizable Columns und Collapsible Sidebar', () => {
        it('initialisiert Spaltenbreiten und Splitter', async () => {
            renderEmailCenter();
            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());

            expect(screen.getByTitle('Ordnerspalte verschieben')).toBeInTheDocument();
            expect(screen.getByTitle('Listenbreite verschieben')).toBeInTheDocument();
        });

        it('kann Ordnerleiste ein- und ausklappen', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter();
            await waitFor(() => expect(screen.getByText('Angebot für Treppe')).toBeInTheDocument());

            const collapseBtn = screen.getByTitle('Ordnerleiste einklappen');
            await user.click(collapseBtn);

            expect(screen.getByTitle('Ordnerleiste ausklappen')).toBeInTheDocument();
            expect(localStorage.getItem('email_center_sidebar_collapsed')).toBe('true');
        });
    });

    describe('Verläufe in der Liste und Allen antworten', () => {
        const anfrage = {
            id: 16, type: 'EMAIL', direction: 'IN' as const, subject: 'Anfrage Terrasse',
            fromAddress: 'max@example.com', body: 'Ich hätte gerne ein Angebot.',
            sentAt: '2026-09-16T09:00:00', isRead: false, zuordnungTyp: 'KEINE', attachments: [],
            threadRootId: 16, replyCount: 2,
        };
        // Hängt an unserer Antwort (id 99, liegt in "Gesendet") – der Parent ist im Posteingang nicht geladen.
        const nachfrage = {
            id: 17, type: 'EMAIL', direction: 'IN' as const, subject: 'Re: Anfrage Terrasse',
            fromAddress: 'max@example.com', recipient: 'handwerk@example.com, erika@example.com',
            cc: 'architekt@example.org', body: 'Wie gewünscht die Bilder.',
            sentAt: '2026-09-17T09:00:00', isRead: false, zuordnungTyp: 'KEINE', attachments: [],
            parentEmailId: 99, threadRootId: 16, replyCount: 2,
        };
        const threadOf = (focusedEmailId: number) => ({
            rootEmailId: 16, focusedEmailId,
            emails: [anfrage, nachfrage].map(e => ({ ...e, htmlBody: `<p>${e.body}</p>` })),
        });

        function setup() {
            const mock = mockFetchResponses({
                '/api/emails/inbox': [nachfrage, anfrage],
                '/api/emails/16': anfrage, '/api/emails/17': nachfrage,
                '/api/emails/16/thread': threadOf(16), '/api/emails/17/thread': threadOf(17),
                '/api/emails/absender-postfaecher': [{ id: 1, emailAdresse: 'handwerk@example.com', anzeigename: null, eigenes: false, hauptpostfach: true }],
            });
            vi.stubGlobal('fetch', mock);
            return mock;
        }

        it('zeigt einen Verlauf als eine Zeile, auch wenn die verbindende Antwort in "Gesendet" liegt', async () => {
            setup();
            renderEmailCenter();
            expect(await screen.findByText('Re: Anfrage Terrasse')).toBeInTheDocument();
            expect(screen.queryByText('Anfrage Terrasse')).not.toBeInTheDocument();
            expect(screen.getAllByText('3 Nachrichten')).toHaveLength(1);
        });

        it('markiert beim Öffnen alle ungelesenen Nachrichten des Verlaufs als gelesen', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = setup();
            renderEmailCenter();
            await user.click(await screen.findByText('Re: Anfrage Terrasse'));
            await waitFor(() => {
                expect(mock).toHaveBeenCalledWith('/api/emails/16/mark-read', { method: 'POST' });
                expect(mock).toHaveBeenCalledWith('/api/emails/17/mark-read', { method: 'POST' });
            });
        });

        it('legt beim Löschen einer Zeile den ganzen Verlauf in den Papierkorb', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = setup();
            renderEmailCenter();
            await user.click(await screen.findByText('Re: Anfrage Terrasse'));
            await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await user.click(await screen.findByText('In Papierkorb'));
            await waitFor(() => {
                expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb', expect.objectContaining({ body: JSON.stringify({ ids: [16, 17] }) }));
            });
            expect(screen.queryByText('Re: Anfrage Terrasse')).not.toBeInTheDocument();
            expect(screen.getByText('2 E-Mails in den Papierkorb gelegt.')).toBeInTheDocument();
        });

        it('belegt bei "Allen antworten" An und CC ohne eigene Adresse vor', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            setup();
            renderEmailCenter();
            await user.click(await screen.findByText('Re: Anfrage Terrasse'));
            const header = await screen.findByTestId('email-detail-header');
            await user.click(within(header).getByRole('button', { name: /Allen antworten/i }));
            await waitFor(() => expect(screen.getByText('E-Mail senden')).toBeInTheDocument());
            expect(screen.getByTitle('max@example.com')).toBeInTheDocument();
            expect(screen.getByTitle('erika@example.com')).toBeInTheDocument();
            expect(screen.getByTitle('architekt@example.org')).toBeInTheDocument();
            expect(screen.queryByTitle(/handwerk@example\.com/)).not.toBeInTheDocument();
        });
    });

    describe('Thread-Kundenempfänger und Antwort-Logik', () => {
        it('setzt beim Antworten auf eine Ausgangsmail den Kunden als Zieladresse, nicht die eigene Adresse', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const outEmail = {
                id: 42,
                type: 'EMAIL',
                direction: 'OUT' as const,
                subject: 'Angebot Metallgeländer',
                sender: 'Musterbetrieb GmbH',
                fromAddress: 'info@musterbetrieb.example',
                recipient: 'kunde@architekt-muster.example',
                body: 'Hier ist das Angebot.',
                sentAt: new Date().toISOString(),
                isRead: true,
                zuordnungTyp: 'KEINE',
                attachments: []
            };

            vi.stubGlobal('fetch', mockFetchResponses({
                '/api/emails/sent': [outEmail],
                '/api/emails/42': outEmail,
                '/api/emails/42/thread': {
                    rootEmailId: 42,
                    focusedEmailId: 42,
                    emails: [{
                        id: 42,
                        subject: 'Angebot Metallgeländer',
                        fromAddress: 'info@musterbetrieb.example',
                        recipient: 'kunde@architekt-muster.example',
                        direction: 'OUT',
                        sentAt: new Date().toISOString(),
                        attachments: []
                    }]
                }
            }));

            renderEmailCenter('sent');
            await waitFor(() => expect(screen.getByText('Angebot Metallgeländer')).toBeInTheDocument());

            // E-Mail auswählen
            await user.click(screen.getByText('Angebot Metallgeländer'));
            await waitFor(() => expect(screen.getByText('Hier ist das Angebot.')).toBeInTheDocument());

            // Auf "Antworten" im Header klicken
            const replyBtn = screen.getAllByRole('button', { name: /Antworten/i })[0];
            await user.click(replyBtn);

            // Compose-Formular öffnet sich: Empfängerfeld muss den Kunden enthalten und NICHT die eigene Adresse!
            await waitFor(() => expect(screen.getByText('E-Mail senden')).toBeInTheDocument());
            expect(screen.getByTitle('kunde@architekt-muster.example')).toBeInTheDocument();
        });
        it('behält beim Antworten auf eine Rundmail alle Empfänger mit ihren jeweiligen Namen', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const roundmail = {
                id: 43,
                type: 'EMAIL',
                direction: 'OUT' as const,
                subject: 'Rundmail Protokoll',
                sender: 'Musterbetrieb GmbH',
                fromAddress: 'info@musterbetrieb.example',
                recipient: '"Anna" <anna@example.com>, "Ben" <ben@example.com>',
                body: 'Anbei das Protokoll.',
                sentAt: new Date().toISOString(),
                isRead: true,
                zuordnungTyp: 'KEINE',
                kundeName: 'Muster Architekten',
                attachments: []
            };

            vi.stubGlobal('fetch', mockFetchResponses({
                '/api/emails/sent': [roundmail],
                '/api/emails/43': roundmail,
                '/api/emails/43/thread': {
                    rootEmailId: 43,
                    focusedEmailId: 43,
                    emails: [{
                        id: 43,
                        subject: 'Rundmail Protokoll',
                        fromAddress: 'info@musterbetrieb.example',
                        recipient: '"Anna" <anna@example.com>, "Ben" <ben@example.com>',
                        direction: 'OUT',
                        sentAt: new Date().toISOString(),
                        attachments: []
                    }]
                }
            }));

            renderEmailCenter('sent');
            await waitFor(() => expect(screen.getByText('Rundmail Protokoll')).toBeInTheDocument());

            await user.click(screen.getByText('Rundmail Protokoll'));
            await waitFor(() => expect(screen.getByText('Anbei das Protokoll.')).toBeInTheDocument());

            const replyBtn = screen.getAllByRole('button', { name: /Antworten/i })[0];
            await user.click(replyBtn);

            await waitFor(() => expect(screen.getByText('E-Mail senden')).toBeInTheDocument());

            // Beide Empfänger müssen mit ihren eigenen Namen enthalten sein
            expect(screen.getByTitle('"Anna" <anna@example.com>')).toBeInTheDocument();
            expect(screen.getByTitle('"Ben" <ben@example.com>')).toBeInTheDocument();
        });

        it('behält E-Mail-Adresse im Zitatkopf sichtbar dank HTML-Maskierung', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const emailWithBrackets = {
                id: 44,
                type: 'EMAIL',
                direction: 'OUT' as const,
                subject: 'Re: Sichtbarer Zitatkopf',
                sender: 'Musterbetrieb GmbH',
                fromAddress: 'info@musterbetrieb.example',
                recipient: '"Anna" <anna@example.com>',
                body: 'Klarer Textkörper',
                sentAt: '2026-09-11T16:00:00',
                isRead: true,
                zuordnungTyp: 'KEINE',
                attachments: []
            };

            vi.stubGlobal('fetch', mockFetchResponses({
                '/api/emails/sent': [emailWithBrackets],
                '/api/emails/44': emailWithBrackets,
                '/api/emails/44/thread': {
                    rootEmailId: 44,
                    focusedEmailId: 44,
                    emails: [emailWithBrackets]
                }
            }));

            renderEmailCenter('sent');
            await waitFor(() => expect(screen.getByText('Re: Sichtbarer Zitatkopf')).toBeInTheDocument());

            await user.click(screen.getByText('Re: Sichtbarer Zitatkopf'));
            await waitFor(() => expect(screen.getByText('Klarer Textkörper')).toBeInTheDocument());

            const replyBtn = screen.getAllByRole('button', { name: /Antworten/i })[0];
            await user.click(replyBtn);

            await waitFor(() => expect(screen.getByText('E-Mail senden')).toBeInTheDocument());

            // Die Adresse darf im Editor nicht als HTML-Tag verschwinden, sondern muss als Text sichtbar sein
            await waitFor(() => {
                expect(screen.getByText(/schrieben Sie an/i)).toBeInTheDocument();
                expect(screen.getByText(/<anna@example.com>/i)).toBeInTheDocument();
            });
        });

        it('zeigt Toast-Fehler wenn /api/emails/absender-postfaecher fehlschlaegt', async () => {
            vi.stubGlobal('fetch', vi.fn((url: string) => {
                if (url.includes('/api/emails/absender-postfaecher')) {
                    return Promise.resolve({ ok: false, status: 500, json: () => Promise.resolve([]) } as Response);
                }
                if (url.includes('/api/emails/stats')) {
                    return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(mockStats) } as Response);
                }
                if (url.includes('/api/emails/inbox')) {
                    return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve([]) } as Response);
                }
                return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve([]) } as Response);
            }));

            renderEmailCenter('inbox');
            expect(await screen.findByText('Eigene Absenderadressen konnten nicht geladen werden.')).toBeInTheDocument();
        });

        it('laesst Empfaengerfeld leer und warnt per Toast wenn alle Empfaenger eigene Adressen sind', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const selfSentEmail = {
                id: 45,
                type: 'EMAIL',
                direction: 'OUT' as const,
                subject: 'Selbst gesendete Notiz',
                sender: 'Musterbetrieb GmbH',
                fromAddress: 'info@musterbetrieb.example',
                recipient: 'info@musterbetrieb.example',
                body: 'Nur eine interne Notiz an mich selbst.',
                sentAt: '2026-09-11T16:00:00',
                isRead: true,
                zuordnungTyp: 'KEINE',
                attachments: []
            };

            vi.stubGlobal('fetch', mockFetchResponses({
                '/api/emails/sent': [selfSentEmail],
                '/api/emails/45': selfSentEmail,
                '/api/emails/45/thread': {
                    rootEmailId: 45,
                    focusedEmailId: 45,
                    emails: [selfSentEmail]
                },
                '/api/emails/absender-postfaecher': [{ id: 1, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: false, hauptpostfach: true }]
            }));

            renderEmailCenter('sent');
            await waitFor(() => expect(screen.getByText('Selbst gesendete Notiz')).toBeInTheDocument());

            await user.click(screen.getByText('Selbst gesendete Notiz'));
            await waitFor(() => expect(screen.getByText('Nur eine interne Notiz an mich selbst.')).toBeInTheDocument());

            const replyBtn = screen.getAllByRole('button', { name: /Antworten/i })[0];
            await user.click(replyBtn);

            await waitFor(() => expect(screen.getByText('E-Mail senden')).toBeInTheDocument());

            // Toast-Hinweis muss erscheinen
            expect(await screen.findByText('Kein externer Empfänger gefunden – bitte Empfänger manuell eingeben.')).toBeInTheDocument();

            // Eigene Adresse darf keinesfalls im Empfängerfeld stehen!
            expect(screen.queryByTitle('info@musterbetrieb.example')).not.toBeInTheDocument();

            // Ohne ermittelbaren Empfänger muss das An-Feld eintragbar sein (sonst Sackgasse)
            expect(screen.getByRole('textbox', { name: 'Empfänger' })).not.toHaveAttribute('readonly');

            // Zitatkopf ohne unvollständiges "an :"
            expect(screen.getByText(/schrieben Sie:/i)).toBeInTheDocument();
            expect(screen.queryByText(/schrieben Sie an :/i)).not.toBeInTheDocument();
        });


    });

    describe('Löschen mit Fehlerprüfung', () => {
        /** Lässt Aufrufe auf den genannten Adressen scheitern, alles andere wie gehabt. */
        function mitLoeschFehlern(basis: ReturnType<typeof mockFetchResponses>, fehler: Record<string, () => Response>) {
            const mock = vi.fn((url: string, options?: RequestInit) => {
                if ((options?.method === 'DELETE' || options?.method === 'POST') && fehler[url]) return Promise.resolve(fehler[url]());
                return basis(url, options);
            });
            vi.stubGlobal('fetch', mock);
            return mock;
        }

        it('zeigt die Mail wieder an und meldet den Grund vom Server, wenn das Löschen scheitert', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            mitLoeschFehlern(mockFetchResponses({
                '/api/emails/1': mockEmails[0],
                '/api/emails/1/thread': { rootEmailId: 1, focusedEmailId: 1, emails: [mockEmails[0]] },
            }), {
                '/api/emails/papierkorb': () => new Response(JSON.stringify({ message: 'Der Mailserver ist gerade nicht erreichbar.' }), { status: 503 }),
            });
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.click(within(await screen.findByTestId('email-detail-header')).getByRole('button', { name: 'In den Papierkorb (Entf)' }));

            expect(await screen.findByText('Der Mailserver ist gerade nicht erreichbar.')).toBeInTheDocument();
            // Die Liste kommt neu vom Server – die Mail steht wieder drin.
            expect(await screen.findByText('Angebot für Treppe')).toBeInTheDocument();
        });

        it('bietet im Papierkorb kein Löschen an: kein Knopf, keine Entf-Taste, kein endgültiges Löschen', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({
                '/api/emails/trash': [mockEmails[0], mockEmails[1]],
                '/api/emails/1': mockEmails[0], '/api/emails/2': mockEmails[1],
            });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter('trash');
            await user.click(await screen.findByText('Angebot für Treppe'));
            const kopf = await screen.findByTestId('email-detail-header');
            await within(kopf).findByRole('heading', { name: 'Angebot für Treppe' });
            expect(within(kopf).getByRole('button', { name: 'Wiederherstellen' })).toBeInTheDocument();
            expect(screen.queryByRole('button', { name: /Endgültig|In den Papierkorb/ })).not.toBeInTheDocument();

            (document.activeElement as HTMLElement).blur();
            await user.keyboard('{Delete}');

            // Zwei markiert: Die Sammelleiste bietet „Wiederherstellen“, aber kein Löschen.
            await user.keyboard('{Control>}');
            await user.click(screen.getByText('Rechnung 2024-001'));
            await user.keyboard('{/Control}');
            expect(await screen.findByRole('button', { name: 'Wiederherstellen (2)' })).toBeInTheDocument();
            expect(screen.queryByRole('button', { name: /Endgültig löschen|In Papierkorb/ })).not.toBeInTheDocument();

            expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
            const aufrufe = mock.mock.calls.map(([url]) => String(url));
            expect(aufrufe.some(url => url.includes('/permanent'))).toBe(false);
            expect(aufrufe).not.toContain('/api/emails/papierkorb');
        });

        it('stellt im Papierkorb den ganzen Verlauf in seinen Ursprungsordner wieder her', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const anfrage = {
                id: 16, type: 'EMAIL', direction: 'IN' as const, subject: 'Anfrage Terrasse',
                fromAddress: 'max@example.com', body: 'Ich hätte gerne ein Angebot.',
                sentAt: '2026-09-16T09:00:00', isRead: true, zuordnungTyp: 'KEINE', attachments: [], threadRootId: 16,
            };
            const nachfrage = { ...anfrage, id: 17, subject: 'Re: Anfrage Terrasse', parentEmailId: 16, sentAt: '2026-09-17T09:00:00' };
            const mock = mockFetchResponses({
                '/api/emails/trash': [nachfrage, anfrage],
                '/api/emails/16': anfrage, '/api/emails/17': nachfrage,
                '/api/emails/17/thread': { rootEmailId: 16, focusedEmailId: 17, emails: [anfrage, nachfrage] },
            });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter('trash');
            await user.click(await screen.findByText('Re: Anfrage Terrasse'));
            await user.click(within(await screen.findByTestId('email-detail-header')).getByRole('button', { name: 'Wiederherstellen' }));

            expect(await screen.findByText('2 E-Mails sind wieder da.')).toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb/zurueckholen', expect.objectContaining({ method: 'POST', body: JSON.stringify({ ids: [16, 17] }) }));
            expect(mock).not.toHaveBeenCalledWith('/api/emails/bulk/move-to-folder', expect.anything());
            expect(screen.queryByText('Re: Anfrage Terrasse')).not.toBeInTheDocument();
        });

        it('stellt mehrere markierte Mails aus dem Papierkorb wieder her', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({
                '/api/emails/trash': [mockEmails[0], mockEmails[1]],
                '/api/emails/1': mockEmails[0], '/api/emails/2': mockEmails[1],
            });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter('trash');
            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.keyboard('{Control>}');
            await user.click(screen.getByText('Rechnung 2024-001'));
            await user.keyboard('{/Control}');
            await user.click(await screen.findByRole('button', { name: 'Wiederherstellen (2)' }));

            expect(await screen.findByText('2 E-Mails sind wieder da.')).toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb/zurueckholen', expect.objectContaining({ body: JSON.stringify({ ids: [1, 2] }) }));
            expect(mock).not.toHaveBeenCalledWith('/api/emails/bulk/move-to-folder', expect.anything());
            expect(screen.queryByText('Angebot für Treppe')).not.toBeInTheDocument();
            expect(screen.queryByText('Rechnung 2024-001')).not.toBeInTheDocument();
        });

        /** „Verschieben nach“ → Ziel per Tastatur (Klicks im Radix-Untermenü kommen in jsdom nicht an). */
        async function waehleImUntermenue(user: ReturnType<typeof userEvent.setup>, ziel: string) {
            (await screen.findByRole('menuitem', { name: 'Verschieben nach' })).focus();
            await user.keyboard('{ArrowRight}');
            const eintrag = await screen.findByRole('menuitem', { name: ziel });
            eintrag.focus();
            await user.keyboard('{Enter}');
        }

        /** Sucht in „Alle Ordner“ und öffnet den einen Treffer. */
        async function oeffneTrefferAusAllenOrdnern(ordner: string, treffer: Record<string, unknown>) {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({
                '/api/emails/suche': { eintraege: [treffer], hatMehr: false, seite: 0, seitenGroesse: 25 },
                [`/api/emails/${treffer.id}`]: treffer,
            });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter(ordner);
            await user.click(await screen.findByRole('searchbox', { name: 'E-Mails durchsuchen' }));
            await user.click(screen.getByRole('radio', { name: 'Alle Ordner' }));
            await user.type(screen.getByRole('searchbox', { name: 'E-Mails durchsuchen' }), 'Carport');
            await user.click(await screen.findByText(String(treffer.subject)));
            const kopf = await screen.findByTestId('email-detail-header');
            await within(kopf).findByRole('heading', { name: String(treffer.subject) });
            return { user, mock, kopf };
        }

        it('legt eine „Mögliche Anfrage“ aus „Alle Ordner“ im Papierkorb-Ordner nur in den Papierkorb, statt sie endgültig zu löschen', async () => {
            const treffer = { ...mockEmails[0], id: 61, subject: 'Carport Mustermann', folder: 'inquiries' };
            const { user, mock, kopf } = await oeffneTrefferAusAllenOrdnern('trash', treffer);
            expect(within(kopf).queryByRole('button', { name: 'Endgültig löschen (Entf)' })).not.toBeInTheDocument();
            await user.click(within(kopf).getByRole('button', { name: 'In den Papierkorb (Entf)' }));

            expect(await screen.findByText('E-Mail in den Papierkorb gelegt.')).toBeInTheDocument();
            expect(screen.queryByRole('dialog', { name: 'Endgültig löschen?' })).not.toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb', expect.objectContaining({ body: JSON.stringify({ ids: [61] }) }));
            expect(mock).not.toHaveBeenCalledWith('/api/emails/61/permanent', expect.anything());
        });

        it('verschiebt einen Spam-Treffer aus „Alle Ordner“ in den Posteingang, auch wenn der Posteingang offen ist', async () => {
            const treffer = { ...mockEmails[0], id: 62, subject: 'Carport Spam', folder: 'spam' };
            const { user, mock, kopf } = await oeffneTrefferAusAllenOrdnern('inbox', treffer);
            await user.click(within(kopf).getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await waehleImUntermenue(user, 'Posteingang');
            await waitFor(() => expect(mock).toHaveBeenCalledWith('/api/emails/bulk/move-to-folder',
                expect.objectContaining({ body: JSON.stringify({ ids: [62], targetFolder: 'inbox' }) })));
        });

        it('lädt nach erfolgreichem Verschieben die Liste nicht neu', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            renderEmailCenter('inbox');
            const betreff = String(mockEmails.find(e => e.direction === 'IN')?.subject);
            await user.click(await screen.findByText(betreff));
            const kopf = await screen.findByTestId('email-detail-header');
            await within(kopf).findByRole('heading', { name: betreff });
            const listenAbrufe = () => fetchMock.mock.calls.filter(c => String(c[0]).startsWith('/api/emails/inbox?')).length;
            const vorher = listenAbrufe();

            await user.click(within(kopf).getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await waehleImUntermenue(user, 'Newsletter');

            expect(await screen.findByText('E-Mail nach Newsletter verschoben.')).toBeInTheDocument();
            expect(listenAbrufe()).toBe(vorher);
        });

        it('sagt bei Entf auf einem Papierkorb-Treffer der Suche, dass die Mail schon dort liegt', async () => {
            const treffer = { ...mockEmails[0], id: 63, subject: 'Carport alt', folder: 'trash' };
            const { user, mock, kopf } = await oeffneTrefferAusAllenOrdnern('inbox', treffer);
            expect(within(kopf).getByRole('button', { name: 'Wiederherstellen' })).toBeInTheDocument();
            (document.activeElement as HTMLElement).blur();
            await user.keyboard('{Delete}');

            expect(await screen.findByText('Diese E-Mail liegt schon im Papierkorb.')).toBeInTheDocument();
            expect(mock).not.toHaveBeenCalledWith('/api/emails/papierkorb', expect.anything());
        });

        it('meldet bei „Kein Spam“ die Ablehnung des Servers statt eines stillen Erfolgs', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            mitLoeschFehlern(mockFetchResponses({ '/api/emails/spam': [mockEmails[0]], '/api/emails/1': mockEmails[0] }), {
                '/api/emails/1/mark-not-spam': () => new Response(JSON.stringify({ message: 'Die E-Mail wurde inzwischen gelöscht.' }), { status: 409 }),
            });
            renderEmailCenter('spam');
            await user.click(await screen.findByText('Angebot für Treppe'));
            const kopf = await screen.findByTestId('email-detail-header');
            await within(kopf).findByRole('heading', { name: 'Angebot für Treppe' });
            await user.click(within(kopf).getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await user.click(await screen.findByRole('menuitem', { name: 'Kein Spam' }));

            expect(await screen.findByText('Die E-Mail wurde inzwischen gelöscht.')).toBeInTheDocument();
            expect(screen.queryByText(/Posteingang\./)).not.toBeInTheDocument();
            expect(await screen.findByText('Angebot für Treppe')).toBeInTheDocument();
        });

        it('meldet „n von m“ bei „Kein Newsletter“ in der Sammelleiste und nur die gelungenen als Erfolg', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            mitLoeschFehlern(mockFetchResponses({
                '/api/emails/newsletter': [mockEmails[0], mockEmails[1]], '/api/emails/1': mockEmails[0], '/api/emails/2': mockEmails[1],
            }), { '/api/emails/2/mark-not-newsletter': () => new Response('', { status: 500 }) });
            renderEmailCenter('newsletter');
            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.keyboard('{Control>}');
            await user.click(screen.getByText('Rechnung 2024-001'));
            await user.keyboard('{/Control}');
            await user.click(await screen.findByRole('button', { name: 'Kein Newsletter (2)' }));

            expect(await screen.findByText('Kein Newsletter. Die E-Mail liegt wieder im Posteingang.')).toBeInTheDocument();
            expect(screen.getByText('1 von 2 E-Mails konnten nicht zurück in den Posteingang gelegt werden. Bitte noch einmal versuchen.')).toBeInTheDocument();
        });

        it('zeigt beim Markieren als Spam die Ablehnung des Servers und holt die Mail zurück in die Liste', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            mitLoeschFehlern(mockFetchResponses({ '/api/emails/1': mockEmails[0] }), {
                '/api/emails/1/mark-spam': () => new Response(
                    JSON.stringify({ message: 'Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.' }), { status: 400 }),
            });
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            const kopf = await screen.findByTestId('email-detail-header');
            await within(kopf).findByRole('heading', { name: 'Angebot für Treppe' });
            await user.click(within(kopf).getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await user.click(await screen.findByRole('menuitem', { name: 'Als Spam markieren' }));

            expect(await screen.findByText('Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.')).toBeInTheDocument();
            expect(screen.queryByText(/als Spam markiert\./)).not.toBeInTheDocument();
            expect(await screen.findByText('Angebot für Treppe')).toBeInTheDocument();
        });

        it('meldet „n von m“, wenn beim Markieren als Spam ein Teil scheitert', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            mitLoeschFehlern(mockFetchResponses({ '/api/emails/1': mockEmails[0], '/api/emails/2': mockEmails[1] }), {
                '/api/emails/2/mark-spam': () => new Response('', { status: 500 }),
            });
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            await user.keyboard('{Control>}');
            await user.click(screen.getByText('Rechnung 2024-001'));
            await user.keyboard('{/Control}');
            await user.click(await screen.findByRole('button', { name: 'Als Spam markieren (2)' }));

            expect(await screen.findByText('Als Spam markiert.')).toBeInTheDocument();
            expect(screen.getByText('1 von 2 E-Mails konnten nicht als Spam markiert werden. Bitte noch einmal versuchen.')).toBeInTheDocument();
            expect(await screen.findByText('Rechnung 2024-001')).toBeInTheDocument();
        });

        it('zeigt beim Verschieben den Grund vom Server und holt die Mail zurück in die Liste', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            mitLoeschFehlern(mockFetchResponses({ '/api/emails/1': mockEmails[0] }), {
                '/api/emails/bulk/move-to-folder': () => new Response(
                    JSON.stringify({ message: 'Bitte höchstens 1000 E-Mails auf einmal verschieben.' }), { status: 400 }),
            });
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            const kopf = await screen.findByTestId('email-detail-header');
            await within(kopf).findByRole('heading', { name: 'Angebot für Treppe' });
            await user.click(within(kopf).getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await waehleImUntermenue(user, 'Spam');

            expect(await screen.findByText('Bitte höchstens 1000 E-Mails auf einmal verschieben.')).toBeInTheDocument();
            expect(await screen.findByText('Angebot für Treppe')).toBeInTheDocument();
        });

        it('legt per „Verschieben nach → Papierkorb“ mit „Rückgängig“ in den Papierkorb', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            const mock = mockFetchResponses({ '/api/emails/1': mockEmails[0], '/api/emails/2': mockEmails[1] });
            vi.stubGlobal('fetch', mock);
            renderEmailCenter();
            await user.click(await screen.findByText('Angebot für Treppe'));
            const kopf = await screen.findByTestId('email-detail-header');
            await user.click(within(kopf).getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
            await waehleImUntermenue(user, 'Papierkorb');

            expect(await screen.findByText('E-Mail in den Papierkorb gelegt.')).toBeInTheDocument();
            expect(screen.getByRole('button', { name: 'Rückgängig' })).toBeInTheDocument();
            expect(mock).toHaveBeenCalledWith('/api/emails/papierkorb', expect.objectContaining({ body: JSON.stringify({ ids: [1] }) }));
            expect(mock).not.toHaveBeenCalledWith('/api/emails/bulk/move-to-folder', expect.anything());
        });

        it('lässt einen Entwurf stehen und meldet den Fehler, wenn er nicht gelöscht werden konnte', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
            mitLoeschFehlern(mockFetchResponses({
                '/api/emails/drafts': [{ id: 71, recipient: 'max.mustermann@example.com', subject: 'Angebot Treppe', body: '<p>Hallo</p>', updatedAt: '2026-10-10T09:00:00' }],
            }), {
                '/api/emails/drafts/71': () => new Response('', { status: 500 }),
            });
            renderEmailCenter('drafts');
            await screen.findByText('Angebot Treppe');
            await user.click(screen.getByRole('button', { name: 'Entwurf löschen' }));

            expect(await screen.findByText('Der Entwurf konnte nicht gelöscht werden.')).toBeInTheDocument();
            expect(screen.getByText('Angebot Treppe')).toBeInTheDocument();
        });
    });
});

describe('EmailCenter – Zuordnen, Entwürfe und Ordner-Hinweise', () => {
    beforeEach(() => {
        vi.useFakeTimers({ shouldAdvanceTime: true });
    });

    afterEach(() => {
        anmeldung.wert = null;
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('ordnet eine Mail einem Lieferanten zu', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
        const basis = mockFetchResponses({
            '/api/emails/1': mockEmails[0],
            '/api/emails/1/thread': { rootEmailId: 1, focusedEmailId: 1, emails: [mockEmails[0]] },
            '/api/emails/1/possible-assignments': { projekte: [], anfragen: [] },
        });
        const mock = vi.fn((url: string, options?: RequestInit) => {
            if (url.startsWith('/api/lieferanten?')) {
                return Promise.resolve({ ok: true, json: () => Promise.resolve({ lieferanten: [{ id: 33, lieferantenname: 'Musterstahl GmbH' }], gesamt: 1 }) });
            }
            return basis(url, options);
        });
        vi.stubGlobal('fetch', mock);
        renderEmailCenter();

        await user.click(await screen.findByText('Angebot für Treppe'));
        await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
        await user.click(await screen.findByRole('menuitem', { name: 'Zuordnen' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).queryByRole('button', { name: 'Zuordnung aufheben' })).toBeNull();

        await user.click(within(dialog).getByRole('button', { name: 'Lieferant' }));
        await user.type(within(dialog).getByPlaceholderText('Lieferant suchen...'), 'muster');
        await act(async () => { vi.advanceTimersByTime(400); });
        await user.click(await within(dialog).findByRole('button', { name: /Musterstahl GmbH/ }));

        await waitFor(() => expect(mock).toHaveBeenCalledWith('/api/emails/1/assign/lieferant/33', { method: 'POST' }));
    });

    it('hebt die Zuordnung einer zugeordneten Mail auf', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
        const zugeordnet = { ...mockEmails[0], zuordnungTyp: 'PROJEKT', projektId: 5, projektName: 'Garagentor', projektAuftragsnummer: '2026-001' };
        const mock = mockFetchResponses({
            '/api/emails/inbox': [zugeordnet, mockEmails[1]],
            '/api/emails/1': zugeordnet,
            '/api/emails/1/thread': { rootEmailId: 1, focusedEmailId: 1, emails: [zugeordnet] },
            '/api/emails/1/possible-assignments': { projekte: [], anfragen: [] },
        });
        vi.stubGlobal('fetch', mock);
        renderEmailCenter();

        await user.click(await screen.findByText('Angebot für Treppe'));
        await user.click(await screen.findByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
        await user.click(await screen.findByRole('menuitem', { name: 'Zuordnen' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText('Projekt 2026-001 · Garagentor')).toBeInTheDocument();

        await user.click(within(dialog).getByRole('button', { name: 'Zuordnung aufheben' }));

        await waitFor(() => expect(mock).toHaveBeenCalledWith('/api/emails/1/unassign', { method: 'POST' }));
        expect(await screen.findByText('Zuordnung wurde aufgehoben.')).toBeInTheDocument();
    });

    it('kennzeichnet fremde Entwürfe mit „von …“ und erklärt die Entwürfe per Info-Knopf', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
        anmeldung.wert = { user: { displayName: 'Max Mustermann' }, isAdmin: true };
        vi.stubGlobal('fetch', mockFetchResponses({
            '/api/emails/drafts': [
                { id: 71, recipient: 'kunde@example.com', subject: 'Eigener Entwurf', body: '<p>Hallo</p>', updatedAt: '2026-10-10T09:00:00', erstelltVon: 'Max Mustermann' },
                { id: 72, recipient: 'kunde@example.com', subject: 'Fremder Entwurf', body: '<p>Hallo</p>', updatedAt: '2026-10-11T09:00:00', erstelltVon: 'Erika Musterfrau' },
                { id: 73, recipient: 'kunde@example.com', subject: 'Alter Entwurf', body: '<p>Hallo</p>', updatedAt: '2026-10-09T09:00:00', erstelltVon: null },
            ],
        }));
        renderEmailCenter('drafts');

        await screen.findByText('Fremder Entwurf');
        expect(screen.getByText('von Erika Musterfrau')).toBeInTheDocument();
        expect(screen.queryByText('von Max Mustermann')).toBeNull();
        expect(screen.getAllByText(/^von /)).toHaveLength(1);

        await user.click(screen.getByRole('button', { name: 'Mehr zu: Entwürfe' }));
        expect(await screen.findByText(/Du siehst nur deine eigenen Entwürfe/)).toBeInTheDocument();
    });

    describe('Hinweis auf nach 30 Tagen ausgeblendete E-Mails', () => {
        const HINWEIS = 'Ältere E-Mails sind nach 30 Tagen ausgeblendet. Gelöscht ist nichts, die Suche findet sie.';
        const nutzer = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });

        it.each([['trash', 'Papierkorb'], ['spam', 'Spam'], ['newsletter', 'Newsletter']])(
            'steht im leeren Ordner %s und am Listenende, das (i) erklärt den Ordner', async (ordner, titel) => {
                vi.stubGlobal('fetch', mockFetchResponses());
                const { unmount } = renderEmailCenter(ordner);
                expect(await screen.findByText(HINWEIS)).toBeInTheDocument();
                expect(screen.getByRole('button', { name: `Mehr zu: ${titel}` })).toBeInTheDocument();
                unmount();

                vi.stubGlobal('fetch', mockFetchResponses({ [`/api/emails/${ordner}`]: [mockEmails[1]] }));
                renderEmailCenter(ordner);
                await screen.findByText('Rechnung 2024-001');
                expect(screen.getByText(HINWEIS)).toBeInTheDocument();
            });

        it('fehlt, solange es mehr nachzuladen gibt', async () => {
            const seite = Array.from({ length: 50 }, (_, i) => ({ ...mockEmails[1], id: 500 + i, subject: `Spam ${i}` }));
            vi.stubGlobal('fetch', mockFetchResponses({ '/api/emails/spam': seite }));
            renderEmailCenter('spam');
            await screen.findByText('Spam 0');
            expect(screen.getByRole('button', { name: 'Weitere laden' })).toBeInTheDocument();
            expect(screen.queryByText(HINWEIS)).toBeNull();
        });

        it('fehlt beim Filter „Gelesen“ und „Ungelesen“ und bei der Suche', async () => {
            const user = nutzer();
            vi.stubGlobal('fetch', mockFetchResponses({
                '/api/emails/spam': [mockEmails[1]], '/api/emails/suche': { eintraege: [mockEmails[1]], hatMehr: false },
            }));
            renderEmailCenter('spam');
            await screen.findByText(HINWEIS);
            await user.click(screen.getByRole('radio', { name: 'Gelesen' }));
            expect(screen.getByText('Rechnung 2024-001')).toBeInTheDocument();
            expect(screen.queryByText(HINWEIS)).toBeNull();
            await user.click(screen.getByRole('radio', { name: 'Ungelesen' }));
            await screen.findByText('Keine ungelesenen E-Mails in diesem Ordner');
            expect(screen.queryByText(HINWEIS)).toBeNull();
            await user.click(screen.getByRole('radio', { name: 'Alle' }));
            await screen.findByText(HINWEIS);
            await user.type(screen.getByRole('searchbox', { name: 'E-Mails durchsuchen' }), 'rechnung');
            await screen.findByText('1 Treffer', { selector: '[data-testid="such-status"]' });
            expect(screen.queryByText(HINWEIS)).toBeNull();
        });
    });

    it('zeigt im Posteingang keinen 30-Tage-Hinweis und erklärt „Nicht zugeordnet“', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime, delay: null });
        vi.stubGlobal('fetch', mockFetchResponses({ '/api/emails/unassigned': [] }));
        renderEmailCenter('inbox');
        await screen.findByText('Angebot für Treppe');
        expect(screen.queryByText(/nach 30 Tagen ausgeblendet/)).toBeNull();

        await user.click(screen.getByText('Nicht zugeordnet'));
        await user.click(await screen.findByRole('button', { name: 'Mehr zu: Nicht zugeordnet' }));
        expect(await screen.findByText(/Mails von unbekannten Absendern bleiben im Posteingang/)).toBeInTheDocument();
    });
});
