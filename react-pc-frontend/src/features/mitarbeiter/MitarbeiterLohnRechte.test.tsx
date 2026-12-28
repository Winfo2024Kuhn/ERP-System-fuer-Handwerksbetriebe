import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { MitarbeiterReiter } from './MitarbeiterReiter';
import { MitarbeiterSeitenInfo } from './MitarbeiterSeitenInfo';
import type { Mitarbeiter } from './mitarbeiterTypen';

// Lohndaten (Lohn in „Konditionen“, Reiter „Lohnabrechnungen“ und „Stundenlohn-Verlauf“) sieht nur, wer das
// Lohn-Recht hat (`darfLohnSehen`: Admin, Geschäftsführer oder Abteilung mit „Darf Löhne & Lohnabrechnungen sehen“).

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
const zeichneReiter = (darfLohnSehen: boolean, aktiv: 'dokumente' | 'lohnabrechnungen' | 'stundenlohn' = 'dokumente') => render(
    <ToastProvider><ConfirmProvider>
        <MitarbeiterReiter
            mitarbeiter={MAX} darfLohnSehen={darfLohnSehen} darfAendern={false} aktiv={aktiv} onAktiv={vi.fn()}
            dokumente={{ dokumente: [], laden: vi.fn(), hochladen: vi.fn() }}
            notizen={{ notizen: [], entwurf: '', setEntwurf: vi.fn(), laden: vi.fn(), anlegen: vi.fn(), loeschen: vi.fn() }}
            lohnabrechnungen={leer}
            onStundenlohnGeaendert={vi.fn()}
        />
    </ConfirmProvider></ToastProvider>,
);
const zeichneSeitenInfo = (darfLohnSehen: boolean) => render(
    <MitarbeiterSeitenInfo mitarbeiter={MAX} darfLohnSehen={darfLohnSehen} darfZeiterfassung={false} darfAendern={false} onLoeschen={vi.fn()} />,
);

describe('MitarbeiterReiter – Lohn-Reiter nur mit Lohn-Recht', () => {
    it('zeigt ohne Lohn-Recht nur Dokumente und Notizen, auch wenn ein Lohn-Reiter gewählt ist', () => {
        zeichneReiter(false, 'lohnabrechnungen');
        const leiste = screen.getByTestId('mitarbeiter-reiterleiste');
        expect(within(leiste).getAllByRole('button').map(b => b.textContent)).toEqual(['Dokumente', 'Notizen']);
        expect(screen.queryByText('Lade Lohnabrechnungen...')).toBeNull();
        expect(screen.queryByText('Keine Lohnabrechnungen vorhanden')).toBeNull();
    });

    it('lädt ohne Lohn-Recht keinen Stundenlohn-Verlauf', () => {
        zeichneReiter(false, 'stundenlohn');
        expect(anfragen.some(url => url.includes('stundenlohn-historie'))).toBe(false);
    });

    it('zeigt mit Lohn-Recht alle vier Reiter und meldet den Wechsel', async () => {
        const onAktiv = vi.fn();
        render(
            <ToastProvider><ConfirmProvider>
                <MitarbeiterReiter
                    mitarbeiter={MAX} darfLohnSehen darfAendern={false} aktiv="dokumente" onAktiv={onAktiv}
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

    it('zeigt mit Lohn-Recht den Inhalt des Reiters „Lohnabrechnungen“', () => {
        zeichneReiter(true, 'lohnabrechnungen');
        expect(screen.getByText('Keine Lohnabrechnungen vorhanden')).toBeVisible();
    });

    it('lädt mit Lohn-Recht den Stundenlohn-Verlauf', () => {
        zeichneReiter(true, 'stundenlohn');
        expect(anfragen.some(url => url.includes('stundenlohn-historie'))).toBe(true);
    });
});

describe('MitarbeiterSeitenInfo – Lohn in „Konditionen“ nur mit Lohn-Recht', () => {
    it('zeigt ohne Lohn-Recht den Jahresurlaub, aber keinen Lohn', () => {
        zeichneSeitenInfo(false);
        expect(screen.getByText('Jahresurlaub')).toBeVisible();
        expect(screen.getByText('30 Tage')).toBeVisible();
        expect(screen.queryByText('Stundenlohn', { exact: true })).toBeNull();
        expect(screen.queryByText('Büro, keine verkaufbaren Stunden')).toBeNull();
    });

    it('zeigt mit Lohn-Recht den Lohn und die Büro-Markierung', () => {
        zeichneSeitenInfo(true);
        expect(screen.getByText('Stundenlohn', { exact: true })).toBeVisible();
        expect(screen.getByText('Büro, keine verkaufbaren Stunden')).toBeVisible();
    });
});
