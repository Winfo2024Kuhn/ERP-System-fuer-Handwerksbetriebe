import { render, screen, waitFor, act, fireEvent, within } from '@testing-library/react';
import { useState } from 'react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { EmailRecipientInput } from './EmailRecipientInput';
import { Dialog } from './ui/dialog';

// Mock fetch
const mockFetch = vi.fn();
global.fetch = mockFetch;

// Mock createPortal to render inline (so we can test dropdown content)
vi.mock('react-dom', async () => {
    const actual = await vi.importActual('react-dom');
    return {
        ...actual,
        createPortal: (node: React.ReactNode) => node,
    };
});

const sampleContacts = [
    { id: 'KUNDE_1', name: 'Max Mustermann', email: 'max@example.com', type: 'KUNDE', context: 'K-001' },
    { id: 'LIEFERANT_2', name: 'Muster GmbH', email: 'info@muster-gmbh.example.com', type: 'LIEFERANT', context: 'Stahl' },
    { id: 'PROJEKT_3', name: 'Test Firma', email: 'projekt@example.com', type: 'PROJEKT', context: 'Testprojekt' },
    { id: 'STEUERBERATER_4', name: 'Müller Steuerkanzlei', email: 'info@steuerkanzlei.example.com', type: 'STEUERBERATER', context: 'Erika Musterfrau' },
];

function renderInput(props: Partial<Parameters<typeof EmailRecipientInput>[0]> = {}) {
    const defaultProps = {
        value: '',
        onChange: vi.fn(),
        suggestions: [] as string[],
        placeholder: 'E-Mail eingeben...',
    };
    return {
        ...render(<EmailRecipientInput {...defaultProps} {...props} />),
        onChange: (props.onChange ?? defaultProps.onChange) as ReturnType<typeof vi.fn>,
    };
}

