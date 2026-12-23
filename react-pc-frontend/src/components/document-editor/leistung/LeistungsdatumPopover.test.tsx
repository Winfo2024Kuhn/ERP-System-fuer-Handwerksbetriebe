import { useState } from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { LeistungsdatumPopover } from './LeistungsdatumPopover';
import { KEINE_LEISTUNGSZEIT, type Leistungszeit } from './leistungszeit';

const ANKER = { left: 100, top: 100, bottom: 120 };

function starte(anfang: Leistungszeit = KEINE_LEISTUNGSZEIT) {
    const onAendern = vi.fn();
    const onSchliessen = vi.fn();
    let setzeVonAussen: (neu: Leistungszeit) => void = () => { };
    function Huelle() {
        const [leistung, setLeistung] = useState(anfang);
        setzeVonAussen = setLeistung;
        return (
            <LeistungsdatumPopover
                anker={ANKER}
                leistung={leistung}
                onAendern={neu => { onAendern(neu); setLeistung(neu); }}
                onSchliessen={onSchliessen}
            />
        );
    }
    render(<Huelle />);
    return { onAendern, onSchliessen, vonAussen: (neu: Leistungszeit) => setzeVonAussen(neu) };
}

async function trageEin(user: UserEvent, feld: string, datum: string) {
    await user.click(screen.getByRole('button', { name: feld }));
    await user.type(await screen.findByLabelText('Datum eingeben'), `${datum}{Enter}`);
}

describe('LeistungsdatumPopover', () => {
    it('übernimmt einen Tag sofort', async () => {
        const user = userEvent.setup();
        const { onAendern } = starte();
        expect(screen.getByRole('radio', { name: 'Ein Tag' })).toHaveAttribute('aria-checked', 'true');
        expect(screen.queryByRole('button', { name: 'Datum leeren' })).not.toBeInTheDocument();
        await trageEin(user, 'Tag der Arbeit', '15.12.2026');
        expect(onAendern).toHaveBeenLastCalledWith({ von: '2026-12-15', bis: null });
        expect(screen.getByRole('button', { name: 'Tag der Arbeit' })).toHaveTextContent('15.12.2026');
    });

    it('übernimmt einen Zeitraum erst, wenn Beginn und Ende da sind', async () => {
        const user = userEvent.setup();
        const { onAendern } = starte();
        await user.click(screen.getByRole('radio', { name: 'Von – bis' }));
        await trageEin(user, 'Beginn der Arbeiten', '01.12.2026');
        expect(onAendern).not.toHaveBeenCalled();
        expect(screen.getByText('Bitte auch das Ende der Arbeiten eintragen.')).toBeInTheDocument();
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        await trageEin(user, 'Ende der Arbeiten', '15.12.2026');
        expect(onAendern).toHaveBeenLastCalledWith({ von: '2026-12-01', bis: '2026-12-15' });
    });

    it('zeigt Ende vor Beginn am Feld und übernimmt nichts', async () => {
        const user = userEvent.setup();
        const { onAendern } = starte({ von: '2026-12-10', bis: '2026-12-15' });
        await trageEin(user, 'Ende der Arbeiten', '01.12.2026');
        expect(screen.getByRole('alert')).toHaveTextContent('Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.');
        expect(screen.getByRole('button', { name: 'Ende der Arbeiten' })).toHaveAttribute('aria-invalid', 'true');
        expect(onAendern).not.toHaveBeenCalled();
    });

    it('meldet ein Ende ohne Beginn am Feld „Von“', async () => {
        const user = userEvent.setup();
        const { onAendern } = starte();
        await user.click(screen.getByRole('radio', { name: 'Von – bis' }));
        await trageEin(user, 'Ende der Arbeiten', '15.12.2026');
        expect(screen.getByRole('button', { name: 'Beginn der Arbeiten' })).toHaveAttribute('aria-invalid', 'true');
        expect(screen.getByRole('alert')).toHaveTextContent('Bitte auch den Beginn der Arbeiten eintragen.');
        expect(onAendern).not.toHaveBeenCalled();
    });

    it('„Datum leeren“ nimmt den Eintrag heraus und verschwindet', async () => {
        const user = userEvent.setup();
        const { onAendern } = starte({ von: '2026-12-01', bis: '2026-12-15' });
        await user.click(screen.getByRole('button', { name: 'Datum leeren' }));
        expect(onAendern).toHaveBeenLastCalledWith(KEINE_LEISTUNGSZEIT);
        expect(screen.queryByRole('button', { name: 'Datum leeren' })).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Beginn der Arbeiten' })).toHaveFocus();
    });

    it('„Datum leeren“ bei einem Tag: Fokus auf dem Datumsfeld', async () => {
        const user = userEvent.setup();
        starte({ von: '2026-12-15', bis: null });
        await user.click(screen.getByRole('button', { name: 'Datum leeren' }));
        expect(screen.getByRole('button', { name: 'Tag der Arbeit' })).toHaveFocus();
    });

    it('behält das Ende, wenn man nur kurz auf „Ein Tag“ schaltet', async () => {
        const user = userEvent.setup();
        const { onAendern } = starte({ von: '2026-12-01', bis: '2026-12-15' });
        await user.click(screen.getByRole('radio', { name: 'Ein Tag' }));
        expect(onAendern).toHaveBeenLastCalledWith({ von: '2026-12-01', bis: null });
        await user.click(screen.getByRole('radio', { name: 'Von – bis' }));
        expect(onAendern).toHaveBeenLastCalledWith({ von: '2026-12-01', bis: '2026-12-15' });
    });

    it('folgt einem Rückgängig von außen', async () => {
        const { vonAussen } = starte({ von: '2026-12-01', bis: null });
        await vi.waitFor(() => { vonAussen({ von: '2026-11-05', bis: null }); });
        expect(await screen.findByText('05.11.2026')).toBeInTheDocument();
    });

    it('erklärt über den Info-Button, was das Datum bewirkt, und bleibt dabei offen', async () => {
        const user = userEvent.setup();
        const { onSchliessen } = starte();
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Leistungsdatum' }));
        const erklaerung = screen.getByText(/Ohne Eintrag meldet die E-Rechnung das Rechnungsdatum\./);
        expect(screen.getByText(/Der Kunde und das Finanzamt sehen, wann du gearbeitet hast\./)).toBeInTheDocument();
        await user.click(erklaerung);
        expect(onSchliessen).not.toHaveBeenCalled();
    });

    it('schließt mit Escape, „Schließen“ und einem Klick daneben, nicht mit einem Klick hinein oder auf einen Chip', async () => {
        const user = userEvent.setup();
        const { onSchliessen } = starte();
        const chip = document.createElement('span');
        chip.setAttribute('data-leistungsdatum-chip', 'datum');
        document.body.append(chip);
        fireEvent.mouseDown(chip);
        fireEvent.mouseDown(screen.getByRole('dialog', { name: 'Leistungsdatum' }));
        expect(onSchliessen).not.toHaveBeenCalled();
        chip.remove();

        fireEvent.mouseDown(document.body);
        expect(onSchliessen).toHaveBeenCalledTimes(1);
        await user.keyboard('{Escape}');
        expect(onSchliessen).toHaveBeenCalledTimes(2);
        await user.click(screen.getByRole('button', { name: 'Schließen' }));
        expect(onSchliessen).toHaveBeenCalledTimes(3);
    });
});
