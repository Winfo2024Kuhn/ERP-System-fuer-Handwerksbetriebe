/** Ansicht „Frühere Stände“ einer Datei, mit echten Toasts und Rückfragen. DSGVO: nur Dummy-Daten. */
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ProjektDokument } from '../../../types';
import { ConfirmProvider } from '../../ui/confirm-dialog';
import { ToastProvider } from '../../ui/toast';
import type { DateiStaende } from './dateiStaende';
import { DateiStaendePanel } from './DateiStaendePanel';

const MB = 1024 * 1024;
const DOK = { id: 3, originalDateiname: 'Tor.sza', url: '/api/dokumente/abc.sza', dokumentGruppe: 'PLANUNGSDOKUMENTE' } as ProjektDokument;
const AUS: DateiStaende = { aktiv: false, maxStaende: 5, dateigroesse: 4 * MB, zusatzSpeicherMax: 20 * MB, belegterSpeicher: 0, staende: [] };
const AN: DateiStaende = {
    ...AUS, aktiv: true, belegterSpeicher: 7 * MB, staende: [
        { id: 12, gespeichertAm: '2026-12-29T14:30:00', dateigroesse: 4 * MB, aktuell: true, anlass: 'GEAENDERT' },
        { id: 11, gespeichertAm: '2026-12-28T09:05:00', dateigroesse: 3 * MB, aktuell: false, anlass: 'EINGESCHALTET' },
    ],
};

const antwort = (daten: unknown, status = 200) => new Response(JSON.stringify(daten), { status });
let fetchMock: ReturnType<typeof vi.fn>;
const onAktiv = vi.fn();
const onSchliessen = vi.fn();

function zeige() {
    render(<ToastProvider><ConfirmProvider>
        <DateiStaendePanel doc={DOK} dateiname="abc.sza" onAktiv={onAktiv} onSchliessen={onSchliessen} />
    </ConfirmProvider></ToastProvider>);
    return screen.getByRole('dialog', { name: 'Frühere Stände' });
}

