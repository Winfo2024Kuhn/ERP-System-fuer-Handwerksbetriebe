import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { FassungsVergleich } from './FassungsVergleich';
import type { SpeicherErgebnis } from '../useKartenSperre';
import { mitFassung } from './vorschlaege.testdaten';

vi.mock('../../../components/ui/PdfCanvasViewer', () => ({
    PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div>,
}));

const frage = mitFassung.fassungsVorschlaege![0];
const zeige = (entscheiden = vi.fn(async (): Promise<SpeicherErgebnis> => 'ok'), extra: Partial<typeof frage> = {}) => {
    const onClose = vi.fn();
    render(<FassungsVergleich lieferantName="Muster Stahl GmbH" frage={{ ...frage, ...extra }} entscheiden={entscheiden} onClose={onClose} />);
    return { entscheiden, onClose };
};
const knopf = (name: string) => screen.getByRole('button', { name });

describe('FassungsVergleich', () => {
    it('zeigt links die neue, rechts die alte AB und dazwischen Unterschiede und Gründe', () => {
        zeige();
        expect(within(screen.getByRole('region', { name: 'Neue AB' })).getByTestId('pdf')).toHaveTextContent('/pdf/2');
        expect(within(screen.getByRole('region', { name: 'Alte AB' })).getByTestId('pdf')).toHaveTextContent('/pdf/1');
        // Die Richtung zählt: Die neue AB ist günstiger, nicht die alte
        const unterschiede = within(screen.getByRole('list', { name: 'AB 1201 gegenüber AB 1184' })).getAllByRole('listitem');
        expect(unterschiede.map(e => e.textContent)).toEqual(['gleiche Artikel', '2 % günstiger']);
        expect(within(screen.getByRole('list', { name: 'Darum fragt das Programm' })).getByRole('listitem')).toHaveTextContent('Gleiche Bestellnummer 4711');
        expect(screen.getByText('AB 1201 ist vermutlich die neue Version von AB 1184.')).toBeInTheDocument();
    });

    it('ohne Angaben bleibt keine leere Liste stehen', () => {
        zeige(undefined, { unterschiede: [], gruende: [] });
        expect(screen.queryByRole('list')).toBeNull();
        expect(screen.getByText('Dazu hat das Programm keine Angaben. Vergleich die beiden Belege.')).toBeInTheDocument();
    });

    it.each([['Ja, neue Version', 'NEUE_VERSION'], ['Nein, beide gelten', 'BEIDE_GELTEN']])('„%s“ schickt die Antwort und schließt', async (name, entscheidung) => {
        const { entscheiden, onClose } = zeige();
        await userEvent.click(knopf(name));
        expect(entscheiden).toHaveBeenCalledWith(entscheidung);
        await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    });

    it('hat sich die Frage inzwischen erledigt, schließt das Fenster', async () => {
        const { onClose } = zeige(vi.fn(async (): Promise<SpeicherErgebnis> => 'ueberholt'));
        await userEvent.click(knopf('Ja, neue Version'));
        await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    });

    it('beim Speichern gesperrt, danach bei einem Fehler wieder bedienbar und noch offen', async () => {
        let fertig: (ergebnis: SpeicherErgebnis) => void = () => {};
        const { onClose } = zeige(vi.fn(() => new Promise<SpeicherErgebnis>(r => { fertig = r; })));
        await userEvent.click(knopf('Ja, neue Version'));
        const knoepfe = ['Ja, neue Version', 'Nein, beide gelten', 'Schließen'].map(knopf);
        knoepfe.forEach(k => expect(k).toBeDisabled());
        await userEvent.keyboard('{Escape}');
        await userEvent.click(knopf('Fenster schließen'));
        fertig('fehler');
        await waitFor(() => knoepfe.forEach(k => expect(k).toBeEnabled()));
        expect(onClose).not.toHaveBeenCalled();
        await userEvent.click(knopf('Schließen'));
        expect(onClose).toHaveBeenCalledOnce();
    });
});
