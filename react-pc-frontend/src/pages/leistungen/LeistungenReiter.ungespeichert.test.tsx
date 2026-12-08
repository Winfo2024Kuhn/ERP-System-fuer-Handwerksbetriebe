import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { LeistungenReiter, type LeistungenReiterProps } from './LeistungenReiter';
import { baueBaum } from './ordnerLogik';
import type { Leistung, Ordner } from './typen';

/**
 * „Nicht gespeichert“ darf nur bei echten Änderungen erscheinen. Der Editor formt
 * gespeichertes HTML um (Klartext → `<p>…</p>`); das allein ist keine Änderung –
 * sonst fragte die Seite beim Wechseln „Änderungen verwerfen?“, obwohl nichts bearbeitet wurde.
 */
const ordner: Ordner = {
    id: 2, name: 'Sonstiges', parentId: null, bildUrl: null, beschreibung: '', einheit: 'KILOGRAMM',
    einheitAnzeige: 'Kilogramm', projektAnzahl: 0,
};
const baum = baueBaum([ordner]);
// Beschreibungen absichtlich so, wie sie aus Altbestand oder Server kommen: nicht im Tiptap-Format.
const LEISTUNGEN: Leistung[] = [
    { id: 10, name: 'Fahrtkostenpauschale', beschreibung: 'Anfahrt mit Transporter', preis: 0, einheit: 'KILOGRAMM', ordnerId: 2 },
    { id: 11, name: 'Schlüsseldienst', beschreibung: '<p>Öffnung <b>ohne</b> Schaden</p>', preis: 89.5, einheit: 'STUECK', ordnerId: 2 },
];

function zeige(teil: Partial<LeistungenReiterProps> = {}) {
    const onUngespeichert = vi.fn();
    const props: LeistungenReiterProps = {
        ordner, baum, leistungen: LEISTUNGEN, suchtext: '', onSucheLeeren: vi.fn(), oeffnen: null,
        onSpeichern: vi.fn(async (l) => ({ ...l, id: l.id ?? 99 } as Leistung)), onLoeschen: vi.fn(), onVerschieben: vi.fn(),
        onZiehenStart: vi.fn(), onZiehenEnde: vi.fn(), onUngespeichert, ...teil,
    };
    render(<ToastProvider><LeistungenReiter {...props} /></ToastProvider>);
    return { props, onUngespeichert };
}
const formular = () => screen.getByRole('region', { name: 'Leistung bearbeiten' });
const oeffne = (name: RegExp) => userEvent.click(screen.getByRole('button', { name }));

describe('LeistungenReiter – „Nicht gespeichert“ nur bei echten Änderungen', () => {
    it('meldet nichts, wenn Leistungen nur geöffnet und gewechselt werden', async () => {
        const { onUngespeichert } = zeige();
        await oeffne(/^Fahrtkostenpauschale/);
        await waitFor(() => expect(within(formular()).getByText('Anfahrt mit Transporter')).toBeInTheDocument());
        await oeffne(/^Schlüsseldienst/);
        await waitFor(() => expect(within(formular()).getByLabelText('Name *')).toHaveValue('Schlüsseldienst'));
        await oeffne(/^Fahrtkostenpauschale/);
        await waitFor(() => expect(within(formular()).getByLabelText('Name *')).toHaveValue('Fahrtkostenpauschale'));

        expect(onUngespeichert).not.toHaveBeenCalledWith(true);
        expect(within(formular()).queryByText('Nicht gespeichert')).not.toBeInTheDocument();
        expect(within(formular()).getByRole('button', { name: /Schließen/ })).toBeInTheDocument();
    });

    it('meldet nach dem Speichern nichts mehr, auch wenn der Server das HTML anders zurückgibt', async () => {
        const onSpeichern = vi.fn(async (l: Omit<Leistung, 'id'> & { id?: number }) => ({
            ...l, id: l.id ?? 99, beschreibung: 'Anfahrt mit Transporter und Werkzeug',
        } as Leistung));
        const { onUngespeichert } = zeige({ onSpeichern });
        await oeffne(/^Fahrtkostenpauschale/);
        await userEvent.type(within(formular()).getByLabelText('Name *'), ' Nahbereich');
        expect(onUngespeichert).toHaveBeenLastCalledWith(true);

        await userEvent.click(within(formular()).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(within(formular()).getByText('Anfahrt mit Transporter und Werkzeug')).toBeInTheDocument());
        await waitFor(() => expect(onUngespeichert).toHaveBeenLastCalledWith(false));
        expect(within(formular()).queryByText('Nicht gespeichert')).not.toBeInTheDocument();
    });

    it('meldet echte Änderungen an Preis und Beschreibung', async () => {
        const { onUngespeichert } = zeige();
        await oeffne(/^Fahrtkostenpauschale/);
        const preis = within(formular()).getByLabelText('Preis in € *');
        await userEvent.clear(preis);
        await userEvent.type(preis, '12');
        expect(onUngespeichert).toHaveBeenLastCalledWith(true);
        await userEvent.clear(preis);
        await userEvent.type(preis, '0');
        await waitFor(() => expect(onUngespeichert).toHaveBeenLastCalledWith(false));

        const editor = formular().querySelector('.tiptap-editor-content') as HTMLElement;
        await userEvent.click(editor);
        await userEvent.keyboard(' und Rückfahrt');
        await waitFor(() => expect(onUngespeichert).toHaveBeenLastCalledWith(true));
        expect(within(formular()).getByText('Nicht gespeichert')).toBeInTheDocument();
    });
});
