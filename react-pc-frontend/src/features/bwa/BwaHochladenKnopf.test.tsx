import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { BwaHochladenKnopf } from './BwaHochladenKnopf';
import { testBwa } from './bwaTestdaten';

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

const pdf = () => new File(['%PDF-1.4'], 'SuSa.pdf', { type: 'application/pdf' });

function zeichne() {
    const onHochgeladen = vi.fn();
    render(<ToastProvider><BwaHochladenKnopf onHochgeladen={onHochgeladen} /></ToastProvider>);
    return { onHochgeladen, eingabe: screen.getByLabelText('PDF-Datei der BWA auswählen') };
}

afterEach(() => vi.unstubAllGlobals());

describe('BwaHochladenKnopf', () => {
    it('lehnt Dateien ohne .pdf ab, ohne etwas zu senden', async () => {
        const fetchMock = vi.fn();
        vi.stubGlobal('fetch', fetchMock);
        const { eingabe } = zeichne();
        await userEvent.upload(eingabe, new File(['x'], 'bwa.xlsx', { type: 'application/vnd.ms-excel' }), { applyAccept: false });
        expect(await screen.findByText('Bitte eine PDF-Datei hochladen.')).toBeVisible();
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('lädt hoch, meldet die Zahl der gelesenen Zeilen und gibt die BWA weiter', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort(testBwa(), 201)));
        const { eingabe, onHochgeladen } = zeichne();
        await userEvent.upload(eingabe, pdf());
        expect(await screen.findByText('BWA September 2026 hochgeladen, 2 Kostenzeilen gelesen.')).toBeVisible();
        expect(onHochgeladen).toHaveBeenCalledWith(testBwa());
    });

    it('warnt, wenn die Datei nicht gelesen werden konnte', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort(testBwa({ leseStatus: 'NICHT_GELESEN', anzahlZeilen: 0, positionen: [] }), 201)));
        const { eingabe } = zeichne();
        await userEvent.upload(eingabe, pdf());
        expect(await screen.findByText('BWA September 2026 hochgeladen, aber nicht lesbar. Bitte die Kostenzeilen von Hand eintragen.')).toBeVisible();
    });

    it('fragt nach Monat und Jahr, wenn der Server sie nicht erkennt, und sendet erneut', async () => {
        const fetchMock = vi.fn()
            .mockResolvedValueOnce(antwort({ status: 422, message: 'Monat und Jahr ließen sich nicht erkennen. Bitte von Hand angeben.' }, 422))
            .mockResolvedValueOnce(antwort(testBwa({ monat: 3 }), 201));
        vi.stubGlobal('fetch', fetchMock);
        const { eingabe, onHochgeladen } = zeichne();
        await userEvent.upload(eingabe, pdf());
        const dialog = await screen.findByRole('dialog', { name: 'Für welchen Monat ist die BWA?' });
        await userEvent.click(within(dialog).getByRole('combobox', { name: 'Monat' }));
        await userEvent.click(screen.getByRole('option', { name: 'März' }));
        await userEvent.click(within(dialog).getByRole('button', { name: 'Hochladen' }));
        await waitFor(() => expect(onHochgeladen).toHaveBeenCalled());
        const body = fetchMock.mock.calls[1][1].body as FormData;
        expect(body.get('monat')).toBe('3');
        expect(body.get('jahr')).toBe(String(new Date().getFullYear()));
    });
});
