import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { klar, stubbeKasse, zeige } from '../kasseTestdaten';
import type { BewegungsArt } from './bewegungen';
import { GeldbewegungDialog } from './GeldbewegungDialog';

const PFAD = '/api/buchhaltung/kassenbuch/buchungen';

function oeffne(art: BewegungsArt, betrag?: number) {
    const anfragen = stubbeKasse((a) => a.pfad === PFAD ? { id: 9 } : undefined);
    const onGebucht = vi.fn();
    zeige(<GeldbewegungDialog art={art} betrag={betrag} onClose={vi.fn()} onGebucht={onGebucht} />);
    return { onGebucht, gebucht: () => anfragen.filter((a) => a.pfad === PFAD) };
}
const speichern = () => screen.getByRole('button', { name: 'Speichern' });
const tippe = (value: string) => fireEvent.change(screen.getByLabelText('Betrag'), { target: { value } });

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Bargeld bewegen', () => {
    it('sperrt bei zu wenig Bargeld, sagt wie viel fehlt, und rechnet beim Tippen mit', async () => {
        const { onGebucht, gebucht } = oeffne('ZUR_BANK_GEBRACHT');
        tippe('350');
        expect(await screen.findByText((text) => /fehlen 50,00 €/.test(klar(text)))).toBeVisible();
        expect(speichern()).toBeDisabled();
        tippe('100');
        await waitFor(() => expect(speichern()).toBeEnabled());
        expect(screen.getByText((text) => klar(text) === '200,00 €')).toBeVisible();
        fireEvent.click(speichern());
        await waitFor(() => expect(onGebucht).toHaveBeenCalled());
        expect(gebucht()[0].inhalt).toMatchObject({ art: 'ZUR_BANK_GEBRACHT', betragBrutto: 100 });
    });

    it('nimmt kein Datum in der Zukunft', async () => {
        oeffne('ZUR_BANK_GEBRACHT');
        const vorher = screen.getByLabelText('Wann?').textContent;
        fireEvent.click(screen.getByLabelText('Wann?'));
        const feld = screen.getByPlaceholderText(/TT\.MM\.JJJJ/);
        fireEvent.change(feld, { target: { value: '31.12.2099' } });
        fireEvent.keyDown(feld, { key: 'Enter' });
        expect(screen.getByText(/außerhalb des erlaubten Zeitraums/)).toBeVisible();
        expect(screen.getByLabelText('Wann?')).toHaveTextContent(vorher!);
    });

    it('belegt den fehlenden Betrag vor', async () => {
        oeffne('EIGENES_GELD_EINGELEGT', 30);
        expect(screen.getByLabelText('Betrag')).toHaveValue('30');
        await waitFor(() => expect(screen.getByText((text) => klar(text) === '330,00 €')).toBeVisible());
        expect(speichern()).toBeEnabled();
    });
});
