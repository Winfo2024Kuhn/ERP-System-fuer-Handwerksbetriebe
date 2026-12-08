import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { MitarbeiterReiter } from './MitarbeiterReiter';
import { MitarbeiterSeitenInfo } from './MitarbeiterSeitenInfo';
import type { Mitarbeiter } from './mitarbeiterTypen';

// Lohndaten (Lohn in „Konditionen“, Reiter „Lohnabrechnungen“ und „Stundenlohn-Verlauf“)
// sieht nur ein Admin; Lohnabrechnungen zusätzlich der Geschäftsführer (darfLohnSehen).

const MAX: Mitarbeiter = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', strasse: null, plz: null, ort: null, email: null, telefon: null, festnetz: null,
    qualifikation: null, stundenlohn: 25, geburtstag: null, eintrittsdatum: null, aktiv: true, abteilungIds: [], abteilungNames: null,
    hatAnmeldeCode: false, jahresUrlaub: 30, keineVerkaufbarenStunden: true,
};

const anfragen: string[] = [];
beforeEach(() => {
    anfragen.length = 0;
    global.fetch = vi.fn((url: string) => {
        anfragen.push(url);
        return Promise.resolve({ ok: true, json: () => Promise.resolve([]) });
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const leer = { lohnabrechnungen: [], laedt: false, filterJahr: 'alle', setFilterJahr: vi.fn(), filterMonat: 'alle', setFilterMonat: vi.fn(), neuLaden: vi.fn() };
const zeichneReiter = (isAdmin: boolean, aktiv: 'dokumente' | 'lohnabrechnungen' | 'stundenlohn' = 'dokumente', darfLohnSehen = isAdmin) => render(
    <ToastProvider><ConfirmProvider>
        <MitarbeiterReiter
            mitarbeiter={MAX} isAdmin={isAdmin} darfLohnSehen={darfLohnSehen} aktiv={aktiv} onAktiv={vi.fn()}
            dokumente={{ dokumente: [], laden: vi.fn(), hochladen: vi.fn() }}
            notizen={{ notizen: [], entwurf: '', setEntwurf: vi.fn(), laden: vi.fn(), anlegen: vi.fn(), loeschen: vi.fn() }}
            lohnabrechnungen={leer}
            onStundenlohnGeaendert={vi.fn()}
        />
    </ConfirmProvider></ToastProvider>,
);
const zeichneSeitenInfo = (isAdmin: boolean) => render(
    <MitarbeiterSeitenInfo mitarbeiter={MAX} isAdmin={isAdmin} darfZeiterfassung={false} onLoeschen={vi.fn()} />,
);

describe('MitarbeiterReiter – Lohn-Reiter nur für Admins', () => {
    it('zeigt Nicht-Admins nur Dokumente und Notizen, auch wenn ein Lohn-Reiter gewählt ist', () => {
        zeichneReiter(false, 'lohnabrechnungen');
        const leiste = screen.getByTestId('mitarbeiter-reiterleiste');
        expect(within(leiste).getAllByRole('button').map(b => b.textContent)).toEqual(['Dokumente', 'Notizen']);
        expect(screen.queryByText('Lade Lohnabrechnungen...')).toBeNull();
        expect(screen.queryByText('Keine Lohnabrechnungen vorhanden')).toBeNull();
    });

    it('lädt für Nicht-Admins keinen Stundenlohn-Verlauf', () => {
        zeichneReiter(false, 'stundenlohn');
        expect(anfragen.some(url => url.includes('stundenlohn-historie'))).toBe(false);
    });

    it('zeigt Admins alle vier Reiter und meldet den Wechsel', async () => {
        const onAktiv = vi.fn();
        render(
            <ToastProvider><ConfirmProvider>
                <MitarbeiterReiter
                    mitarbeiter={MAX} isAdmin darfLohnSehen aktiv="dokumente" onAktiv={onAktiv}
                    dokumente={{ dokumente: [], laden: vi.fn(), hochladen: vi.fn() }}
                    notizen={{ notizen: [], entwurf: '', setEntwurf: vi.fn(), laden: vi.fn(), anlegen: vi.fn(), loeschen: vi.fn() }}
                    lohnabrechnungen={leer}
                    onStundenlohnGeaendert={vi.fn()}
                />
            </ConfirmProvider></ToastProvider>,
        );
        const leiste = screen.getByTestId('mitarbeiter-reiterleiste');
        expect(within(leiste).getAllByRole('button').map(b => b.textContent))
            .toEqual(['Dokumente', 'Notizen', 'Lohnabrechnungen', 'Stundenlohn-Verlauf']);
        await userEvent.click(within(leiste).getByRole('button', { name: 'Lohnabrechnungen' }));
        expect(onAktiv).toHaveBeenCalledWith('lohnabrechnungen');
    });

    it('zeigt Admins den Inhalt des Reiters „Lohnabrechnungen“', () => {
        zeichneReiter(true, 'lohnabrechnungen');
        expect(screen.getByText('Keine Lohnabrechnungen vorhanden')).toBeVisible();
    });

    it('zeigt Geschäftsführern die Lohnabrechnungen, den Stundenlohn-Verlauf aber nicht', () => {
        zeichneReiter(false, 'lohnabrechnungen', true);
        const leiste = screen.getByTestId('mitarbeiter-reiterleiste');
        expect(within(leiste).getAllByRole('button').map(b => b.textContent)).toEqual(['Dokumente', 'Notizen', 'Lohnabrechnungen']);
        expect(screen.getByRole('button', { name: 'Lohnabrechnung nachtragen' })).toBeVisible();
    });
});

describe('MitarbeiterSeitenInfo – Lohn in „Konditionen“ nur für Admins', () => {
    it('zeigt Nicht-Admins den Jahresurlaub, aber keinen Lohn', () => {
        zeichneSeitenInfo(false);
        expect(screen.getByText('Jahresurlaub')).toBeVisible();
        expect(screen.getByText('30 Tage')).toBeVisible();
        expect(screen.queryByText('Stundenlohn', { exact: true })).toBeNull();
        expect(screen.queryByText('Büro, keine verkaufbaren Stunden')).toBeNull();
    });

    it('zeigt Admins den Lohn und die Büro-Markierung', () => {
        zeichneSeitenInfo(true);
        expect(screen.getByText('Stundenlohn', { exact: true })).toBeVisible();
        expect(screen.getByText('Büro, keine verkaufbaren Stunden')).toBeVisible();
    });
});
