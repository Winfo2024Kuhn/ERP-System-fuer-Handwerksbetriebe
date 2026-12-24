import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ThemenRahmen } from './ThemenRahmen';
import type { ThemenGruppe } from './themen';

const GRUPPEN: ThemenGruppe[] = [
    { titel: 'Arbeitszeit und Urlaub', eintraege: [
        { id: 'start', label: 'Start der Zeiterfassung' },
        { id: 'resturlaub', label: 'Resturlaub', stand: 'verfällt nach dem 31. März', kennzeichen: { art: 'punkt', text: 'nicht gespeichert' } },
    ] },
    { titel: 'Steuerbüro', eintraege: [{ id: 'datev', label: 'DATEV' }] },
];

function zeige(gruppen = GRUPPEN, onWechsel = vi.fn()) {
    render(
        <ThemenRahmen gruppen={gruppen} aktiv="start" onWechsel={onWechsel} hrefFuer={(id) => `#zeiterfassung/${id}`} ariaLabel="Themen der Zeiterfassung">
            <p>Inhalt</p>
        </ThemenRahmen>,
    );
    return onWechsel;
}

describe('ThemenRahmen', () => {
    it('zeigt echte Links mit Gruppen, Stand und aktivem Eintrag', () => {
        zeige();
        const nav = screen.getByRole('navigation', { name: 'Themen der Zeiterfassung' });
        expect(within(nav).getByRole('list', { name: 'Steuerbüro' })).toBeInTheDocument();
        const aktiv = within(nav).getByRole('link', { name: 'Start der Zeiterfassung' });
        expect(aktiv).toHaveAttribute('aria-current', 'true');
        expect(aktiv).toHaveAttribute('href', '#zeiterfassung/start');
        const rest = within(nav).getByRole('link', { name: /Resturlaub/ });
        expect(rest).not.toHaveAttribute('aria-current');
        expect(rest).toHaveTextContent('verfällt nach dem 31. März');
        expect(rest).toHaveTextContent('nicht gespeichert');
        expect(screen.getByText('Inhalt')).toBeInTheDocument();
    });

    it('meldet einen Klick, ohne die Adresse selbst zu ändern, und lässt „neuer Tab“ dem Browser', () => {
        const onWechsel = zeige();
        const datev = screen.getByRole('link', { name: 'DATEV' });
        expect(fireEvent.click(datev)).toBe(false);
        expect(onWechsel).toHaveBeenCalledExactlyOnceWith('datev');
        fireEvent.click(datev, { metaKey: true });
        expect(onWechsel).toHaveBeenCalledTimes(1);
    });

    it('bietet dieselben Themen als Auswahl für schmale Fenster', async () => {
        const onWechsel = zeige();
        await userEvent.click(screen.getByRole('combobox', { name: 'Themen der Zeiterfassung' }));
        expect(screen.getByRole('group', { name: 'Arbeitszeit und Urlaub' })).toBeInTheDocument();
        await userEvent.click(screen.getByRole('option', { name: 'DATEV' }));
        expect(onWechsel).toHaveBeenCalledWith('datev');
    });

    it('lässt bei nur einem Thema das Verzeichnis weg', () => {
        zeige([{ eintraege: [{ id: 'start', label: 'Postfächer' }] }]);
        expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.getByText('Inhalt')).toBeInTheDocument();
    });
});
