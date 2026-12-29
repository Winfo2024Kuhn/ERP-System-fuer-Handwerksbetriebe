import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { SeitenPanel } from './seiten-panel';

function Beispiel({ onOffenChange }: { onOffenChange?: (offen: boolean) => void }) {
    const [offen, setOffen] = useState(false);
    const aendern = (wert: boolean) => { setOffen(wert); onOffenChange?.(wert); };
    return (
        <>
            <button type="button" onClick={() => aendern(true)}>Öffnen</button>
            <SeitenPanel offen={offen} onOffenChange={aendern} titel="Urlaub" untertitel="Max Mustermann"
                fuss={<button type="button">Bearbeiten</button>}>
                <p>Inhalt</p>
            </SeitenPanel>
        </>
    );
}

describe('SeitenPanel', () => {
    it('ist ein benannter Dialog rechts mit Titel, Untertitel, Inhalt und Fuß', () => {
        render(<Beispiel />);
        fireEvent.click(screen.getByRole('button', { name: 'Öffnen' }));
        const panel = screen.getByRole('dialog', { name: 'Urlaub' });
        expect(panel).toHaveAttribute('aria-modal', 'true');
        expect(panel).toHaveAttribute('data-ausrichtung', 'rechts');
        expect(panel).toHaveTextContent('Max Mustermann');
        expect(panel).toHaveTextContent('Inhalt');
        expect(screen.getByRole('button', { name: 'Bearbeiten' })).toBeInTheDocument();
    });

    it('zeigt einen Zusatz neben dem Titel, ohne ihn in den Namen zu nehmen', () => {
        render(<SeitenPanel offen onOffenChange={vi.fn()} titel="Frühere Stände" titelZusatz={<button type="button">Info</button>}>x</SeitenPanel>);
        expect(screen.getByRole('dialog', { name: 'Frühere Stände' })).toContainElement(screen.getByRole('button', { name: 'Info' }));
    });

    it('schließt mit Escape und gibt den Fokus an den Auslöser zurück', async () => {
        const onOffenChange = vi.fn();
        render(<Beispiel onOffenChange={onOffenChange} />);
        const ausloeser = screen.getByRole('button', { name: 'Öffnen' });
        ausloeser.focus();
        fireEvent.click(ausloeser);
        expect(screen.getByRole('dialog', { name: 'Urlaub' }).contains(document.activeElement)).toBe(true);
        fireEvent.keyDown(document, { key: 'Escape' });
        expect(onOffenChange).toHaveBeenLastCalledWith(false);
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        await Promise.resolve();
        expect(document.activeElement).toBe(ausloeser);
    });

    it('schließt beim Klick daneben, nicht beim Klick hinein', () => {
        render(<Beispiel />);
        fireEvent.click(screen.getByRole('button', { name: 'Öffnen' }));
        fireEvent.click(screen.getByText('Inhalt'));
        expect(screen.getByRole('dialog')).toBeInTheDocument();
        fireEvent.click(screen.getByTestId('seiten-panel-daneben'));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
});
