/**
 * Bilder einfuegen auf allen drei Wegen (Ablegen, Strg+V, Dateiauswahl) mit
 * echtem Tiptap-Editor und echtem FileReader. Nur `posAtCoords` ist ersetzt,
 * weil jsdom kein Layout kennt.
 */
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import type { Editor } from '@tiptap/core';
import { bilderIm, editorAufbauen } from './editorTestHilfe';

const bild = (inhalt: string, typ = 'image/png') => new File([inhalt], `${inhalt}.png`, { type: typ });
const textdatei = () => new File(['Text'], 'notiz.txt', { type: 'text/plain' });
const srcVon = (inhalt: string, typ = 'image/png') => `data:${typ};base64,${btoa(inhalt)}`;

/** Laesst wartende FileReader fertig werden, damit "nichts eingefuegt" wirklich etwas aussagt. */
const kurzWarten = () => new Promise((fertig) => setTimeout(fertig, 50));

function dateiFeld(container: HTMLElement): HTMLInputElement {
    const feld = container.querySelector<HTMLInputElement>('input[type="file"]');
    if (!feld) throw new Error('Dateifeld nicht gefunden');
    return feld;
}

describe('Bild ablegen (Drag & Drop)', () => {
    function ablegen(editor: Editor, dateien: File[]) {
        const posAtCoords = vi.spyOn(editor.view, 'posAtCoords')
            .mockReturnValue({ pos: 3, inside: 0 });
        // jsdom kennt kein DragEvent, die Mausposition ginge mit fireEvent.drop verloren.
        const ereignis = Object.assign(
            new MouseEvent('drop', { bubbles: true, cancelable: true, clientX: 40, clientY: 25 }),
            { dataTransfer: { files: dateien, getData: () => '' } },
        );
        const weiter = fireEvent(editor.view.dom, ereignis);
        return { posAtCoords, abgefangen: !weiter };
    }

    it('fügt das Bild an der Mausposition mit Breite 300 ein', async () => {
        const { editor } = editorAufbauen();

        const { posAtCoords, abgefangen } = ablegen(editor, [bild('A')]);

        expect(abgefangen).toBe(true);
        await waitFor(() => expect(bilderIm(editor)).toHaveLength(1));
        expect(bilderIm(editor)[0]).toMatchObject({ src: srcVon('A'), width: 300 });
        expect(posAtCoords).toHaveBeenLastCalledWith({ left: 40, top: 25 });
        // Position 3 = zwischen "Ha" und "llo"
        expect(editor.state.doc.nodeAt(3)?.type.name).toBe('image');
        expect(editor.getText()).toContain('Ha');
    });

    it('fügt alle abgelegten Bilder ein und lässt andere Dateien weg', async () => {
        const { editor } = editorAufbauen();

        ablegen(editor, [bild('A'), textdatei(), bild('B', 'image/jpeg')]);

        await waitFor(() => expect(bilderIm(editor)).toHaveLength(2));
        await kurzWarten();
        expect(bilderIm(editor).map((b) => b.src).sort())
            .toEqual([srcVon('A'), srcVon('B', 'image/jpeg')].sort());
    });

    it('ignoriert Dateien, die kein Bild sind', async () => {
        const { editor } = editorAufbauen();

        ablegen(editor, [textdatei()]);

        await kurzWarten();
        expect(bilderIm(editor)).toHaveLength(0);
    });

    it('fügt nichts ein, wenn die Mausposition beim Einsetzen außerhalb des Textes liegt', async () => {
        const { editor } = editorAufbauen();

        const { posAtCoords, abgefangen } = ablegen(editor, [bild('A')]);
        posAtCoords.mockReturnValue(null);

        expect(abgefangen).toBe(true);
        await kurzWarten();
        expect(bilderIm(editor)).toHaveLength(0);
    });

    it('überlässt innerhalb des Editors verschobene Inhalte ProseMirror', async () => {
        const { editor } = editorAufbauen();
        const ereignis = Object.assign(new Event('drop', { cancelable: true }), {
            dataTransfer: { files: [bild('A')] },
        }) as unknown as DragEvent;

        const behandelt = editor.view.someProp('handleDrop',
            (f) => f(editor.view, ereignis, editor.state.doc.slice(0, 0), true));

        expect(behandelt).toBeFalsy();
        await kurzWarten();
        expect(bilderIm(editor)).toHaveLength(0);
    });
});

