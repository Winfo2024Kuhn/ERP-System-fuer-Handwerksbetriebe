import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { BelegAnhang } from '../../types';
import { json, stubbeKasse, zeige } from '../kasse/kasseTestdaten';
import { BelegAnhaenge } from './BelegAnhaenge';

const anhang = (id: number): BelegAnhang => ({ id, dateiname: `quittung-${id}.png`, mimeType: 'image/png', hochgeladenAm: '2026-12-10T10:00:00' }) as BelegAnhang;

function oeffne(anzahl: number, antwort: unknown) {
    const anfragen = stubbeKasse((a) => a.pfad.endsWith('/anhaenge') ? antwort : undefined);
    const onAngehaengt = vi.fn();
    zeige(<BelegAnhaenge belegId={3} anhaenge={[...Array(anzahl)].map((_, i) => anhang(i + 1))} onAngehaengt={onAngehaengt} />);
    return { anfragen, onAngehaengt };
}
const waehle = () => fireEvent.change(screen.getByLabelText('Foto oder PDF anhängen', { selector: 'input' }), { target: { files: [new File(['x'], 'foto.png', { type: 'image/png' })] } });
const knopf = () => screen.getByRole('button', { name: 'Foto oder PDF anhängen' });

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Dateien an einer Buchung', () => {
    it('hängt eine Datei an und meldet sie weiter', async () => {
        const { anfragen, onAngehaengt } = oeffne(0, anhang(1));
        waehle();
        await waitFor(() => expect(onAngehaengt).toHaveBeenCalledWith(anhang(1)));
        expect(anfragen[0].form?.get('datei')).toBeInstanceOf(File);
        expect(await screen.findByText('Datei an die Buchung gehängt.')).toBeVisible();
    });

    it('zeigt den Grund des Servers und lässt es noch einmal versuchen', async () => {
        const { onAngehaengt } = oeffne(0, json({ message: 'Die Datei ist zu groß.' }, 400));
        waehle();
        expect(await screen.findByText('Die Datei ist zu groß.')).toBeVisible();
        expect(onAngehaengt).not.toHaveBeenCalled();
        await waitFor(() => expect(knopf()).toBeEnabled());
    });

    it('sperrt ab zehn Dateien und sagt warum', () => {
        oeffne(9, undefined);
        expect(knopf()).toBeEnabled();
        cleanup();
        oeffne(10, undefined);
        expect(knopf()).toBeDisabled();
        expect(screen.getByText('Mehr als 10 Dateien gehen nicht an eine Buchung.')).toBeVisible();
    });
});
