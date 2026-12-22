/**
 * Formatierungsleiste in beiden Varianten: eingebaut im TiptapEditor und als
 * eigenstaendige Leiste des Dokumenteditors. Beide muessen gleich aussehen und
 * dasselbe tun.
 */
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import type { Editor } from '@tiptap/core';
import { TiptapEditor } from '../TiptapEditor';
import { TiptapToolbar } from './TiptapToolbar';
import { editorAufbauen } from './editorTestHilfe';

type Aufbau = (value?: string) => Editor;

const VARIANTEN: [string, Aufbau][] = [
    ['eingebaut im TiptapEditor', (value = '<p>Hallo</p>') => editorAufbauen({ value }).editor],
    ['eigenständig', (value = '<p>Hallo</p>') => {
        const { editor } = editorAufbauen({ value, hideToolbar: true });
        render(<TiptapToolbar editor={editor} />);
        return editor;
    }],
];

describe.each(VARIANTEN)('Formatierungsleiste %s', (_variante, aufbauen) => {
    it('zeigt alle Knöpfe in fester Reihenfolge, ohne den E-Mail-Button', () => {
        aufbauen();

        expect(screen.getAllByRole('button').map((k) => `${k.title}|${k.textContent?.trim()}`)).toEqual([
            'Rückgängig (Ctrl+Z)|', 'Wiederholen (Ctrl+Y)|',
            'Fett (Ctrl+B)|Fett', 'Kursiv (Ctrl+I)|Kursiv', 'Unterstrichen (Ctrl+U)|Unterstrichen',
            'Aufzählung|Liste', 'Nummerierte Liste|Nummeriert',
            'Linksbündig|', 'Zentriert|', 'Rechtsbündig|', 'Blocksatz|',
            'Bild einfügen|Bild', 'Formatierung entfernen|Reset',
        ]);
        expect(screen.getByLabelText('Textfarbe')).toHaveValue('#be123c');
        expect(screen.getByLabelText('Hintergrund')).toHaveValue('#fee2e2');
    });

    it.each([
        ['Fett (Ctrl+B)', '<p><strong>Hallo</strong></p>'],
        ['Kursiv (Ctrl+I)', '<p><em>Hallo</em></p>'],
        ['Unterstrichen (Ctrl+U)', '<p><u>Hallo</u></p>'],
        ['Aufzählung', '<ul><li><p>Hallo</p></li></ul>'],
        ['Nummerierte Liste', '<ol><li><p>Hallo</p></li></ol>'],
        ['Zentriert', '<p style="text-align: center">Hallo</p>'],
        ['Rechtsbündig', '<p style="text-align: right">Hallo</p>'],
        ['Blocksatz', '<p style="text-align: justify">Hallo</p>'],
        ['Linksbündig', '<p style="text-align: left">Hallo</p>'],
    ])('„%s“ formatiert die Auswahl', (titel, erwartet) => {
        const editor = aufbauen();
        editor.commands.selectAll();

        fireEvent.click(screen.getByTitle(titel));

        const html = editor.getHTML().replace(/;"/g, '"');
        expect(html.startsWith(erwartet)).toBe(true);
    });

    it('„Reset“ entfernt Fett und Listen', () => {
        const editor = aufbauen('<ul><li><p><strong>Hallo</strong></p></li></ul>');
        editor.commands.selectAll();

        fireEvent.click(screen.getByTitle('Formatierung entfernen'));

        expect(editor.getHTML()).not.toMatch(/<(ul|strong)/);
        expect(editor.getText()).toContain('Hallo');
    });

    it('hebt eine aktive Formatierung hervor', () => {
        aufbauen('<p><strong>Hallo</strong></p>');

        expect(screen.getByTitle('Fett (Ctrl+B)')).toHaveClass('bg-rose-100');
        expect(screen.getByTitle('Kursiv (Ctrl+I)')).not.toHaveClass('bg-rose-100');
    });

    it('sperrt Rückgängig und Wiederholen ohne Verlauf', () => {
        aufbauen();

        expect(screen.getByTitle('Rückgängig (Ctrl+Z)')).toBeDisabled();
        expect(screen.getByTitle('Wiederholen (Ctrl+Y)')).toBeDisabled();
    });

    it('setzt Textfarbe und Hintergrund auf die Auswahl', () => {
        const editor = aufbauen();
        editor.commands.selectAll();

        fireEvent.change(screen.getByLabelText('Textfarbe'), { target: { value: '#112233' } });
        expect(editor.getAttributes('textStyle').color).toBe('#112233');

        fireEvent.change(screen.getByLabelText('Hintergrund'), { target: { value: '#445566' } });
        expect(editor.getAttributes('highlight').color).toBe('#445566');
    });

    it('nimmt dem Editor beim Klick auf eine Farbbeschriftung nicht den Fokus', () => {
        aufbauen();

        for (const name of ['Textfarbe', 'Hintergrund']) {
            // fireEvent liefert false, wenn preventDefault aufgerufen wurde
            expect(fireEvent.mouseDown(screen.getByText(name))).toBe(false);
            expect(fireEvent.mouseDown(screen.getByLabelText(name))).toBe(true);
        }
    });
});

describe('Eigenständige Leiste ohne Editor', () => {
    it('zeigt den Hinweis statt der Knöpfe', () => {
        render(<TiptapToolbar editor={null} />);

        expect(screen.getByText('Klick auf einen Textblock, um ihn zu bearbeiten …')).toBeInTheDocument();
        expect(screen.queryAllByRole('button')).toHaveLength(0);
    });
});

describe('Eingebaute Leiste ein- und ausblenden', () => {
    it.each([
        ['hideToolbar', { hideToolbar: true }],
        ['readOnly', { readOnly: true }],
    ])('ist mit %s nicht da, der Text schon', (_name, props) => {
        const { editor } = editorAufbauen(props);

        expect(screen.queryByTitle('Fett (Ctrl+B)')).not.toBeInTheDocument();
        expect(screen.getByText('Hallo')).toBeInTheDocument();
        expect(editor.isEditable).toBe(!('readOnly' in props));
    });

    it.each([
        ['mit Leiste', {}, 1],
        ['ohne Leiste', { hideToolbar: true }, 1],
        ['kompakt ohne Leiste', { hideToolbar: true, compactMode: true }, 0],
    ])('zeigt den Bilder-Tipp %s passend zur Darstellung', (_name, props, anzahl) => {
        editorAufbauen(props);

        expect(screen.queryAllByText(/^Tipp: Bilder per Drag & Drop/)).toHaveLength(anzahl);
    });

    it('bietet mit emailButtons zwischen Bild und Reset den Knopf „Button“ an', () => {
        editorAufbauen({ emailButtons: true });

        expect(screen.getAllByRole('button').slice(-3).map((k) => k.textContent?.trim()))
            .toEqual(['Bild', 'Button', 'Reset']);
        expect(screen.getByTitle('Button mit Link einfügen, z. B. zur Google-Bewertung')).toBeInTheDocument();
    });
});

describe('TiptapToolbar (eigenstaendig exportierte Leiste)', () => {
    it('rendert ohne Pfeile und ohne Absturz, wenn der Editor keinen eigenen Verlauf hat', () => {
        let erfassterEditor: Editor | null = null;
        render(
            <TiptapEditor
                value="<p>Hallo</p>"
                onChange={vi.fn()}
                verlaufsModus
                hideToolbar
                onEditorReady={(ed) => { erfassterEditor = ed as Editor; }}
            />,
        );
        expect(erfassterEditor).not.toBeNull();

        expect(() => {
            const { queryByTitle } = render(<TiptapToolbar editor={erfassterEditor} />);
            // Wortlaut exakt wie in der Leiste (seit der Tippfehler-Korrektur
            // "Rückgängig"): ein falsch geschriebener Titel waere hier immer
            // null und die Zusicherung damit wertlos.
            expect(queryByTitle('Rückgängig (Ctrl+Z)')).not.toBeInTheDocument();
            expect(queryByTitle('Wiederholen (Ctrl+Y)')).not.toBeInTheDocument();
        }).not.toThrow();
    });

    it('stuerzt nicht ab, wenn der zuletzt fokussierte Editor schon abgebaut ist', () => {
        // Nachstellung: Textblock im Dokumenteditor fokussiert, dann geloescht.
        // Die globale Leiste haelt die Editor-Referenz noch, Tiptap hat den
        // Editor aber zerstoert (commandManager = null).
        let erfassterEditor: Editor | null = null;
        render(
            <TiptapEditor
                value="<p>Hallo</p>"
                onChange={vi.fn()}
                hideToolbar
                onEditorReady={(ed) => { erfassterEditor = ed as Editor; }}
            />,
        );
        expect(erfassterEditor).not.toBeNull();
        erfassterEditor!.destroy();

        const { getByText } = render(<TiptapToolbar editor={erfassterEditor} />);
        expect(getByText('Klick auf einen Textblock, um ihn zu bearbeiten …')).toBeInTheDocument();
    });

    it('zeigt fuer einen lebenden Editor weiterhin die Rueckgaengig-Pfeile', () => {
        let erfassterEditor: Editor | null = null;
        render(
            <TiptapEditor
                value="<p>Hallo</p>"
                onChange={vi.fn()}
                hideToolbar
                onEditorReady={(ed) => { erfassterEditor = ed as Editor; }}
            />,
        );

        const { queryByTitle } = render(<TiptapToolbar editor={erfassterEditor} />);
        expect(queryByTitle('Rückgängig (Ctrl+Z)')).toBeInTheDocument();
    });
});
