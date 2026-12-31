import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { KleinunternehmerSchalter } from './KleinunternehmerSchalter';

describe('KleinunternehmerSchalter', () => {
    it('zeigt den Stand und meldet das Umschalten', async () => {
        const onChange = vi.fn();
        render(<KleinunternehmerSchalter an={false} onChange={onChange} />);
        const schalter = screen.getByRole('switch', { name: 'Kleinunternehmer (§ 19 UStG)' });
        expect(schalter).toHaveAttribute('aria-checked', 'false');
        await userEvent.click(schalter);
        expect(onChange).toHaveBeenCalledWith(true);
    });

    it('erklärt Hintergrund und Wirkung am Info-Knopf', async () => {
        render(<KleinunternehmerSchalter an onChange={vi.fn()} />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Kleinunternehmer (§ 19 UStG)' }));
        const info = screen.getByRole('dialog');
        expect(info).toHaveTextContent('Darauf steht der Satz „Steuerfrei als Kleinunternehmer nach § 19 UStG.“');
        expect(info).toHaveTextContent('Gibt es im Auftrag schon eine Rechnung mit Umsatzsteuer, bekommt die nächste sie auch.');
        expect(info).toHaveTextContent('Eine neue Rechnung aus Storno übernimmt sie zuerst, du kannst sie aber umstellen.');
        expect(info).toHaveTextContent('Nimmt ein Kunde ein altes Angebot online an, geht die Auftragsbestätigung mit Umsatzsteuer raus.');
        expect(info).toHaveTextContent('In der Erfolgsanalyse zählen deine Eingangsrechnungen, Kassenbons und Barausgaben mit Umsatzsteuer');
        expect(info).toHaveTextContent('Schalt das nur ein, wenn du beim Finanzamt als Kleinunternehmer geführt wirst.');
    });
});
