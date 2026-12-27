/**
 * Vitest-Suite fuer den Mail-Dialog der Bestellung (BestellungEmailModal) –
 * Schwerpunkt: Nachrichtentext (XSS).
 *
 * Die Signatur kommt als HTML vom Server und landet im contentEditable-Feld.
 * Angezeigt werden darf sie nur bereinigt; Formatierung und die
 * email-signature-Klasse bleiben erhalten.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { BestellungEmailModal } from './BestellungEmailModal';
import { ToastProvider } from '../../../components/ui/toast';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { AuthProvider } from '../../../auth/AuthContext';
import { benutzer } from '../../ki/kiTestdaten';
import { KI_AUS_ERKLAERUNG } from '../../ki/useKiAktiv';
import { ANHANG_ZU_GROSS, MAX_ATTACHMENT_BYTES } from '../../email/compose/anhangGrenze';

vi.mock('../../../components/ui/PdfCanvasViewer', () => ({
    PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div>,
}));

const SIGNATUR_HTML =
    '<p><strong>Max Mustermann</strong></p><img src="x" onerror="alert(1)"><script>alert(2)</script>';

function antwort(daten: unknown) {
    return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(daten) });
}

beforeEach(() => {
    localStorage.setItem('frontendUserSelection', JSON.stringify({ id: 1, displayName: 'Max Mustermann' }));
    vi.stubGlobal('fetch', vi.fn((url: string) => {
        if (url.startsWith('/api/email/signatures/default')) return antwort({ html: SIGNATUR_HTML });
        if (url.startsWith('/api/lieferanten/')) return antwort({ kundenEmails: ['anfrage@example.com'] });
        return antwort([]);
    }));
});

afterEach(() => {
    localStorage.clear();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('BestellungEmailModal Nachrichtentext', () => {
    it('zeigt die Signatur im Editor nur bereinigt an', async () => {
        render(
            <ToastProvider><ConfirmProvider>
                <BestellungEmailModal isOpen onClose={vi.fn()} lieferantId={1}
                    lieferantName="Mustermann Stahlhandel" onSuccess={vi.fn()} />
            </ConfirmProvider></ToastProvider>,
        );

        const name = await screen.findByText('Max Mustermann', { selector: 'strong' });
        const editor = name.closest('[contenteditable]')!;

        expect(editor).toHaveTextContent('bitte erstellen Sie uns ein Angebot');
        expect(editor.querySelector('.email-signature')).not.toBeNull();
        expect(editor.querySelector('script')).toBeNull();
        expect(editor.querySelector('[onerror]')).toBeNull();
    });
});

describe('BestellungEmailModal Anhänge', () => {
    it('hält die gleiche Größengrenze wie das E-Mail-Formular ein, auch für eingefügte Bilder', async () => {
        vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }));
        render(
            <ToastProvider><ConfirmProvider>
                <BestellungEmailModal isOpen onClose={vi.fn()} lieferantId={1}
                    lieferantName="Mustermann Stahlhandel" onSuccess={vi.fn()} />
            </ConfirmProvider></ToastProvider>,
        );
        await screen.findByText('Max Mustermann', { selector: 'strong' });
        const riesig = new File(['x'], 'Riesig.pdf', { type: 'application/pdf' });
        Object.defineProperty(riesig, 'size', { value: MAX_ATTACHMENT_BYTES + 1 });
        await userEvent.upload(screen.getByLabelText('Dateien als zusätzlichen Anhang auswählen'), [riesig, new File(['a'], 'Plan.pdf', { type: 'application/pdf' })]);

        expect(await screen.findByText(ANHANG_ZU_GROSS)).toBeInTheDocument();
        expect(screen.getByText('Plan.pdf')).toBeInTheDocument();
        expect(screen.queryByText('Riesig.pdf')).not.toBeInTheDocument();
    });

    it('benennt Fenster- und Anhang-Knöpfe für Screenreader, Entfernen nimmt nur den einen Anhang', async () => {
        vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }));
        render(
            <ToastProvider><ConfirmProvider>
                <BestellungEmailModal isOpen onClose={vi.fn()} lieferantId={1}
                    lieferantName="Mustermann Stahlhandel" onSuccess={vi.fn()} />
            </ConfirmProvider></ToastProvider>,
        );
        await screen.findByText('Max Mustermann', { selector: 'strong' });
        expect(screen.getByRole('button', { name: 'Fenster schließen' })).toBeInTheDocument();
        await userEvent.upload(screen.getByLabelText('Dateien als zusätzlichen Anhang auswählen'),
            [new File(['a'], 'Plan.pdf', { type: 'application/pdf' }), new File(['b'], 'Liste.xlsx')]);

        await userEvent.click(screen.getByRole('button', { name: 'Vorschau von Liste.xlsx öffnen' }));
        const vorschau = await screen.findByRole('dialog', { name: 'Liste.xlsx' });
        expect(vorschau).toHaveTextContent('Vorschau nicht verfügbar');
        await userEvent.keyboard('{Escape}');
        expect(screen.queryByRole('dialog', { name: 'Liste.xlsx' })).not.toBeInTheDocument();
        expect(screen.getByRole('dialog', { name: 'Bestellung an Mustermann Stahlhandel senden' })).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Plan.pdf entfernen' }));

        expect(screen.queryByText('Plan.pdf')).not.toBeInTheDocument();
        expect(screen.getByText('Liste.xlsx')).toBeInTheDocument();
    });
});

describe('BestellungEmailModal KI-Formulierung', () => {
    const oeffneDialog = () => render(
        <ToastProvider><ConfirmProvider>
            <BestellungEmailModal isOpen onClose={vi.fn()} lieferantId={1}
                lieferantName="Mustermann Stahlhandel" onSuccess={vi.fn()} />
        </ConfirmProvider></ToastProvider>,
    );

    it('schickt den eigenen Text an die KI und ersetzt ihn, die Signatur bleibt', async () => {
        const fetchMock = vi.mocked(fetch);
        fetchMock.mockImplementation(((url: string) => {
            if (url === '/api/email/beautify') return antwort({ body: '<p>Guten Tag,</p><p>wir bitten um ein Angebot bis Freitag.</p>' });
            if (url.startsWith('/api/email/signatures/default')) return antwort({ html: '<p>Max Mustermann</p>' });
            return antwort([]);
        }) as unknown as typeof fetch);
        oeffneDialog();
        await screen.findByText('Max Mustermann');

        await userEvent.click(screen.getByRole('button', { name: 'Text verbessern' }));

        const editor = (await screen.findByText(/bis Freitag/)).closest('[contenteditable]')!;
        expect(Array.from(editor.querySelectorAll(':scope > p'), p => p.textContent))
            .toEqual(['Guten Tag,', 'wir bitten um ein Angebot bis Freitag.']);
        expect(editor).not.toHaveTextContent('bitte erstellen Sie uns ein Angebot');
        expect(editor.querySelector('.email-signature')).toHaveTextContent('Max Mustermann');

        const anfrage = fetchMock.mock.calls.find(([url]) => url === '/api/email/beautify')!;
        expect(JSON.parse(String((anfrage[1] as RequestInit).body))).toEqual({
            body: '<p>Sehr geehrte Damen und Herren,</p><p><br></p><p>bitte erstellen Sie uns ein Angebot für die angehängten Positionen.</p>',
            context: null,
            bezug: { lieferantId: 1 },
        });
        await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Rückgängig' }));
        expect(editor).toHaveTextContent('bitte erstellen Sie uns ein Angebot');
    });

    it('sperrt das Senden, solange die KI schreibt, und nennt den Grund', async () => {
        let antworte!: (r: Response) => void;
        const wartet = new Promise<Response>(resolve => { antworte = resolve; });
        const vorher = vi.mocked(fetch).getMockImplementation()!;
        vi.mocked(fetch).mockImplementation((url, init) => (url === '/api/email/beautify' ? wartet : vorher(url, init)));
        oeffneDialog();
        await screen.findByText(/bitte erstellen Sie uns ein Angebot/);
        const senden = screen.getByRole('button', { name: 'E-Mail senden' });
        await waitFor(() => expect(senden).toBeEnabled());

        await userEvent.click(screen.getByRole('button', { name: 'Text verbessern' }));
        expect(senden).toBeDisabled();
        expect(senden).toHaveAccessibleDescription('Die KI schreibt noch.');

        antworte(new Response(JSON.stringify({ body: '<p>Neu.</p>' }), { status: 200 }));
        await waitFor(() => expect(senden).toBeEnabled());
    });

    it('sperrt „Text verbessern“, solange ein Admin die Funktion nicht eingeschaltet hat, und sagt warum', async () => {
        const vorher = vi.mocked(fetch).getMockImplementation()!;
        vi.mocked(fetch).mockImplementation((url, init) => (url === '/api/auth/me'
            ? Promise.resolve(new Response(JSON.stringify(benutzer({ kiFunktionen: ['DOKUMENT_ANALYSE'] }))))
            : vorher(url, init)));
        render(<AuthProvider><ToastProvider><ConfirmProvider>
            <BestellungEmailModal isOpen onClose={vi.fn()} lieferantId={1} lieferantName="Mustermann Stahlhandel" onSuccess={vi.fn()} />
        </ConfirmProvider></ToastProvider></AuthProvider>);

        const knopf = await screen.findByRole('button', { name: 'Text verbessern' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription(KI_AUS_ERKLAERUNG);
    });

    it('sagt im Info-Knopf, dass hier auch der vorgegebene Text an die KI geht', async () => {
        oeffneDialog();
        await userEvent.click(await screen.findByRole('button', { name: 'Mehr zu: Text verbessern' }));
        const info = await screen.findByRole('dialog', { name: 'Text verbessern' });
        expect(info).toHaveTextContent('Der Text im Feld geht an die KI, auch der vorgegebene.');
        expect(info).not.toHaveTextContent('Text aus der Vorlage');
    });

    it('meldet einen Fehler der KI und laesst den Text stehen', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.mocked(fetch).mockImplementation(((url: string) => {
            if (url === '/api/email/beautify') return Promise.resolve({ ok: false, status: 502, json: () => Promise.resolve({}) });
            return antwort([]);
        }) as unknown as typeof fetch);
        oeffneDialog();
        await screen.findByText(/bitte erstellen Sie uns ein Angebot/);

        await userEvent.click(screen.getByRole('button', { name: 'Text verbessern' }));

        expect(await screen.findByText('Der Text konnte nicht verbessert werden. Versuch es noch einmal.')).toBeInTheDocument();
        expect(screen.getByText(/bitte erstellen Sie uns ein Angebot/)).toBeInTheDocument();
    });

    it('bittet um Text, wenn ausser der Signatur nichts im Editor steht', async () => {
        oeffneDialog();
        const name = await screen.findByText('Max Mustermann', { selector: 'strong' });
        const editor = name.closest('[contenteditable]')!;
        editor.innerHTML = editor.querySelector('.email-signature')!.outerHTML;

        await userEvent.click(screen.getByRole('button', { name: 'Text verbessern' }));

        expect(await screen.findByText('Schreib erst deinen Text. Dann kann die KI ihn verbessern.')).toBeInTheDocument();
        expect(vi.mocked(fetch).mock.calls.some(([url]) => url === '/api/email/beautify')).toBe(false);
    });

    it('meldet, wenn die KI keine andere Formulierung liefert', async () => {
        vi.mocked(fetch).mockImplementation(((url: string) => {
            if (url === '/api/email/beautify') return antwort({ body: '  ' });
            return antwort([]);
        }) as unknown as typeof fetch);
        oeffneDialog();
        await screen.findByText(/bitte erstellen Sie uns ein Angebot/);

        await userEvent.click(screen.getByRole('button', { name: 'Text verbessern' }));

        expect(await screen.findByText('Die KI hat keinen brauchbaren Vorschlag geliefert. Dein Text bleibt, wie er ist.')).toBeInTheDocument();
        expect(screen.getByText(/bitte erstellen Sie uns ein Angebot/)).toBeInTheDocument();
    });

    it('zeigt eine begruendete Ablehnung als Fehler und schickt keinen Stil mit', async () => {
        vi.mocked(fetch).mockImplementation(((url: string) => {
            if (url === '/api/email/beautify') {
                return Promise.resolve(new Response(JSON.stringify({ message: 'Unbekannter Schreibstil.' }), { status: 400 }));
            }
            return antwort([]);
        }) as unknown as typeof fetch);
        oeffneDialog();
        await screen.findByText(/bitte erstellen Sie uns ein Angebot/);

        await userEvent.click(screen.getByRole('button', { name: 'Text verbessern' }));

        expect(await screen.findByText('Unbekannter Schreibstil.')).toBeInTheDocument();
        expect(screen.queryByRole('menu')).not.toBeInTheDocument();
        const anfrage = vi.mocked(fetch).mock.calls.find(([url]) => url === '/api/email/beautify')!;
        expect(JSON.parse(String((anfrage[1] as RequestInit).body))).not.toHaveProperty('stil');
        expect(screen.getByText(/bitte erstellen Sie uns ein Angebot/)).toBeInTheDocument();
    });
});

describe('BestellungEmailModal Ebenen', () => {
    it('Link-Dialog und Menüs liegen über dem eigenen z-50-Fenster', async () => {
        render(
            <ToastProvider><ConfirmProvider>
                <BestellungEmailModal isOpen onClose={vi.fn()} lieferantId={1}
                    lieferantName="Mustermann Stahlhandel" onSuccess={vi.fn()} />
            </ConfirmProvider></ToastProvider>,
        );
        const feld = await screen.findByRole('textbox', { name: 'Nachricht' });
        fireEvent.keyDown(feld, { key: 'k', ctrlKey: true });
        const linkDialog = await screen.findByRole('dialog', { name: 'Link einfügen' });
        expect(Number(linkDialog.parentElement!.style.zIndex)).toBeGreaterThan(50);

        await userEvent.keyboard('{Escape}');
        await userEvent.click(screen.getByRole('button', { name: 'Schrift' }));
        const menue = await screen.findByRole('menu');
        expect(Number(menue.style.zIndex)).toBeGreaterThan(51);
    });
});

describe('BestellungEmailModal als Dialog', () => {
    const oeffne = (onClose = vi.fn()) => {
        render(
            <ToastProvider><ConfirmProvider>
                <BestellungEmailModal isOpen onClose={onClose} lieferantId={1}
                    lieferantName="Mustermann Stahlhandel" onSuccess={vi.fn()} />
            </ConfirmProvider></ToastProvider>,
        );
        return onClose;
    };

    it('ist ein benannter Dialog, Escape schließt ihn', async () => {
        const onClose = oeffne();
        expect(await screen.findByRole('dialog', { name: 'Bestellung an Mustermann Stahlhandel senden' })).toBeInTheDocument();
        await screen.findByText('Max Mustermann', { selector: 'strong' });
        await userEvent.keyboard('{Escape}');
        expect(onClose).toHaveBeenCalled();
    });

    it('zeigt PDF-Anhänge in der gemeinsamen Vorschau über dem Dialog', async () => {
        vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }));
        oeffne();
        await screen.findByText('Max Mustermann', { selector: 'strong' });
        await userEvent.upload(screen.getByLabelText('Dateien als zusätzlichen Anhang auswählen'), [new File(['a'], 'Plan.pdf', { type: 'application/pdf' })]);
        await userEvent.click(screen.getByRole('button', { name: 'Vorschau von Plan.pdf öffnen' }));

        const vorschau = await screen.findByRole('dialog', { name: 'Plan.pdf' });
        const mail = screen.getByRole('dialog', { name: 'Bestellung an Mustermann Stahlhandel senden' });
        expect(Number(vorschau.style.zIndex)).toBeGreaterThan(Number(mail.parentElement!.style.zIndex));
    });

    it('meldet, wenn die Adressen des Lieferanten und die Absender nicht geladen werden können, und sagt, warum Senden gesperrt ist', async () => {
        vi.mocked(fetch).mockImplementation(((url: string) => {
            if (url.startsWith('/api/lieferanten/') || url.startsWith('/api/email/from-addresses')) {
                return Promise.resolve(new Response('', { status: 500 }));
            }
            return antwort([]);
        }) as unknown as typeof fetch);
        oeffne();

        expect(await screen.findByText('E-Mail-Adressen des Lieferanten konnten nicht geladen werden. Bitte die Adresse selbst eingeben.')).toBeInTheDocument();
        expect(await screen.findByText('Absender-Adressen konnten nicht geladen werden.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /E-Mail senden/ })).toBeDisabled();
        expect(screen.getByText('Bitte Empfänger angeben.')).toBeInTheDocument();
    });
});
