import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../ui/toast';
import { HandyAppKarte } from './HandyAppKarte';

function zeige(writeText: (text: string) => Promise<void>) {
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
    render(<ToastProvider><HandyAppKarte /></ToastProvider>);
    fireEvent.click(screen.getByRole('button', { name: 'Adresse kopieren' }));
}

describe('HandyAppKarte', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('kopiert die Adresse der Handy-App und bestätigt es', async () => {
        const writeText = vi.fn(async () => {});
        zeige(writeText);
        expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/zeiterfassung`);
        expect(await screen.findByText('Adresse kopiert.')).toBeInTheDocument();
    });

    it('sagt, wenn das Kopieren nicht geht', async () => {
        zeige(async () => { throw new Error('verboten'); });
        expect(await screen.findByText(/konnte nicht kopiert werden/)).toBeInTheDocument();
    });
});
