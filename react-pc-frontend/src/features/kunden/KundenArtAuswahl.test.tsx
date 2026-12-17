import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import type { KundenArt } from '../../lib/kundenSteuerAngaben';
import { KundenArtAuswahl } from './KundenArtAuswahl';

function MitZustand({ start = 'PRIVAT', onAendern = vi.fn() }: { start?: KundenArt; onAendern?: (art: KundenArt) => void }) {
    const [art, setArt] = useState<KundenArt>(start);
    return <KundenArtAuswahl wert={art} onAendern={a => { setArt(a); onAendern(a); }} />;
}

describe('KundenArtAuswahl', () => {
    it('zeigt drei Kacheln als Radio-Gruppe „Kundenart“ mit der gewählten markiert', () => {
        render(<MitZustand start="FIRMA" />);
        const gruppe = screen.getByRole('radiogroup', { name: 'Kundenart' });
        expect(gruppe).toBeInTheDocument();
        expect(screen.getAllByRole('radio')).toHaveLength(3);
        expect(screen.getByRole('radio', { name: /Firma/ })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByRole('radio', { name: /Privatkunde/ })).toHaveAttribute('aria-checked', 'false');
        expect(screen.getByRole('radio', { name: /Öffentlicher Auftraggeber/ })).toHaveTextContent('Stadt, Gemeinde, Landkreis, Schule');
    });

    it('wählt per Klick', async () => {
        const onAendern = vi.fn();
        render(<MitZustand onAendern={onAendern} />);
        await userEvent.click(screen.getByRole('radio', { name: /Öffentlicher Auftraggeber/ }));
        expect(onAendern).toHaveBeenCalledWith('OEFFENTLICH');
        expect(screen.getByRole('radio', { name: /Öffentlicher Auftraggeber/ })).toHaveAttribute('aria-checked', 'true');
    });

    it('nur die gewählte Kachel liegt in der Tab-Reihenfolge, Pfeiltasten wechseln und fokussieren', async () => {
        const user = userEvent.setup();
        render(<MitZustand />);
        const privat = screen.getByRole('radio', { name: /Privatkunde/ });
        expect(privat).toHaveAttribute('tabindex', '0');
        expect(screen.getByRole('radio', { name: /Firma/ })).toHaveAttribute('tabindex', '-1');

        privat.focus();
        await user.keyboard('{ArrowRight}');
        expect(screen.getByRole('radio', { name: /Firma/ })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByRole('radio', { name: /Firma/ })).toHaveFocus();

        await user.keyboard('{ArrowLeft}{ArrowLeft}');
        expect(screen.getByRole('radio', { name: /Öffentlicher Auftraggeber/ })).toHaveFocus();
        expect(screen.getByRole('radio', { name: /Öffentlicher Auftraggeber/ })).toHaveAttribute('aria-checked', 'true');
    });

    it('erklärt per Info-Button, was die Kundenart bewirkt', async () => {
        render(<MitZustand />);
        await userEvent.click(screen.getByRole('button', { name: /Kundenart/ }));
        expect(screen.getByText(/welche Angaben das Programm braucht/)).toBeInTheDocument();
        expect(screen.getByText(/Bereits verschickte Rechnungen ändern sich nicht\./)).toBeInTheDocument();
    });
});
