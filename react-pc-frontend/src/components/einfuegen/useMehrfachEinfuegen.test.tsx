/**
 * Vitest-Suite fuer das mehrfache Einfuegen aus einem offenen Auswahlfenster.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, renderHook, screen } from '@testing-library/react';
import { useMehrfachEinfuegen, istErsterKlick } from './useMehrfachEinfuegen';
import { EinfuegenFuss } from './EinfuegenFuss';
import { EingefuegtMarke } from './EingefuegtMarke';

describe('useMehrfachEinfuegen', () => {
    it('zählt je Eintrag und gesamt und merkt sich die Ansage', () => {
        const { result } = renderHook(() => useMehrfachEinfuegen());
        act(() => result.current.melde('7', 'Leistung „Mauerwerk“ eingefügt'));
        act(() => result.current.melde('7', 'Leistung „Mauerwerk“ eingefügt'));
        act(() => result.current.melde('9', 'Leistung „Putz“ eingefügt'));

        expect(result.current.anzahlVon('7')).toBe(2);
        expect(result.current.anzahlVon('9')).toBe(1);
        expect(result.current.anzahlVon('1')).toBe(0);
        expect(result.current.gesamt).toBe(3);
        expect(result.current.ansage).toBe('Leistung „Putz“ eingefügt');
    });

    it('fängt nach dem Zurücksetzen wieder bei null an', () => {
        const { result } = renderHook(() => useMehrfachEinfuegen());
        act(() => result.current.melde('7', 'x'));
        act(() => result.current.zuruecksetzen());
        expect(result.current.gesamt).toBe(0);
        expect(result.current.anzahlVon('7')).toBe(0);
        expect(result.current.ansage).toBe('');
    });
});

describe('istErsterKlick', () => {
    it('lässt den zweiten Klick eines Doppelklicks durch nicht zu, Tastatur (detail 0) schon', () => {
        expect(istErsterKlick({ detail: 1 })).toBe(true);
        expect(istErsterKlick({ detail: 0 })).toBe(true);
        expect(istErsterKlick({ detail: 2 })).toBe(false);
    });
});

describe('EinfuegenFuss', () => {
    it('zeigt den Hinweis, solange nichts eingefügt ist, und schließt mit „Fertig“', () => {
        const onFertig = vi.fn();
        render(<EinfuegenFuss anzahl={0} ansage="" onFertig={onFertig} />);
        expect(screen.getByText('Ein Klick fügt ein, das Fenster bleibt offen.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Schließen' }));
        expect(onFertig).toHaveBeenCalledTimes(1);
    });

    it('nennt die Anzahl und sagt das letzte Einfügen für Screenreader an', () => {
        render(<EinfuegenFuss anzahl={3} ansage="Leistung „Putz“ eingefügt" onFertig={vi.fn()} />);
        expect(screen.getByText('3 eingefügt')).toBeInTheDocument();
        expect(screen.getByText('Leistung „Putz“ eingefügt')).toHaveAttribute('aria-live', 'polite');
    });
});

describe('EingefuegtMarke', () => {
    it('zeigt nichts bei 0 und sonst „N× eingefügt“', () => {
        const { container, rerender } = render(<EingefuegtMarke anzahl={0} />);
        expect(container).toBeEmptyDOMElement();
        rerender(<EingefuegtMarke anzahl={2} />);
        expect(screen.getByText('2× eingefügt')).toBeInTheDocument();
    });
});
