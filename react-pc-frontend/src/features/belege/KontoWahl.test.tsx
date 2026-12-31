import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Sachkonto } from '../../types';
import { KontoWahl } from './KontoWahl';

const sachkonten = ['Material', 'Tanken', 'Porto', 'Werkzeug', 'Büro'].map((bezeichnung, i) => ({ id: i + 1, nummer: `49${i}0`, bezeichnung, kontoTyp: 'AUFWAND', aktiv: true, sortierung: i })) as Sachkonto[];
const zeige = (wert: number | null = null, disabled = false) => {
    const onChange = vi.fn();
    render(<KontoWahl sachkonten={sachkonten} wert={wert} onChange={onChange} disabled={disabled} />);
    return onChange;
};
const waehle = (name: string) => {
    fireEvent.click(screen.getByRole('button', { name: 'Wofür war das?' }));
    fireEvent.click(screen.getByRole('option', { name: new RegExp(name) }));
};
const zuletzt = () => within(screen.getByRole('group', { name: 'Zuletzt gewählt' })).getAllByRole('button').map((b) => b.textContent);

afterEach(() => { cleanup(); localStorage.clear(); });

describe('Wofür war das?', () => {
    it('merkt sich die letzten vier Konten, das neueste vorn', () => {
        const onChange = zeige();
        expect(screen.queryByRole('group', { name: 'Zuletzt gewählt' })).toBeNull();
        for (const name of ['Material', 'Tanken', 'Porto', 'Werkzeug', 'Büro', 'Tanken']) waehle(name);
        expect(onChange).toHaveBeenLastCalledWith(2);
        expect(zuletzt()).toEqual(['Tanken', 'Büro', 'Werkzeug', 'Porto']);
        cleanup();
        const danach = zeige(2);
        expect(screen.getByRole('button', { name: 'Tanken', pressed: true })).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Porto' }));
        expect(danach).toHaveBeenCalledWith(3);
    });

    it('zeigt gesperrt keine Schnellwahl und übergeht gelöschte Konten', () => {
        localStorage.setItem('erp.gemerkt.kasse-zuletzt-konten', '[99,1]');
        zeige();
        expect(zuletzt()).toEqual(['Material']);
        cleanup();
        zeige(1, true);
        expect(screen.queryByRole('group', { name: 'Zuletzt gewählt' })).toBeNull();
    });
});