beforeEach(() => {
    vi.clearAllMocks();
    fetchMock = vi.fn(async () => antwort(AN));
    vi.stubGlobal('fetch', fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe('DateiStaendePanel', () => {
    it('ausgeschaltet: erklärt, nennt den Speicher und schaltet mit einem Knopf ein', async () => {
        fetchMock.mockImplementationOnce(async () => antwort(AUS));
        const panel = zeige();
        expect(within(panel).getByRole('status')).toHaveTextContent('Stände werden geladen');
        expect(await within(panel).findByText(/jetzt 4,0 MB, mit Ständen bis zu 20,0 MB mehr/)).toBeInTheDocument();
        expect(panel).toHaveTextContent('Tor.sza');
        expect(within(panel).queryByRole('button', { name: 'Keine Stände mehr aufheben' })).toBeNull();

        fireEvent.click(within(panel).getByRole('button', { name: 'Stände aufheben' }));
        expect(within(panel).getByRole('button', { name: 'Wird eingeschaltet …' })).toBeDisabled();
        // Solange gespeichert wird, bleibt die Ansicht offen.
        fireEvent.keyDown(document, { key: 'Escape' });
        expect(onSchliessen).not.toHaveBeenCalled();
        expect(await within(panel).findAllByRole('listitem')).toHaveLength(2);
        fireEvent.keyDown(document, { key: 'Escape' });
        expect(onSchliessen).toHaveBeenCalled();
    });

    it('eingeschaltet: Liste mit Zeit, Größe, Anlass, „Aktuell“ und belegtem Speicher', async () => {
        const panel = zeige();
        const [neu, alt] = await within(panel).findAllByRole('listitem');
        expect(neu).toHaveTextContent('29.12.2026, 14:30 Uhr');
        expect(neu).toHaveTextContent('Aktuell');
        expect(neu).toHaveTextContent('Datei geändert');
        expect(neu).toHaveTextContent('4,0 MB');
        expect(within(neu).queryByRole('button', { name: /wiederherstellen/ })).toBeNull();
        expect(within(neu).getByRole('button', { name: 'Stand vom 29.12.2026, 14:30 Uhr herunterladen' })).toBeEnabled();
        expect(alt).toHaveTextContent('Erster Stand beim Einschalten');
        expect(alt).not.toHaveTextContent('Aktuell');
        expect(within(alt).getByRole('button', { name: 'Stand vom 28.12.2026, 09:05 Uhr wiederherstellen' })).toBeEnabled();
        expect(panel).toHaveTextContent('Belegter Speicher: 7,0 MB');
        expect(onAktiv).toHaveBeenCalledWith(3, true);
    });

    it('sagt, dass der neue Stand noch kommt, wenn die Datei seit dem letzten Stand neu gespeichert wurde', async () => {
        fetchMock.mockImplementationOnce(async () => antwort({ ...AN, staende: AN.staende.map(s => ({ ...s, aktuell: false })) }));
        const panel = zeige();
        expect(await within(panel).findByText(/seit dem letzten Stand neu gespeichert\. .* nicht mehr neu gespeichert wurde\./)).toBeInTheDocument();
    });

    it.each([
        ['KEIN_PLATZ', /zu wenig Speicherplatz frei/],
        ['NICHT_LESBAR', /Datei ließ sich nicht lesen/],
    ])('warnt ganz oben, wenn der letzte Stand nicht gespeichert wurde (%s)', async (letzterFehler, text) => {
        fetchMock.mockImplementationOnce(async () => antwort({ ...AN, letzterFehler, staende: AN.staende.map(s => ({ ...s, aktuell: false })) }));
        const panel = zeige();
        const warnung = await within(panel).findByText(text);
        const speicher = within(panel).getByText(/Belegter Speicher/);
        expect(warnung.compareDocumentPosition(speicher) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(within(panel).getAllByRole('listitem')).toHaveLength(2);
        // „Der neue Stand kommt dazu“ wäre daneben ein leeres Versprechen.
        expect(panel).not.toHaveTextContent('kommt ein neuer Stand dazu');
    });

    it.each([null, 'NEU_VOM_SERVER'])('zeigt ohne bekannten Fehler (%s) nur die Liste', async letzterFehler => {
        fetchMock.mockImplementationOnce(async () => antwort({ ...AN, letzterFehler }));
        const panel = zeige();
        expect(await within(panel).findAllByRole('listitem')).toHaveLength(2);
        expect(panel).not.toHaveTextContent('konnte nicht gespeichert werden');
    });

    it('fehlt die Datei im Ordner, ist Einschalten und Wiederherstellen gesperrt, mit Grund', async () => {
        fetchMock.mockImplementationOnce(async () => antwort({ ...AUS, dateigroesse: null, zusatzSpeicherMax: null }));
        const panel = zeige();
        expect(await within(panel).findByText(/liegt nicht mehr im Ordner/)).toBeInTheDocument();
        expect(within(panel).getByRole('button', { name: 'Stände aufheben' })).toBeDisabled();
        expect(panel).not.toHaveTextContent('NaN');
    });

    it('fehlt die Datei bei eingeschalteten Ständen, geht nur noch Herunterladen', async () => {
        fetchMock.mockImplementationOnce(async () => antwort({ ...AN, dateigroesse: null, zusatzSpeicherMax: null, staende: [{ ...AN.staende[1] }] }));
        const panel = zeige();
        expect(await within(panel).findByText(/liegt nicht mehr im Ordner/)).toBeInTheDocument();
        expect(within(panel).getByRole('button', { name: /wiederherstellen/ })).toBeDisabled();
        expect(within(panel).getByRole('button', { name: /herunterladen/ })).toBeEnabled();
    });

    it('Ladefehler zeigt „Erneut versuchen“', async () => {
        fetchMock.mockImplementationOnce(async () => antwort({ message: 'Datei nicht gefunden.' }, 404));
        const panel = zeige();
        fireEvent.click(await within(panel).findByRole('button', { name: 'Erneut versuchen' }));
        expect(await within(panel).findAllByRole('listitem')).toHaveLength(2);
    });

    it('Wiederherstellen fragt mit Fokus auf „Abbrechen“ nach und zeigt die Meldung des Servers', async () => {
        const panel = zeige();
        fireEvent.click(await within(panel).findByRole('button', { name: /09:05 Uhr wiederherstellen/ }));
        const frage = screen.getByRole('dialog', { name: 'Stand wiederherstellen?' });
        expect(within(frage).getByRole('button', { name: 'Abbrechen' })).toHaveFocus();
        fetchMock.mockImplementationOnce(async () => antwort({ message: 'Die Datei ist noch in Excel geöffnet.' }, 409));
        fireEvent.click(within(frage).getByRole('button', { name: 'Wiederherstellen' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('Die Datei ist noch in Excel geöffnet.');
        await waitFor(() => expect(within(panel).getByRole('button', { name: /09:05 Uhr wiederherstellen/ })).toBeEnabled());
    });

    it('Ausschalten löscht erst nach Rückfrage', async () => {
        const panel = zeige();
        fireEvent.click(await within(panel).findByRole('button', { name: 'Keine Stände mehr aufheben' }));
        const frage = screen.getByRole('dialog', { name: 'Keine Stände mehr aufheben?' });
        expect(frage).toHaveTextContent('Das geht nicht rückgängig');
        fetchMock.mockImplementationOnce(async () => antwort(AUS));
        fireEvent.click(within(frage).getByRole('button', { name: 'Stände löschen' }));
        expect(await within(panel).findByRole('button', { name: 'Stände aufheben' })).toBeEnabled();
        expect(onAktiv).toHaveBeenLastCalledWith(3, false);
    });

    it('erklärt über den Info-Knopf am Titel, was im Hintergrund passiert', async () => {
        const panel = zeige();
        await within(panel).findAllByRole('listitem');
        fireEvent.click(within(panel).getByRole('button', { name: 'Mehr zu: Frühere Stände' }));
        expect(screen.getByText(/rund 10 Minuten nicht mehr neu gespeichert worden/)).toBeInTheDocument();
        expect(screen.getByText(/immer die fünf letzten Stände, der aktuelle zählt mit/)).toBeInTheDocument();
    });
});
