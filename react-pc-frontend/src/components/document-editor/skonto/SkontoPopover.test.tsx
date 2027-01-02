import { createRef, useState, type ReactElement, type Ref } from 'react';
import { fireEvent, render as renderRoh, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../ui/toast';
import type { SkontoWerte } from '../../../lib/skonto';
import type { SkontoZusage } from '../../../lib/skontoZusage';
import { SkontoPopover, type SkontoEingabe } from './SkontoPopover';

const ANKER = { top: 500, bottom: 520, left: 100, right: 200, width: 100, height: 20 } as DOMRect;
const WERTE: SkontoWerte = { prozent: 2, tage: 10 };
const render = (ui: ReactElement) => renderRoh(ui, { wrapper: ToastProvider });

interface AufbauProps {
    start: SkontoWerte | null;
    onAendern: (w: SkontoWerte | null | undefined) => void;
    onSchliessen?: () => void;
    ausgeschaltet?: boolean;
    zusage?: SkontoZusage | null;
    zurueckAuf?: SkontoWerte | null;
    eingabeRef?: Ref<SkontoEingabe>;
}

function Aufbau({ start, onAendern, onSchliessen = vi.fn(), ausgeschaltet = false, zusage = null, zurueckAuf = zusage, eingabeRef }: AufbauProps) {
    const [wert, setWert] = useState(start);
    return (
        <SkontoPopover
            anker={ANKER} dokumentTyp="RECHNUNG" zusage={zusage} zurueckAuf={zurueckAuf} skonto={wert} vorschlag={{ prozent: 3, tage: 8 }} ausgeschaltet={ausgeschaltet}
            rechnungsdatum="2027-01-02" brutto={1190} eingabeRef={eingabeRef}
            onAendern={w => { if (w !== undefined) setWert(w); onAendern(w); }} onSchliessen={onSchliessen}
        />
    );
}

const schalter = () => screen.getByRole('switch', { name: 'Skonto auf dieser Rechnung' });
const prozent = () => screen.getByLabelText('Skonto in Prozent');
const tage = () => screen.getByLabelText('Tage für Skonto');
const UNGUELTIG = /^Skonto nicht übernommen\./;

describe('SkontoPopover', () => {
    it('zeigt die Vorschau mit letztem Tag und Betrag und rechnet bei jeder Eingabe neu', async () => {
        const onAendern = vi.fn();
        render(<Aufbau start={WERTE} onAendern={onAendern} />);
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/bis 12\.01\.2027: 1\.166,20\s€/);
        await userEvent.clear(prozent());
        expect(screen.queryByTestId('skonto-vorschau')).not.toBeInTheDocument();
        expect(screen.getByRole('alert')).toHaveTextContent('Prozentsatz');
        await userEvent.type(prozent(), '3');
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/1\.154,30\s€/);
        // Das Dokument ändert sich erst, wenn die Eingabe fertig ist.
        expect(onAendern).not.toHaveBeenCalled();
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

    it('ausgeschaltet, ohne Zusage: bis zum Speichern geht es zurück auf den gespeicherten Stand', async () => {
        const onAendern = vi.fn();
        render(<Aufbau start={WERTE} onAendern={onAendern} ausgeschaltet zurueckAuf={WERTE} />);
        await userEvent.click(schalter());
        expect(schalter()).toBeEnabled();
        await userEvent.click(schalter());
        expect(onAendern).toHaveBeenLastCalledWith(WERTE);
        expect(prozent()).toBeDisabled();
    });

    describe('übernimmt nur fertige Eingaben', () => {
        const starte = (mehr: Partial<AufbauProps> = {}) => {
            const onAendern = vi.fn();
            const onSchliessen = vi.fn();
            const eingabeRef = createRef<SkontoEingabe>();
            render(<><Aufbau start={WERTE} onAendern={onAendern} onSchliessen={onSchliessen} eingabeRef={eingabeRef} {...mehr} /><button type="button">Daneben</button></>);
            return { onAendern, onSchliessen, eingabeRef };
        };
        const tippe = async (feld: HTMLElement, wert: string) => { await userEvent.clear(feld); await userEvent.type(feld, wert); };
        const gemeldet = (mock: ReturnType<typeof vi.fn>) => mock.mock.calls.map(([wert]) => wert as unknown).filter(wert => wert !== undefined);

        it.each([['Prozent', '100', prozent], ['Prozent', '35', prozent], ['Tage', '366', tage]] as const)('%s %s: kein Zwischenstand, beim Schließen kommt die Meldung', async (_feld, wert, feld) => {
            const { onAendern, onSchliessen } = starte();
            await tippe(feld(), wert);
            await userEvent.tab();
            expect(screen.getAllByRole('alert').length).toBeGreaterThan(0);
            await userEvent.click(screen.getByRole('button', { name: 'Schließen' }));
            expect(gemeldet(onAendern)).toEqual([]);
            expect(onSchliessen).toHaveBeenCalledTimes(1);
            expect(await screen.findByText(UNGUELTIG)).toHaveTextContent(/Es bleibt bei 2\s% in 10\sTagen\.$/);
        });

        it.each([
            ['Verlassen des Felds', () => userEvent.tab()],
            ['Enter', () => userEvent.keyboard('{Enter}')],
            ['Escape', () => userEvent.keyboard('{Escape}')],
            ['Klick daneben', () => userEvent.click(screen.getByRole('button', { name: 'Daneben' }))],
        ])('%s übernimmt den Wert', async (_wie, schliesseAb) => {
            const { onAendern } = starte();
            await tippe(prozent(), '15');
            expect(onAendern).not.toHaveBeenCalled();
            await schliesseAb();
            expect(new Set(gemeldet(onAendern).map(w => JSON.stringify(w)))).toEqual(new Set([JSON.stringify({ prozent: 15, tage: 10 })]));
            expect(screen.queryByText(UNGUELTIG)).not.toBeInTheDocument();
        });

        it('Klick daneben: die Meldung wartet, bis der Klick fertig ist, sonst läge sie über dem Knopf', async () => {
            const { onSchliessen } = starte();
            await tippe(prozent(), '100');
            const daneben = screen.getByRole('button', { name: 'Daneben' });
            fireEvent.mouseDown(daneben);
            expect(onSchliessen).toHaveBeenCalledTimes(1);
            expect(screen.queryByText(UNGUELTIG)).not.toBeInTheDocument();
            fireEvent.mouseUp(daneben);
            expect(screen.queryByText(UNGUELTIG)).not.toBeInTheDocument();
            expect(await screen.findByText(UNGUELTIG)).toBeInTheDocument();
        });

        it('ohne Eingabe meldet das Schließen nichts', async () => {
            const { onAendern } = starte();
            await userEvent.click(prozent());
            await userEvent.keyboard('{Escape}');
            expect(onAendern).not.toHaveBeenCalled();
        });

        it('vor dem Speichern: fertiger Wert wird übernommen, falscher nur gemeldet', async () => {
            const { onAendern, eingabeRef } = starte();
            await tippe(prozent(), '4');
            expect(eingabeRef.current!.abschliessen()).toBe(true);
            expect(onAendern).toHaveBeenLastCalledWith({ prozent: 4, tage: 10 });
            await tippe(prozent(), '40');
            expect(eingabeRef.current!.abschliessen()).toBe(false);
            expect(gemeldet(onAendern)).toEqual([{ prozent: 4, tage: 10 }]);
            expect(await screen.findByText(UNGUELTIG)).toHaveTextContent(/Es bleibt bei 4\s% in 10\sTagen\.$/);
        });
    });

    it('zieht nach, wenn Rückgängig den Wert von außen ändert', () => {
        const rest = { anker: ANKER, dokumentTyp: 'RECHNUNG', zusage: null, zurueckAuf: null, vorschlag: null, ausgeschaltet: false, rechnungsdatum: '2027-01-02', brutto: null, onAendern: vi.fn(), onSchliessen: vi.fn() };
        const { rerender } = render(<SkontoPopover {...rest} skonto={WERTE} />);
        rerender(<SkontoPopover {...rest} skonto={{ prozent: 5, tage: 7 }} />);
        expect(prozent()).toHaveValue('5');
        // Ohne bekannte Umsatzsteuer gibt es keinen Betrag, nur den Tag.
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/bis 09\.01\.2027$/);
    });

    it('Angebot: eigene Beschriftung, kein Datum, und was schon zugesagt ist', () => {
        const zusage = { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', prozent: 2, tage: 10 };
        render(<SkontoPopover
            anker={ANKER} dokumentTyp="AUFTRAGSBESTAETIGUNG" zusage={zusage} zurueckAuf={zusage} skonto={WERTE} vorschlag={null} ausgeschaltet={false}
            rechnungsdatum="2027-01-02" brutto={1190} onAendern={vi.fn()} onSchliessen={vi.fn()}
        />);
        expect(screen.getByRole('switch', { name: 'Skonto auf dieser Auftragsbestätigung' })).toBeInTheDocument();
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/^2\s% bei Zahlung in 10\sTagen ab Rechnungsdatum$/);
        expect(screen.getByText(/^Zugesagt im Angebot AN-2027-001/)).toBeInTheDocument();
    });
});
