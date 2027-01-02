import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { SkontoWerte } from '../../../lib/skonto';
import type { SkontoZusage } from '../../../lib/skontoZusage';
import { SkontoFuss } from './SkontoFuss';
import { SkontoPopover } from './SkontoPopover';

const ANKER = { top: 500, bottom: 520, left: 100, right: 200, width: 100, height: 20 } as DOMRect;
const WERTE: SkontoWerte = { prozent: 2, tage: 10 };

describe('SkontoFuss', () => {
    it('nennt Prozent und Tage und öffnet die Auswahl', async () => {
        const onOeffnen = vi.fn();
        render(<SkontoFuss wert={WERTE} onOeffnen={onOeffnen} />);
        await userEvent.click(screen.getByRole('button', { name: /^Skonto: 2\s% in 10\sTagen$/ }));
        expect(onOeffnen).toHaveBeenCalledTimes(1);
    });

    it('ohne Skonto steht „aus“, gebucht ist es nur Text', () => {
        const { rerender } = render(<SkontoFuss wert={null} onOeffnen={vi.fn()} />);
        expect(screen.getByRole('button', { name: 'Skonto: aus' })).toBeInTheDocument();
        rerender(<SkontoFuss wert={WERTE} />);
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(screen.getByText(/2\s% in 10\sTagen/)).toBeInTheDocument();
    });
});

function Aufbau({ start, onAendern, ausgeschaltet = false, zusage = null }: { start: SkontoWerte | null; onAendern: (w: SkontoWerte | null | undefined) => void; ausgeschaltet?: boolean; zusage?: SkontoZusage | null }) {
    const [wert, setWert] = useState(start);
    return (
        <SkontoPopover
            anker={ANKER} dokumentTyp="RECHNUNG" zusage={zusage} skonto={wert} vorschlag={{ prozent: 3, tage: 8 }} ausgeschaltet={ausgeschaltet}
            rechnungsdatum="2027-01-02" brutto={1190}
            onAendern={w => { if (w !== undefined) setWert(w); onAendern(w); }} onSchliessen={vi.fn()}
        />
    );
}

const schalter = () => screen.getByRole('switch', { name: 'Skonto auf dieser Rechnung' });
const prozent = () => screen.getByLabelText('Skonto in Prozent');

describe('SkontoPopover', () => {
    it('zeigt die Vorschau mit letztem Tag und Betrag und rechnet bei jeder Eingabe neu', async () => {
        const onAendern = vi.fn();
        render(<Aufbau start={WERTE} onAendern={onAendern} />);
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/bis 12\.01\.2027: 1\.166,20\s€/);
        await userEvent.clear(prozent());
        // Halb getippt: auf der Rechnung bleibt der alte Wert, die Eingabe gilt als unfertig.
        expect(onAendern).toHaveBeenLastCalledWith(undefined);
        expect(screen.queryByTestId('skonto-vorschau')).not.toBeInTheDocument();
        expect(screen.getByRole('alert')).toHaveTextContent('Prozentsatz');
        await userEvent.type(prozent(), '3');
        expect(onAendern).toHaveBeenLastCalledWith({ prozent: 3, tage: 10 });
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/1\.154,30\s€/);
    });

    it('einschalten nimmt den Vorschlag, ausschalten entfernt das Skonto', async () => {
        const onAendern = vi.fn();
        render(<Aufbau start={null} onAendern={onAendern} />);
        expect(screen.queryByLabelText('Skonto in Prozent')).not.toBeInTheDocument();
        await userEvent.click(schalter());
        expect(onAendern).toHaveBeenLastCalledWith({ prozent: 3, tage: 8 });
        await userEvent.click(schalter());
        expect(onAendern).toHaveBeenLastCalledWith(null);
        expect(schalter()).toHaveAttribute('aria-checked', 'false');
    });

    it('in den Einstellungen ausgeschaltet: nur noch abschalten', async () => {
        const onAendern = vi.fn();
        render(<Aufbau start={WERTE} onAendern={onAendern} ausgeschaltet />);
        expect(screen.getByText('Skonto ist in den Einstellungen ausgeschaltet.')).toBeInTheDocument();
        expect(prozent()).toBeDisabled();
        await userEvent.click(schalter());
        expect(onAendern).toHaveBeenCalledWith(null);
        expect(schalter()).toBeDisabled();
    });

    it('ausgeschaltet, aber zugesagt: wieder an geht nur mit genau den zugesagten Werten', async () => {
        const onAendern = vi.fn();
        const zusage = { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', prozent: 2, tage: 10 };
        render(<Aufbau start={{ prozent: 3, tage: 14 }} onAendern={onAendern} ausgeschaltet zusage={zusage} />);
        await userEvent.click(schalter());
        expect(schalter()).toBeEnabled();
        await userEvent.click(schalter());
        expect(onAendern).toHaveBeenLastCalledWith({ prozent: 2, tage: 10 });
        expect(prozent()).toHaveValue('2');
        expect(prozent()).toBeDisabled();
    });

    it('zieht nach, wenn Rückgängig den Wert von außen ändert', () => {
        const rest = { anker: ANKER, dokumentTyp: 'RECHNUNG', zusage: null, vorschlag: null, ausgeschaltet: false, rechnungsdatum: '2027-01-02', brutto: null, onAendern: vi.fn(), onSchliessen: vi.fn() };
        const { rerender } = render(<SkontoPopover {...rest} skonto={WERTE} />);
        rerender(<SkontoPopover {...rest} skonto={{ prozent: 5, tage: 7 }} />);
        expect(prozent()).toHaveValue('5');
        // Ohne bekannte Umsatzsteuer gibt es keinen Betrag, nur den Tag.
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/bis 09\.01\.2027$/);
    });

    it('Angebot: eigene Beschriftung, kein Datum, und was schon zugesagt ist', () => {
        const zusage = { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', prozent: 2, tage: 10 };
        render(<SkontoPopover
            anker={ANKER} dokumentTyp="AUFTRAGSBESTAETIGUNG" zusage={zusage} skonto={WERTE} vorschlag={null} ausgeschaltet={false}
            rechnungsdatum="2027-01-02" brutto={1190} onAendern={vi.fn()} onSchliessen={vi.fn()}
        />);
        expect(screen.getByRole('switch', { name: 'Skonto auf dieser Auftragsbestätigung' })).toBeInTheDocument();
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/^2\s% bei Zahlung in 10\sTagen ab Rechnungsdatum$/);
        expect(screen.getByText(/^Zugesagt im Angebot AN-2027-001/)).toBeInTheDocument();
    });
});