describe('EmailRecipientInput', () => {
    beforeEach(() => {
        vi.useFakeTimers({ shouldAdvanceTime: true });
        mockFetch.mockReset();
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('rendert das Eingabefeld mit Platzhaltertext', () => {
        renderInput({ placeholder: 'Name, Firma oder E-Mail eingeben' });
        expect(screen.getByPlaceholderText('Name, Firma oder E-Mail eingeben')).toBeInTheDocument();
    });

    it('ruft onChange beim Tippen auf', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        const onChange = vi.fn();
        renderInput({ onChange });

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await user.type(input, 'test');

        expect(onChange).toHaveBeenCalled();
    });

    it('zeigt verknüpfte E-Mail-Adressen als Vorschläge', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        renderInput({
            value: '',
            suggestions: ['test@example.com', 'info@example.com'],
        });

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await user.click(input);

        expect(screen.getByText('Verknüpfte E-Mail-Adressen')).toBeInTheDocument();
        expect(screen.getByText('test@example.com')).toBeInTheDocument();
        expect(screen.getByText('info@example.com')).toBeInTheDocument();
    });

    it('startet Server-Suche bei >= 2 Zeichen nach Debounce', async () => {
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => sampleContacts,
        });

        render(<EmailRecipientInput value="ma" onChange={vi.fn()} />);

        // Fokus setzen damit isOpen=true
        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });

        // Debounce abwarten (250ms)
        await act(async () => { vi.advanceTimersByTime(300); });

        expect(mockFetch).toHaveBeenCalledWith(
            '/api/emails/contacts?q=ma',
            expect.objectContaining({ signal: expect.any(AbortSignal) })
        );
    });

    it('zeigt keine Server-Suche bei < 2 Zeichen', async () => {
        render(<EmailRecipientInput value="m" onChange={vi.fn()} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        expect(mockFetch).not.toHaveBeenCalled();
    });

    it('zeigt Suchergebnisse mit Kontakttypen an', async () => {
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => sampleContacts,
        });

        render(<EmailRecipientInput value="muster" onChange={vi.fn()} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            expect(screen.getByText('Suchergebnisse')).toBeInTheDocument();
        });

        expect(screen.getByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('max@example.com')).toBeInTheDocument();
        expect(screen.getByText('Kunde')).toBeInTheDocument();
        expect(screen.getByText('Muster GmbH')).toBeInTheDocument();
        expect(screen.getByText('Lieferant')).toBeInTheDocument();
        expect(screen.getByText('Steuerberater')).toBeInTheDocument();
    });

    it('wählt einen Kontakt aus der Dropdown-Liste aus', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        const onChange = vi.fn();

        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => sampleContacts,
        });

        render(<EmailRecipientInput value="muster" onChange={onChange} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            expect(screen.getByText('Max Mustermann')).toBeInTheDocument();
        });

        // Klick auf Kontakt soll onChange mit der E-Mail aufrufen
        await user.click(screen.getByText('max@example.com'));
        expect(onChange).toHaveBeenCalledWith('max@example.com');
    });

    it('wählt verknüpfte E-Mail per Klick aus', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        const onChange = vi.fn();

        renderInput({
            value: '',
            onChange,
            suggestions: ['stamm@example.com'],
        });

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await user.click(input);

        await user.click(screen.getByText('stamm@example.com'));
        expect(onChange).toHaveBeenCalledWith('stamm@example.com');
    });

    it('überträgt E-Mail ins Textfeld nach Auswahl aus Dropdown (Regression: mousedown-Bug)', async () => {
        // Bug: mousedown auf <li> schloss das Dropdown bevor click feuerte →
        // handleSelect wurde nie aufgerufen → onChange blieb aus
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        const onChange = vi.fn();

        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => sampleContacts,
        });

        renderInput({
            value: 'mar',
            onChange,
            suggestions: [],
        });

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            expect(screen.getByText('max@example.com')).toBeInTheDocument();
        });

        // Simuliert mousedown gefolgt von click (wie echter Klick im Browser)
        const item = screen.getByText('max@example.com');
        await user.pointer([{ target: item, keys: '[MouseLeft>]' }]);
        await user.pointer([{ target: item, keys: '[/MouseLeft]' }]);

        expect(onChange).toHaveBeenCalledWith('max@example.com');
    });

    it('zeigt "Keine Kontakte gefunden" bei leeren Ergebnissen', async () => {
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => [],
        });

        render(<EmailRecipientInput value="xyznonexistent" onChange={vi.fn()} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            expect(screen.getByText('Keine Kontakte gefunden')).toBeInTheDocument();
        });
    });

    it('schließt auch die Liste ohne Treffer bei Escape', async () => {
        mockFetch.mockResolvedValueOnce({ ok: true, json: async () => [] });
        render(<EmailRecipientInput value="xyznonexistent" onChange={vi.fn()} />);
        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });
        await waitFor(() => expect(screen.getByText('Keine Kontakte gefunden')).toBeInTheDocument());

        await act(async () => { input.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true })); });
        expect(screen.queryByText('Keine Kontakte gefunden')).not.toBeInTheDocument();
    });

    it('schließt Dropdown bei Escape-Taste', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });

        renderInput({
            value: '',
            suggestions: ['escape@example.com'],
        });

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await user.click(input);
        expect(screen.getByText('escape@example.com')).toBeInTheDocument();

        await user.keyboard('{Escape}');
        expect(screen.queryByText('Verknüpfte E-Mail-Adressen')).not.toBeInTheDocument();
    });

    it('Escape in einem Dialog schließt erst nur die Vorschlagsliste, nicht den Dialog', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        const onOpenChange = vi.fn();
        render(
            <Dialog open onOpenChange={onOpenChange}>
                <EmailRecipientInput value="" onChange={vi.fn()} suggestions={['escape@example.com']} placeholder="E-Mail eingeben..." />
            </Dialog>
        );
        await user.click(screen.getByPlaceholderText('E-Mail eingeben...'));
        expect(screen.getByText('escape@example.com')).toBeInTheDocument();

        await user.keyboard('{Escape}');
        expect(screen.queryByText('escape@example.com')).not.toBeInTheDocument();
        expect(onOpenChange).not.toHaveBeenCalled();
    });

    it('navigiert mit Pfeiltasten und wählt mit Enter', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        const onChange = vi.fn();

        renderInput({
            value: '',
            onChange,
            suggestions: ['first@example.com', 'second@example.com'],
        });

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await user.click(input);

        // Pfeil nach unten → erstes Element markiert
        await user.keyboard('{ArrowDown}');
        // Nochmal nach unten → zweites Element
        await user.keyboard('{ArrowDown}');
        // Enter → zweites Element auswählen
        await user.keyboard('{Enter}');

        expect(onChange).toHaveBeenCalledWith('second@example.com');
    });

    it('dedupliziert verknüpfte and Server-Kontakte', async () => {
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => [
                { id: 'KUNDE_1', name: 'Duplicate', email: 'shared@example.com', type: 'KUNDE', context: '' },
            ],
        });

        render(
            <EmailRecipientInput
                value="shared"
                onChange={vi.fn()}
                suggestions={['shared@example.com']}
            />
        );

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            // Die E-Mail soll nur einmal erscheinen (verknüpft), nicht duppliziert in Suchergebnissen
            const emails = screen.getAllByText('shared@example.com');
            expect(emails).toHaveLength(1);
        });
    });

    it('bricht vorherige Suche bei neuer Eingabe ab', async () => {
        let callCount = 0;
        mockFetch.mockImplementation(async (_url: string, opts?: { signal?: AbortSignal }) => {
            callCount++;
            if (callCount === 1) {
                // Erste Anfrage — soll abgebrochen werden
                return new Promise((_resolve, reject) => {
                    opts?.signal?.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
                });
            }
            return {
                ok: true,
                json: async () => sampleContacts,
            };
        });

        const { rerender } = render(
            <EmailRecipientInput value="mu" onChange={vi.fn()} />
        );

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        // Zweiter Suchbegriff
        rerender(<EmailRecipientInput value="mus" onChange={vi.fn()} />);
        await act(async () => { vi.advanceTimersByTime(300); });

        // Beide Aufrufe sollten gestartet worden sein
        expect(mockFetch).toHaveBeenCalledTimes(2);
    });

    it('zeigt Lade-Indikator während der Suche', async () => {
        mockFetch.mockImplementation(() => new Promise(() => {})); // hängende Anfrage

        render(<EmailRecipientInput value="loading" onChange={vi.fn()} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            expect(screen.getByText('Suche läuft...')).toBeInTheDocument();
        });
    });

    it('zeigt Treffer-Anzahl im Footer', async () => {
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => sampleContacts,
        });

        render(<EmailRecipientInput value="muster" onChange={vi.fn()} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            expect(screen.getByText(/4 Treffer/)).toBeInTheDocument();
        });
    });

    it('encodet Suchparameter in der URL', async () => {
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => [],
        });

        render(<EmailRecipientInput value="test&foo=bar" onChange={vi.fn()} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        expect(mockFetch).toHaveBeenCalledWith(
            '/api/emails/contacts?q=test%26foo%3Dbar',
            expect.any(Object)
        );
    });

    it('zeigt alle Kontakttypen mit korrekten Labels', async () => {
        const allTypes = [
            { id: 'KUNDE_1', name: 'Kunde Test', email: 'kunde@example.com', type: 'KUNDE', context: '' },
            { id: 'LIEFERANT_1', name: 'Liefer Test', email: 'liefer@example.com', type: 'LIEFERANT', context: '' },
            { id: 'PROJEKT_1', name: 'Projekt Test', email: 'projekt@example.com', type: 'PROJEKT', context: '' },
            { id: 'ANFRAGE_1', name: 'Anfrage Test', email: 'anfrage@example.com', type: 'ANFRAGE', context: '' },
        ];

        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => allTypes,
        });

        render(<EmailRecipientInput value="test" onChange={vi.fn()} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            expect(screen.getByText('Kunde')).toBeInTheDocument();
            expect(screen.getByText('Lieferant')).toBeInTheDocument();
            expect(screen.getByText('Projekt')).toBeInTheDocument();
            expect(screen.getByText('Anfrage')).toBeInTheDocument();
        });
    });

    it('zeigt Mitarbeiter mit Kennzeichen und Adresse, ohne leere Kontextzeile, und übernimmt ihn', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        const onChange = vi.fn();
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => [
                { id: 'MITARBEITER_7', name: 'Max Mustermann', email: 'max.mustermann@example.com', type: 'MITARBEITER', context: null },
            ],
        });

        render(<EmailRecipientInput value="muster" onChange={onChange} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        const name = await screen.findByText('Max Mustermann');
        const eintrag = name.closest('li');
        expect(eintrag).not.toBeNull();
        expect(within(eintrag!).getByText('Mitarbeiter')).toHaveClass('text-slate-700');
        expect(within(eintrag!).getByText('max.mustermann@example.com')).toBeInTheDocument();
        expect(eintrag!.textContent).toBe('Max MustermannMitarbeitermax.mustermann@example.com');
        expect(eintrag!.querySelectorAll('p')).toHaveLength(1);
        expect(screen.getByText(/Mitarbeitern/)).toBeInTheDocument();

        await user.click(name);
        expect(onChange).toHaveBeenCalledWith('max.mustermann@example.com');
    });

    it('zeigt Kontext-Information (z.B. Bauvorhaben)', async () => {
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => [
                { id: 'PROJEKT_5', name: 'Bauherr GmbH', email: 'bau@example.com', type: 'PROJEKT', context: 'Neubau Musterstraße 1' },
            ],
        });

        render(<EmailRecipientInput value="bauherr" onChange={vi.fn()} />);

        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        await waitFor(() => {
            expect(screen.getByText('Neubau Musterstraße 1')).toBeInTheDocument();
        });
    });

    it('zeigt Ansprechpartner eines Lieferanten mit Firma, Adresse und lesbarem Personennamen', async () => {
        const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
        const onChange = vi.fn();
        mockFetch.mockResolvedValueOnce({
            ok: true,
            json: async () => [
                { id: 'LIEFERANT_PERSON_12', name: 'Musterstahl GmbH', email: 'max.mustermann@musterstahl.example', type: 'LIEFERANT', context: 'Max Mustermann · Außendienst' },
            ],
        });

        render(<EmailRecipientInput value="max" onChange={onChange} />);
        const input = screen.getByPlaceholderText('E-Mail eingeben...');
        await act(async () => { input.focus(); });
        await act(async () => { vi.advanceTimersByTime(300); });

        const person = await screen.findByText('Max Mustermann · Außendienst');
        const eintrag = person.closest('li')!;
        expect(within(eintrag).getByText('Musterstahl GmbH')).toBeInTheDocument();
        expect(within(eintrag).getByText('Lieferant')).toBeInTheDocument();
        expect(within(eintrag).getByText('max.mustermann@musterstahl.example')).toBeInTheDocument();
        // Hinweistext mindestens 4,5 : 1 auf Weiß (slate-400 wäre zu blass).
        expect(person).toHaveClass('text-slate-500');

        await user.click(person);
        expect(onChange).toHaveBeenCalledWith(expect.stringContaining('max.mustermann@musterstahl.example'));
    });

    it('zeigt Entfernen-Button wenn onRemove gesetzt', async () => {
        const onRemove = vi.fn();
        renderInput({ onRemove });

        // X-Button sollte vorhanden sein (für CC-Entfernung)
        const removeButton = screen.getByRole('button');
        expect(removeButton).toBeInTheDocument();
    });

    describe('mehrere Empfänger als Kärtchen', () => {
        function Gesteuert({ start = '', suggestions = [] as string[], readOnly = false }) {
            const [wert, setWert] = useState(start);
            return (
                <>
                    <EmailRecipientInput mehrfach ariaLabel="Empfänger" value={wert} suggestions={suggestions} readOnly={readOnly}
                        onChange={setWert} placeholder="Name, Firma oder E-Mail eingeben" />
                    <output data-testid="wert">{wert}</output>
                    <button type="button">Woanders</button>
                </>
            );
        }
        const wert = () => screen.getByTestId('wert').textContent;
        const feld = () => screen.getByRole('textbox', { name: 'Empfänger' });

        it('zeigt jeden Empfänger als Kärtchen, ungültige Adressen markiert', () => {
            render(<Gesteuert start={'"Max Mustermann" <max@example.org>, kaputt@'} />);
            const kaertchen = screen.getAllByTestId('empfaenger-kaertchen');
            expect(kaertchen).toHaveLength(2);
            expect(kaertchen[0]).toHaveTextContent('Max Mustermann');
            expect(kaertchen[0]).toHaveTextContent('max@example.org');
            expect(kaertchen[1]).toHaveAttribute('title', 'kaputt@ – das sieht nicht wie eine E-Mail-Adresse aus');
            expect(feld()).toHaveAttribute('placeholder', 'Weitere hinzufügen …');
        });

        it('macht aus Enter, Komma und Tab ein Kärtchen und lässt Doppelte weg', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            render(<Gesteuert />);
            await user.type(feld(), 'erika@example.org{Enter}');
            await user.type(feld(), 'max@example.org, ERIKA@example.org;');
            await user.type(feld(), 'otto@example.org');
            await user.tab();
            expect(wert()).toBe('erika@example.org, max@example.org, otto@example.org');
            expect(feld()).toHaveValue('');
        });

        it('übernimmt beim Verlassen des Felds, was noch getippt ist', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            render(<Gesteuert />);
            await user.type(feld(), 'max@example.org');
            expect(wert()).toBe('');
            await user.click(screen.getByRole('button', { name: 'Woanders' }));
            expect(wert()).toBe('max@example.org');
        });

        it('zeigt doppelte Adressen aus alten Entwürfen nur einmal', () => {
            render(<Gesteuert start="a@example.org, A@example.org" />);
            expect(screen.getAllByTestId('empfaenger-kaertchen')).toHaveLength(1);
        });

        it('entfernt per × und per Rücktaste im leeren Feld', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            render(<Gesteuert start="a@example.org, b@example.org, c@example.org" />);
            await user.click(screen.getByRole('button', { name: 'b@example.org entfernen' }));
            expect(wert()).toBe('a@example.org, c@example.org');
            await user.click(feld());
            await user.keyboard('{Backspace}');
            expect(wert()).toBe('a@example.org');
        });

        it('hängt einen Vorschlag an, statt den bisherigen Empfänger zu ersetzen', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            render(<Gesteuert start="max@example.org" suggestions={['max@example.org', 'erika@example.org']} />);
            await user.click(feld());
            expect(screen.getByText('Ausgewählt')).toBeInTheDocument();
            await user.click(screen.getByText('erika@example.org'));
            expect(wert()).toBe('max@example.org, erika@example.org');
            expect(feld()).toHaveFocus();
        });

        it('wählt einen gesuchten Kontakt per Pfeiltaste und Enter', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            mockFetch.mockResolvedValue({ ok: true, json: async () => sampleContacts });
            render(<Gesteuert start="erika@example.org" />);
            await user.type(feld(), 'must');
            await act(async () => { vi.advanceTimersByTime(300); });
            await waitFor(() => expect(screen.getByText('Muster GmbH')).toBeInTheDocument());
            expect(mockFetch).toHaveBeenLastCalledWith('/api/emails/contacts?q=must', expect.anything());
            await user.keyboard('{ArrowDown}{ArrowDown}{Enter}');
            expect(wert()).toBe('erika@example.org, "Muster GmbH" <info@muster-gmbh.example.com>');
            expect(feld()).toHaveValue('');
        });

        it('übernimmt bei einem Ansprechpartner den Namen der Person, nicht den der Firma', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            mockFetch.mockResolvedValue({
                ok: true,
                json: async () => [
                    { id: 'LIEFERANT_PERSON_12', name: 'Musterstahl GmbH', email: 'max.mustermann@musterstahl.example', type: 'LIEFERANT', context: 'Max Mustermann · Außendienst', anzeigename: 'Max Mustermann' },
                    { id: 'STEUERBERATER_PERSON_3', name: 'Muster Steuerkanzlei', email: 'erika@steuer.example', type: 'STEUERBERATER', context: 'Erika Musterfrau', anzeigename: 'Erika Musterfrau' },
                ],
            });
            render(<Gesteuert />);
            await user.type(feld(), 'must');
            await act(async () => { vi.advanceTimersByTime(300); });
            await user.click(await screen.findByText('Max Mustermann · Außendienst'));
            expect(wert()).toBe('"Max Mustermann" <max.mustermann@musterstahl.example>');

            await user.type(feld(), 'must');
            await act(async () => { vi.advanceTimersByTime(300); });
            await screen.findByText('Erika Musterfrau');
            await user.keyboard('{ArrowDown}{ArrowDown}{Enter}');
            expect(wert()).toBe('"Max Mustermann" <max.mustermann@musterstahl.example>, "Erika Musterfrau" <erika@steuer.example>');
        });

        it('nimmt ohne Anzeigenamen weiter den Namen des Kontakts', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            mockFetch.mockResolvedValue({
                ok: true,
                json: async () => [{ id: 'LIEFERANT_2', name: 'Musterstahl GmbH', email: 'info@musterstahl.example', type: 'LIEFERANT', context: null, anzeigename: null }],
            });
            render(<Gesteuert />);
            await user.type(feld(), 'must');
            await act(async () => { vi.advanceTimersByTime(300); });
            await user.click(await screen.findByText('info@musterstahl.example'));
            expect(wert()).toBe('"Musterstahl GmbH" <info@musterstahl.example>');
        });

        it('zerlegt eingefügte Listen sofort, auch eine Adresse pro Zeile', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            render(<Gesteuert />);
            await user.click(feld());
            await user.paste('a@example.org\nb@example.org\r\nc@example.org');
            expect(wert()).toBe('a@example.org, b@example.org, c@example.org');
            await user.paste('d@example.org');
            expect(feld()).toHaveValue('d@example.org');
        });

        it('fügt per Plus-Knopf hinzu oder öffnet die Vorschläge', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            render(<Gesteuert suggestions={['kunde@example.org']} />);
            await user.click(screen.getByRole('button', { name: 'Weiteren Empfänger hinzufügen' }));
            expect(screen.getByText('Verknüpfte E-Mail-Adressen')).toBeInTheDocument();
            expect(feld()).toHaveFocus();
            await user.type(feld(), 'max@example.org');
            fireEvent.click(screen.getByRole('button', { name: '„max@example.org“ als Empfänger hinzufügen' }));
            expect(wert()).toBe('max@example.org');
        });

        it('schließt die Vorschläge mit Escape, ohne etwas zu übernehmen', async () => {
            const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
            render(<Gesteuert suggestions={['kunde@example.org']} />);
            await user.type(feld(), 'max');
            await user.keyboard('{Escape}');
            expect(screen.queryByText('Verknüpfte E-Mail-Adressen')).not.toBeInTheDocument();
            expect(wert()).toBe('');
        });

        it('setzt den Cursor beim Klick auf die freie Fläche ins Feld', () => {
            render(<Gesteuert start="a@example.org" />);
            fireEvent.mouseDown(screen.getByRole('list').parentElement!);
            expect(feld()).toHaveFocus();
        });

        it('zeigt schreibgeschützt nur die Kärtchen, ohne Eingabe und ohne ×', () => {
            render(<Gesteuert start="a@example.org, b@example.org" readOnly />);
            expect(screen.getAllByTestId('empfaenger-kaertchen')).toHaveLength(2);
            expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
            expect(screen.queryByRole('button', { name: /entfernen/ })).not.toBeInTheDocument();
        });
    });
});
