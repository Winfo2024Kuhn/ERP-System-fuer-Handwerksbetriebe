import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { OrdnerReiter } from './OrdnerReiter';
import type { Ordner } from './typen';

/** Mit echtem Editor: seine Umformung des gespeicherten HTML ist keine Änderung des Nutzers. */
const SONSTIGES: Ordner = {
    id: 2, name: 'Sonstiges', parentId: null, bildUrl: null, beschreibung: 'Kleinaufträge und Pauschalen',
    einheit: 'KILOGRAMM', einheitAnzeige: 'Kilogramm', projektAnzahl: 0,
};

function zeige(ordner = SONSTIGES) {
    const onUngespeichert = vi.fn();
    const onSpeichern = vi.fn().mockResolvedValue(undefined);
    const ansicht = render(<ToastProvider><OrdnerReiter ordner={ordner} onSpeichern={onSpeichern} onUngespeichert={onUngespeichert} /></ToastProvider>);
    const neuerOrdner = (o: Ordner) => ansicht.rerender(
        <ToastProvider><OrdnerReiter ordner={o} onSpeichern={onSpeichern} onUngespeichert={onUngespeichert} /></ToastProvider>,
    );
    return { onUngespeichert, neuerOrdner };
}
const tippeInBeschreibung = async (text: string) => {
    await userEvent.click(document.querySelector('.tiptap-editor-content') as HTMLElement);
    await userEvent.keyboard(text);
};

describe('OrdnerReiter – „Nicht gespeichert“ nur bei echten Änderungen', () => {
    it('ist nach dem Öffnen und nach „Abbrechen“ wieder gespeichert', async () => {
        const { onUngespeichert } = zeige();
        expect(screen.getByText('Alles gespeichert')).toBeInTheDocument();

        await tippeInBeschreibung(' im Umkreis');
        await waitFor(() => expect(onUngespeichert).toHaveBeenLastCalledWith(true));

        await userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.getByText('Alles gespeichert')).toBeInTheDocument());
        expect(onUngespeichert).toHaveBeenLastCalledWith(false);
    });

    it('bleibt gespeichert, wenn der Server den Ordner nach dem Speichern anders zurückgibt', async () => {
        const { onUngespeichert, neuerOrdner } = zeige();
        await tippeInBeschreibung(' im Umkreis');
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onUngespeichert).toHaveBeenLastCalledWith(false));

        neuerOrdner({ ...SONSTIGES, beschreibung: 'Kleinaufträge und Pauschalen im Umkreis' });
        await waitFor(() => expect(screen.getByText('Kleinaufträge und Pauschalen im Umkreis')).toBeInTheDocument());
        expect(screen.getByText('Alles gespeichert')).toBeInTheDocument();
        expect(onUngespeichert).toHaveBeenLastCalledWith(false);
    });
});