describe('Bild einfügen (Strg+V)', () => {
    const eintrag = (typ: string, datei: File | null) => ({ type: typ, getAsFile: () => datei });

    function einfuegen(editor: Editor, items: ReturnType<typeof eintrag>[] | undefined) {
        const weiter = fireEvent.paste(editor.view.dom, {
            clipboardData: { items, getData: () => '', files: [] },
        });
        return { abgefangen: !weiter };
    }

    it('setzt das Bild ohne feste Breite an den Cursor', async () => {
        const { editor } = editorAufbauen();

        const { abgefangen } = einfuegen(editor, [eintrag('image/png', bild('A'))]);

        expect(abgefangen).toBe(true);
        await waitFor(() => expect(bilderIm(editor)).toHaveLength(1));
        expect(bilderIm(editor)[0]).toMatchObject({ src: srcVon('A'), width: null, height: null });
    });

    it('nimmt nur das erste Bild und überspringt Text davor', async () => {
        const { editor } = editorAufbauen();

        einfuegen(editor, [
            eintrag('text/html', null), eintrag('image/png', bild('A')), eintrag('image/png', bild('B')),
        ]);

        await waitFor(() => expect(bilderIm(editor)).toHaveLength(1));
        await kurzWarten();
        expect(bilderIm(editor).map((b) => b.src)).toEqual([srcVon('A')]);
    });

    it('fängt ein Bild ohne lesbare Datei ab, ohne etwas einzufügen', async () => {
        const { editor } = editorAufbauen();

        const { abgefangen } = einfuegen(editor, [eintrag('image/png', null)]);

        expect(abgefangen).toBe(true);
        await kurzWarten();
        expect(bilderIm(editor)).toHaveLength(0);
    });

    it.each([
        ['Text', [eintrag('text/plain', null)]],
        ['einer leeren Zwischenablage', undefined],
    ])('greift bei %s nicht ein', (_name, items) => {
        const { editor } = editorAufbauen();
        const ereignis = {
            clipboardData: { items, getData: () => '' }, preventDefault: vi.fn(),
        } as unknown as ClipboardEvent;

        const behandelt = editor.view.someProp('handlePaste',
            (f) => f(editor.view, ereignis, editor.state.doc.slice(0, 0)));

        expect(behandelt).toBeFalsy();
        expect(ereignis.preventDefault).not.toHaveBeenCalled();
    });
});

describe('Bild über die Dateiauswahl', () => {
    it('der Knopf „Bild“ öffnet die Dateiauswahl', () => {
        const { container } = editorAufbauen();
        const klick = vi.spyOn(dateiFeld(container), 'click');

        fireEvent.click(screen.getByTitle('Bild einfügen'));

        expect(klick).toHaveBeenCalledTimes(1);
    });

    it('fügt ein gewähltes Bild ohne feste Breite ein und lässt andere Dateien weg', async () => {
        const { container, editor } = editorAufbauen();

        fireEvent.change(dateiFeld(container), { target: { files: [textdatei(), bild('A')] } });

        await waitFor(() => expect(bilderIm(editor)).toHaveLength(1));
        await kurzWarten();
        expect(bilderIm(editor)).toHaveLength(1);
        expect(bilderIm(editor)[0]).toMatchObject({ src: srcVon('A'), width: null });
    });

    it('liest alle gewählten Bilder ein', async () => {
        const { container, editor } = editorAufbauen();
        const gelesen = vi.spyOn(FileReader.prototype, 'readAsDataURL');

        fireEvent.change(dateiFeld(container), { target: { files: [bild('A'), bild('B')] } });

        expect(gelesen).toHaveBeenCalledTimes(2);
        await waitFor(() => expect(bilderIm(editor)).toHaveLength(2));
        gelesen.mockRestore();
    });

    it('leert das Feld, damit dieselbe Datei noch einmal gewählt werden kann', () => {
        const { container } = editorAufbauen();
        const feld = dateiFeld(container);
        const setzen = vi.fn();
        Object.defineProperty(feld, 'value', { configurable: true, get: () => 'x', set: setzen });

        fireEvent.change(feld, { target: { files: [textdatei()] } });

        expect(setzen).toHaveBeenCalledWith('');
    });
});
