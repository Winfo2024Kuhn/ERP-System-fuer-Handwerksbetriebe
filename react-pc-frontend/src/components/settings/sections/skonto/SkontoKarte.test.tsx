import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { SkontoVorgabe } from '../../../../lib/skonto';
import { ConfirmProvider } from '../../../ui/confirm-dialog';
import { ToastProvider } from '../../../ui/toast';
import { MitEinstellung } from '../../testHilfen';
import { formularAus } from './skontoFormular';
import { SkontoKarte } from './SkontoKarte';

const gespeichert: unknown[] = [];

function zeige(vorgabe: SkontoVorgabe, antwort?: () => Response) {
    gespeichert.length = 0;
    vi.stubGlobal('fetch', vi.fn(async (_url: string, init?: RequestInit) => {
        const body: unknown = JSON.parse(String(init?.body));
        gespeichert.push(body);
        return antwort?.() ?? Response.json(body);
    }));
    render(
        <ToastProvider><ConfirmProvider>
            <MitEinstellung lade={() => Promise.resolve(formularAus(vorgabe))}>{stand => <SkontoKarte stand={stand} />}</MitEinstellung>
        </ConfirmProvider></ToastProvider>,
    );
}

const speichern = () => screen.getByRole('button', { name: 'Speichern' });
afterEach(() => vi.unstubAllGlobals());

describe('SkontoKarte', () => {
    it('zeigt ausgeschaltet keine Felder', async () => {
        zeige({ modus: 'AUS', prozent: null, tage: null });
        expect(await screen.findByRole('radio', { name: /Kein Skonto/ })).toBeChecked();
        expect(screen.queryByLabelText('Skonto in Prozent')).not.toBeInTheDocument();
        expect(screen.queryByRole('switch')).not.toBeInTheDocument();
        expect(speichern()).toBeDisabled();
    });

    it('verlangt bei „Für alle Kunden gleich“ beide Werte und speichert sie', async () => {
        zeige({ modus: 'AUS', prozent: null, tage: null });
        fireEvent.click(await screen.findByRole('radio', { name: /Für alle Kunden gleich/ }));
        expect(speichern()).toBeDisabled();
        expect(screen.getByText(/Trag Prozent und Tage ein\./)).toBeInTheDocument();
        fireEvent.change(screen.getByLabelText('Skonto in Prozent'), { target: { value: '2,5' } });
        fireEvent.change(screen.getByLabelText('Tage für Skonto'), { target: { value: '10' } });
        fireEvent.click(speichern());
        expect(await screen.findByText('Skonto gespeichert.')).toBeInTheDocument();
        expect(gespeichert).toEqual([{ modus: 'FUER_ALLE', prozent: 2.5, tage: 10 }]);
        expect(speichern()).toBeDisabled();
    });

    it.each([['100', '10'], ['35', '10'], ['2', '366']])('sperrt %s %% und %s Tage, statt einen Teil der Eingabe zu speichern', async (prozent, tage) => {
        zeige({ modus: 'FUER_ALLE', prozent: 2, tage: 10 });
        const tippe = async (name: string, wert: string) => {
            const feld = await screen.findByLabelText(name);
            await userEvent.clear(feld);
            await userEvent.type(feld, wert);
            await userEvent.tab();
        };
        await tippe('Tage für Skonto', tage);
        await tippe('Skonto in Prozent', prozent);
        expect(screen.getByRole('alert')).toBeInTheDocument();
        expect(speichern()).toBeDisabled();
    });

    it('hat bei „Je Kunde einstellbar“ eine Vorgabe zum An- und Ausschalten', async () => {
        zeige({ modus: 'JE_KUNDE', prozent: 2, tage: 10 });
        const schalter = await screen.findByRole('switch', { name: 'Skonto für alle, die nichts Eigenes haben' });
        expect(schalter).toBeChecked();
        fireEvent.click(schalter);
        expect(screen.queryByLabelText('Skonto in Prozent')).not.toBeInTheDocument();
        fireEvent.click(speichern());
        await screen.findByText('Skonto gespeichert.');
        expect(gespeichert).toEqual([{ modus: 'JE_KUNDE', prozent: null, tage: null }]);
    });

    it('zeigt den Fehler am Feld und behält die Eingabe, wenn der Server ablehnt', async () => {
        zeige({ modus: 'FUER_ALLE', prozent: 2, tage: 10 }, () => Response.json({ message: 'Nur ein Admin darf das.' }, { status: 403 }));
        const prozent = await screen.findByLabelText('Skonto in Prozent');
        fireEvent.change(prozent, { target: { value: '25' } });
        expect(screen.getByText('Trag einen Prozentsatz über 0 bis 20 ein, z. B. 2 oder 2,5.')).toBeInTheDocument();
        expect(speichern()).toBeDisabled();
        fireEvent.change(prozent, { target: { value: '3' } });
        fireEvent.click(speichern());
        expect(await screen.findByText('Nur ein Admin darf das.')).toBeInTheDocument();
        expect(prozent).toHaveValue('3');
    });
});
