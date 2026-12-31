import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { useVerwerfenFrage } from './useVerwerfenFrage';

function Knopf({ onAntwort }: { onAntwort: (verwerfen: boolean) => void }) {
    const frage = useVerwerfenFrage();
    return <button type="button" onClick={() => void frage().then(onAntwort)}>Schließen</button>;
}

it('hat „Weiter bearbeiten“ im Fokus, damit Enter keine Eingaben wegwirft', async () => {
    const onAntwort = vi.fn();
    render(<ConfirmProvider><Knopf onAntwort={onAntwort} /></ConfirmProvider>);
    fireEvent.click(screen.getByRole('button', { name: 'Schließen' }));
    const weiter = await screen.findByRole('button', { name: 'Weiter bearbeiten' });
    expect(weiter).toHaveFocus();
    fireEvent.click(weiter);
    await waitFor(() => expect(onAntwort).toHaveBeenCalledWith(false));
});
