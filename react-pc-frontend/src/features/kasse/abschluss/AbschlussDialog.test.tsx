import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { AbschlussVorschau } from '../kasseTypen';
import { stubbeKasse, uebersicht, vorschau, zeige } from '../kasseTestdaten';
import { AbschlussDialog } from './AbschlussDialog';

function oeffne(teil: Partial<AbschlussVorschau> = {}, stand = uebersicht()) {
    const anfragen = stubbeKasse((a) => a.pfad.endsWith('/abschluss/vorschau') ? vorschau(teil)
        : a.pfad.endsWith('/zaehlungen/erwartet') ? { stichtag: '2026-12-30', rechnerischerBestand: 300 }
        : a.pfad.endsWith('/zaehlungen') || a.pfad.endsWith('/kassenbuch/abschluss') ? {} : undefined);
    const rufe = { onPruefen: vi.fn(), onGehalt: vi.fn(), onZuBelegen: vi.fn(), onClose: vi.fn(), onGeaendert: vi.fn() };
    zeige(<AbschlussDialog monat="2026-11" uebersicht={stand} {...rufe} />);
    return { anfragen, ...rufe };
}

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Monat abschließen in drei Schritten', () => {
    it('hält bei ungeprüften Belegen an und führt direkt zur Stelle', async () => {
        const { onPruefen } = oeffne({ anzahlUngeprueftBar: 3, anzahlUngeprueftSonstige: 1, anzahlUngeprueft: 4, abschlussMoeglich: false });
        expect(await screen.findByText('3 Bar-Bons sind nicht geprüft')).toBeVisible();
        expect(screen.getByRole('button', { name: 'Weiter zum Zählen' })).toBeDisabled();
        fireEvent.click(screen.getByRole('button', { name: 'Bons prüfen' }));
        expect(onPruefen).toHaveBeenCalledWith('bar');
        fireEvent.click(screen.getByRole('button', { name: 'Belege prüfen' }));
        expect(onPruefen).toHaveBeenCalledWith('belege');
    });

    it('führt alle Belege ohne Datum über einen Knopf in ihre eigene Liste und meldet die Bar-Bons nicht als fertig', async () => {
        const { onPruefen } = oeffne({ anzahlOhneDatum: 2, anzahlOhneDatumBar: 1, abschlussMoeglich: false });
        expect(await screen.findByText('2 Belege haben kein Datum')).toBeVisible();
        expect(screen.getByText('Trag zuerst das fehlende Datum ein.')).toBeVisible();
        expect(screen.queryByText('Alle Bar-Bons sind geprüft')).toBeNull();
        expect(screen.queryByRole('button', { name: /prüfen/ })).toBeNull();
        fireEvent.click(screen.getByRole('button', { name: 'Datum eintragen' }));
        expect(onPruefen).toHaveBeenLastCalledWith('ohnedatum');
    });

    it('lobt die Bar-Bons nur, wenn sich in dem Monat Bargeld bewegt hat', async () => {
        oeffne();
        expect(await screen.findByText('Alle Bar-Bons sind geprüft')).toBeVisible();
        cleanup();
        oeffne({ anfangsbestand: 0, endbestand: 0 });
        expect(await screen.findByText('Nichts mehr offen')).toBeVisible();
        expect(screen.queryByText('Alle Bar-Bons sind geprüft')).toBeNull();
        cleanup();
        oeffne({ anfangsbestand: 0, endbestand: 0, anzahlUngeprueft: 1, anzahlUngeprueftSonstige: 1, abschlussMoeglich: false });
        expect(await screen.findByRole('button', { name: 'Belege prüfen' })).toBeVisible();
        expect(screen.queryByText(/Nichts mehr offen|Bar-Bons/)).toBeNull();
    });

    it('zeigt ein offenes Gehalt nur als Hinweis', async () => {
        const { onGehalt } = oeffne({}, uebersicht({ ehegattengehalt: { monat: '2026-11', name: 'Erika Mustermann', betrag: 500, faelligAm: '2026-11-28', zahlweg: 'BAR', fehlbetrag: 0, hindernis: null, weitereOffen: 0 } }));
        expect(await screen.findByText('Das Gehalt hält den Abschluss nicht auf.')).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Geld übergeben' }));
        expect(onGehalt).toHaveBeenCalled();
        expect(screen.getByRole('button', { name: 'Weiter zum Zählen' })).toBeEnabled();
    });

    it('geht über Zählen zum Abschluss und sagt danach, dass der Monat zu ist', async () => {
        const { anfragen, onGeaendert, onZuBelegen } = oeffne();
        fireEvent.click(await screen.findByRole('button', { name: 'Weiter zum Zählen' }));
        fireEvent.change(await screen.findByLabelText('Anzahl 100 €'), { target: { value: '3' } });
        expect(await screen.findByText('keiner')).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Zählung speichern' }));
        expect(await screen.findByText('Das lässt sich nicht zurücknehmen.')).toBeVisible();
        expect(anfragen.find((a) => a.pfad.endsWith('/zaehlungen') && a.methode === 'POST')?.inhalt).toMatchObject({ stueckelung: { '100': 3 } });
        fireEvent.click(screen.getByRole('button', { name: 'November abschließen' }));
        expect(await screen.findByText('Die Kasse ist für November abgeschlossen.')).toBeVisible();
        expect(anfragen.find((a) => a.pfad.endsWith('/kassenbuch/abschluss'))?.inhalt).toMatchObject({ jahr: 2026, monat: 11 });
        await waitFor(() => expect(onGeaendert).toHaveBeenCalled());
        fireEvent.click(screen.getByRole('button', { name: 'Zu den Belegen' }));
        expect(onZuBelegen).toHaveBeenCalled();
    });

    it('lässt das Zählen aus, wenn heute schon gezählt ist', async () => {
        const heute = new Date();
        const iso = `${heute.getFullYear()}-${String(heute.getMonth() + 1).padStart(2, '0')}-${String(heute.getDate()).padStart(2, '0')}`;
        oeffne({}, uebersicht({ letzteZaehlung: { am: iso, differenz: 0 } }));
        fireEvent.click(await screen.findByRole('button', { name: 'Weiter zum Zählen' }));
        expect(await screen.findByText(/Heute schon gezählt/)).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Weiter zum Abschließen' }));
        expect(await screen.findByText('Das lässt sich nicht zurücknehmen.')).toBeVisible();
    });
});
