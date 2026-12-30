import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { AuswahlKarten } from './auswahl-karten';

describe('AuswahlKarten', () => {
    it('ist eine Radiogruppe mit Titel, Zusatz und Erklärung', () => {
        const onChange = vi.fn();
        render(<AuswahlKarten beschriftung="Verfall" wert="ja" onChange={onChange} optionen={[
            { wert: 'ja', titel: 'Verfällt', text: 'Bis zum Tag', zusatz: 'Standard' }, { wert: 'nein', titel: 'Bleibt', text: 'Für immer' }]} />);
        expect(screen.getByRole('radiogroup', { name: 'Verfall' })).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: /Verfällt/ })).toBeChecked();
        expect(screen.getByText('Standard')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('radio', { name: /Bleibt/ }));
        expect(onChange).toHaveBeenCalledWith('nein');
    });
});
