import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { FaelligesGehalt } from '../kasseTypen';
import { klar, stubbeKasse, zeige } from '../kasseTestdaten';
import { GehaltDialog } from './GehaltDialog';

const gehalt = (teil: Partial<FaelligesGehalt> = {}): FaelligesGehalt => ({
    monat: '2026-12', name: 'Erika Mustermann', betrag: 500, faelligAm: '2026-12-28', zahlweg: 'BAR', fehlbetrag: 0, hindernis: null, weitereOffen: 0, ...teil,
});
const PFAD = '/api/buchhaltung/kasse/ehegattengehalt';

function oeffne(teil: Partial<FaelligesGehalt> = {}) {
    const anfragen = stubbeKasse((a) => a.pfad === `${PFAD}/uebergabe` ? { lohnBeleg: { id: 77, mimeType: 'application/pdf', originalDateiname: 'Lohnquittung.pdf' }, ausgleichBeleg: null, neuerBestand: 120 }
        : a.pfad === `${PFAD}/ueberweisung` ? { monat: '2026-12', datum: '2026-12-28' }
        : a.pfad.endsWith('/anhaenge') ? { id: 1, dateiname: 'quittung.jpg', mimeType: 'image/jpeg', hochgeladenAm: '2026-12-28T10:00:00' } : undefined);
    const onGeaendert = vi.fn();
    const onClose = vi.fn();
    zeige(<GehaltDialog gehalt={gehalt(teil)} onClose={onClose} onGeaendert={onGeaendert} />);
    return { anfragen, onGeaendert, onClose };
}

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Ehegattengehalt', () => {
    it('trägt die Übergabe ein und führt weiter zur Lohnquittung', async () => {
        const { anfragen, onGeaendert } = oeffne();
        expect(screen.getByText('Erika Mustermann')).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Geld ist übergeben' }));
        expect(await screen.findByRole('button', { name: 'Lohnquittung drucken' })).toBeVisible();
        expect(anfragen.find((a) => a.pfad === `${PFAD}/uebergabe`)?.inhalt).toMatchObject({ monat: '2026-12', fehlbetragQuelle: null });
        expect(onGeaendert).toHaveBeenCalled();
        fireEvent.change(screen.getByLabelText('Foto der unterschriebenen Quittung anhängen', { selector: 'input' }), { target: { files: [new File(['x'], 'quittung.jpg', { type: 'image/jpeg' })] } });
        expect(await screen.findByText('quittung.jpg')).toBeVisible();
    });

    it('fragt bei zu wenig Bargeld, woher es kam, und speichert erst dann', async () => {
        const { anfragen } = oeffne({ fehlbetrag: 80 });
        expect(klar(screen.getByText(/In der Kasse fehlen/).textContent)).toContain('In der Kasse fehlen 80,00 €.');
        expect(screen.getByRole('button', { name: 'Geld ist übergeben' })).toBeDisabled();
        expect(screen.getByText('Sag zuerst, woher das fehlende Geld kam.')).toBeVisible();
        fireEvent.click(screen.getByRole('radio', { name: /Von der Bank geholt/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Geld ist übergeben' }));
        await waitFor(() => expect(anfragen.find((a) => a.pfad === `${PFAD}/uebergabe`)?.inhalt).toMatchObject({ fehlbetragQuelle: 'VON_DER_BANK' }));
    });

    it('trägt eine Überweisung ohne Kasse und ohne Quittung ein', async () => {
        const { anfragen, onClose } = oeffne({ zahlweg: 'UEBERWEISUNG', fehlbetrag: 500 });
        expect(screen.queryByText(/In der Kasse fehlen/)).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Als überwiesen eintragen' }));
        // Lässt sich nicht zurücknehmen: erst fragen, mit Monat und Betrag.
        const frage = await screen.findByText(/lässt sich nicht zurücknehmen/);
        expect(klar(frage.textContent)).toMatch(/500,00 € an Erika Mustermann für Dezember 2026/);
        expect(anfragen.some((a) => a.pfad === `${PFAD}/ueberweisung`)).toBe(false);
        fireEvent.click(screen.getByRole('button', { name: 'Überweisung eintragen' }));
        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(anfragen.some((a) => a.pfad === `${PFAD}/ueberweisung`)).toBe(true);
    });

    it('lässt sich für diesen Monat auf Überweisung umstellen und zurück, ohne die Einstellung zu ändern', async () => {
        const { anfragen } = oeffne({ fehlbetrag: 80 });
        fireEvent.click(screen.getByRole('button', { name: 'Doch überwiesen' }));
        expect(screen.getByText('Gilt nur für Dezember 2026. Deine Einstellung bleibt, wie sie ist.')).toBeVisible();
        expect(screen.queryByText(/In der Kasse fehlen/)).toBeNull();
        expect(screen.getByRole('button', { name: 'Als überwiesen eintragen' })).toBeEnabled();
        fireEvent.click(screen.getByRole('button', { name: 'Doch bar gegeben' }));
        expect(screen.queryByText(/Gilt nur für/)).toBeNull();
        expect(screen.getByText(/In der Kasse fehlen/)).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Doch überwiesen' }));
        fireEvent.click(screen.getByRole('button', { name: 'Als überwiesen eintragen' }));
        fireEvent.click(await screen.findByRole('button', { name: 'Überweisung eintragen' }));
        await waitFor(() => expect(anfragen.some((a) => a.pfad === `${PFAD}/ueberweisung`)).toBe(true));
        expect(anfragen.some((a) => a.pfad.endsWith('/einstellung'))).toBe(false);
    });

    it('rechnet nach „Doch bar gegeben“ selbst aus, wie viel Bargeld fehlt', async () => {
        const { anfragen } = oeffne({ zahlweg: 'UEBERWEISUNG', fehlbetrag: 0 });
        fireEvent.click(screen.getByRole('button', { name: 'Doch bar gegeben' }));
        // 300 € in der Kasse, 500 € Gehalt.
        await waitFor(() => expect(klar(screen.getByText(/In der Kasse fehlen/).textContent)).toContain('In der Kasse fehlen 200,00 €.'));
        fireEvent.click(screen.getByRole('radio', { name: /Eigenes Geld eingelegt/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Geld ist übergeben' }));
        expect(await screen.findByRole('button', { name: 'Lohnquittung drucken' })).toBeVisible();
        expect(anfragen.find((a) => a.pfad === `${PFAD}/uebergabe`)?.inhalt).toMatchObject({ fehlbetragQuelle: 'EIGENES_GELD' });
    });

    it('nennt ein Hindernis und den Weg zum Beheben', () => {
        oeffne({ betrag: null, hindernis: 'Bei Erika Mustermann ist kein fester Monatslohn hinterlegt.' });
        expect(screen.getAllByText(/kein fester Monatslohn/)[0]).toBeVisible();
        expect(screen.getByRole('link', { name: 'Zu den Mitarbeitern' })).toBeVisible();
        expect(screen.getByRole('button', { name: 'Geld ist übergeben' })).toBeDisabled();
    });
});
