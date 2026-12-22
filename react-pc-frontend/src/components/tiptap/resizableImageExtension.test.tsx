/** Bild-Erweiterung im echten Editor: Lesen/Schreiben des HTML und die Bedienung am Bild. */
import { describe, expect, it, vi } from 'vitest';
import { fireEvent } from '@testing-library/react';
import type { Editor } from '@tiptap/core';
import { BILD_SRC, bilderIm, editorAufbauen } from './editorTestHilfe';

const mitBild = (attribute = '') => editorAufbauen({ value: `<p><img src="${BILD_SRC}"${attribute}></p>` });

function huelle(container: HTMLElement): HTMLElement {
    const element = container.querySelector<HTMLElement>('.tiptap-image-wrapper');
    if (!element) throw new Error('Bild nicht gefunden');
    return element;
}

function bildMarkieren(editor: Editor) {
    editor.commands.setNodeSelection(1);
}

describe('Bild-Erweiterung: HTML lesen und schreiben', () => {
    it.each([
        ['aus den Attributen', ' width="200" height="120"', '200', '120'],
        ['aus dem Stil', ' style="width: 180px; height: 90px"', '180', '90'],
    ])('liest Breite und Höhe %s', (_name, attribute, breite, hoehe) => {
        const { editor } = mitBild(attribute);

        expect(bilderIm(editor)[0]).toMatchObject({ src: BILD_SRC, width: breite, height: hoehe });
        const bild = new DOMParser().parseFromString(editor.getHTML(), 'text/html').querySelector('img');
        expect(bild?.getAttribute('width')).toBe(breite);
        expect(bild?.getAttribute('height')).toBe(hoehe);
        expect(bild?.style.width).toBe(`${breite}px`);
        expect(bild?.style.height).toBe(`${hoehe}px`);
    });

    it('schreibt ohne Größenangabe 300 Pixel Breite und keine Höhe', () => {
        const { editor } = mitBild();

        const bild = new DOMParser().parseFromString(editor.getHTML(), 'text/html').querySelector('img');
        expect(bild?.getAttribute('width')).toBe('300');
        expect(bild?.style.width).toBe('300px');
        expect(bild?.hasAttribute('height')).toBe(false);
    });
});

describe('Bild-Erweiterung: Bedienung am Bild', () => {
    it('zeigt Griffe und Löschknopf nur am markierten Bild', () => {
        const { container, editor } = mitBild();
        const bild = huelle(container);
        expect(bild.querySelectorAll('.tiptap-image-handle')).toHaveLength(0);

        bildMarkieren(editor);

        expect(bild).toHaveClass('tiptap-image-selected');
        expect(bild.querySelectorAll('.tiptap-image-handle')).toHaveLength(8);
        expect(bild.querySelector('.tiptap-image-delete')).toHaveTextContent('×');

        editor.commands.setTextSelection(2);
        expect(bild).not.toHaveClass('tiptap-image-selected');
        expect(bild.children).toHaveLength(1);
    });

    it('löscht das Bild über den Löschknopf', () => {
        const { container, editor } = mitBild();
        bildMarkieren(editor);

        fireEvent.mouseDown(huelle(container).querySelector('.tiptap-image-delete')!);

        expect(bilderIm(editor)).toHaveLength(0);
    });

    // Reihenfolge der Griffe: tl, tr, bl, br, l, r, t, b. Start 200 x 100, Zug um (+40, +20).
    it.each([
        ['oben links', 0, 160, 80],
        ['oben rechts', 1, 240, 120],
        ['unten links', 2, 160, 80],
        ['unten rechts', 3, 240, 120],
        ['links', 4, 160, 100],
        ['rechts', 5, 240, 100],
        ['oben', 6, 200, 80],
        ['unten', 7, 200, 120],
    ])('Ziehen am Griff %s ändert die Größe', (_name, griff, breite, hoehe) => {
        const { container, editor } = mitBild();
        bildMarkieren(editor);
        const bild = huelle(container);
        vi.spyOn(bild, 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 0, 200, 100));

        fireEvent.mouseDown(bild.querySelectorAll('.tiptap-image-handle')[griff], { clientX: 0, clientY: 0 });
        expect(bild.draggable).toBe(false);
        fireEvent.mouseMove(document, { clientX: 40, clientY: 20 });
        fireEvent.mouseUp(document);
        fireEvent.mouseMove(document, { clientX: 400, clientY: 400 });

        expect(bild.draggable).toBe(true);
        expect(bilderIm(editor)[0]).toMatchObject({ width: breite, height: hoehe });
    });

    it('wird beim Ziehen nicht kleiner als 50 Pixel', () => {
        const { container, editor } = mitBild();
        bildMarkieren(editor);
        const bild = huelle(container);
        vi.spyOn(bild, 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 0, 200, 100));

        fireEvent.mouseDown(bild.querySelectorAll('.tiptap-image-handle')[5], { clientX: 0, clientY: 0 });
        fireEvent.mouseMove(document, { clientX: -500, clientY: 0 });
        fireEvent.mouseUp(document);

        expect(bilderIm(editor)[0]).toMatchObject({ width: 50 });
    });
});
