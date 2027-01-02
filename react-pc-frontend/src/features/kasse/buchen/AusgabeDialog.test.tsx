import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Sachkonto } from '../../../types';
import { klar, stubbeKasse, zeige, json, type Anfrage } from '../kasseTestdaten';
import { AusgabeDialog } from './AusgabeDialog';

const sachkonten = [{ id: 4, nummer: '4980', bezeichnung: 'Betriebsbedarf', kontoTyp: 'AUFWAND', aktiv: true, sortierung: 1 }] as Sachkonto[];
const PFAD = '/api/buchhaltung/kassenbuch/buchungen';

function oeffne(antwort: (a: Anfrage) => unknown = () => undefined) {
    localStorage.setItem('kasse-zuletzt-konten', '[4]');
    const anfragen = stubbeKasse((a) => antwort(a) ?? (a.pfad === PFAD ? { id: 9 } : undefined));
    const onGebucht = vi.fn();
    const onClose = vi.fn();
    zeige(<AusgabeDialog sachkonten={sachkonten} onClose={onClose} onGebucht={onGebucht} onZuBelegen={vi.fn()} />);
    return { onGebucht, onClose, gebucht: () => anfragen.filter((a) => a.pfad === PFAD) };
}
const tippe = (name: string, value: string) => fireEvent.change(screen.getByLabelText(name), { target: { value } });
const speichern = () => screen.getByRole('button', { name: 'Speichern' });
const waehleKonto = async () => {
    fireEvent.click(screen.getByRole('button', { name: 'Wofür war das?' }));
    fireEvent.click(await screen.findByText('Betriebsbedarf'));
};

afterEach(() => { cleanup(); vi.unstubAllGlobals(); localStorage.clear(); });

describe('Geld ausgegeben', () => {
    it('nennt der Reihe nach, was noch fehlt, und rechnet den Bestand beim Tippen mit', async () => {
        oeffne();
        expect(screen.getByText('Der Betrag fehlt noch.')).toBeVisible();
        expect(speichern()).toBeDisabled();
        tippe('Betrag', '12,50');
        await waitFor(() => expect(klar(screen.getByTestId('danach').textContent)).toBe('287,50 €'));
        expect(screen.getByText('Wähl aus, wofür das Geld war.')).toBeVisible();
        await waehleKonto();
        expect(screen.getByText('Schreib dazu, wo du gekauft hast.')).toBeVisible();
        tippe('Wo gekauft?', 'Baumarkt Beispiel');
        expect(screen.getByText('Häng den Bon an oder wähl „Kein Bon da“.')).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Kein Bon da' }));
        expect(screen.getByText('Schreib kurz dazu, warum der Bon fehlt.')).toBeVisible();
        expect(screen.queryByRole('radiogroup', { name: 'Mehrwertsteuer auf dem Bon' })).not.toBeInTheDocument();
        tippe('Warum gibt es keinen Bon?', 'Parkautomat ohne Quittung');
        expect(speichern()).toBeEnabled();
    });

    it('nimmt kein Datum in der Zukunft', async () => {
        oeffne();
        const vorher = screen.getByLabelText('Wann?').textContent;
        fireEvent.click(screen.getByLabelText('Wann?'));
        const feld = screen.getByPlaceholderText(/TT\.MM\.JJJJ/);
        fireEvent.change(feld, { target: { value: '31.12.2099' } });
        fireEvent.keyDown(feld, { key: 'Enter' });
        expect(screen.getByText(/außerhalb des erlaubten Zeitraums/)).toBeVisible();
        expect(screen.getByLabelText('Wann?')).toHaveTextContent(vorher!);
    });

    it('speichert ohne Bon mit Grund und ohne Mehrwertsteuer', async () => {
        const { onGebucht, gebucht } = oeffne();
        tippe('Betrag', '4');
        await waehleKonto();
        tippe('Wo gekauft?', 'Parkhaus Beispiel');
        fireEvent.click(screen.getByRole('button', { name: 'Kein Bon da' }));
        tippe('Warum gibt es keinen Bon?', 'Automat ohne Quittung');
        fireEvent.click(speichern());
        await waitFor(() => expect(onGebucht).toHaveBeenCalled());
        expect(gebucht()[0].inhalt).toMatchObject({ art: 'GELD_AUSGEGEBEN', betragBrutto: 4, sachkontoId: 4, gegenpartei: 'Parkhaus Beispiel', keinBelegVorhanden: true, grundOhneBeleg: 'Automat ohne Quittung', mwstSatz: null });
        expect(klar((await screen.findByText(/Ausgabe gespeichert/)).textContent)).toContain('In der Kasse sind jetzt 300,00 €.');
    });

    it('schickt den Bon mit und fragt dann nach der Mehrwertsteuer', async () => {
        const { onGebucht, gebucht } = oeffne();
        tippe('Betrag', '11,90');
        await waehleKonto();
        tippe('Wo gekauft?', 'Baumarkt Beispiel');
        fireEvent.change(screen.getByLabelText('Bon anhängen', { selector: 'input' }), { target: { files: [new File(['x'], 'bon.pdf', { type: 'application/pdf' })] } });
        expect(screen.getByText('bon.pdf')).toBeVisible();
        fireEvent.click(screen.getByRole('radio', { name: '7 %' }));
        fireEvent.click(speichern());
        await waitFor(() => expect(onGebucht).toHaveBeenCalled());
        expect(gebucht()[0].inhalt).toMatchObject({ mwstSatz: 7, keinBelegVorhanden: false });
        expect((gebucht()[0].form?.get('datei') as File).name).toBe('bon.pdf');
    });

    it('sagt, wie viel Bargeld fehlt, und bietet an, es zuerst einzutragen', async () => {
        oeffne();
        tippe('Betrag', '350');
        expect(klar((await screen.findByText(/Es fehlen/)).textContent)).toContain('Es fehlen 50,00 €.');
        fireEvent.click(screen.getByRole('button', { name: 'Eigenes Geld einlegen' }));
        expect(await screen.findByRole('dialog', { name: 'Eigenes Geld eingelegt' })).toBeVisible();
        expect(screen.getAllByLabelText('Betrag')[1]).toHaveValue('50');
    });

    it('behält bei einem Fehler alle Eingaben', async () => {
        const { onGebucht } = oeffne((a) => a.pfad === PFAD ? json({ message: 'Der Monat ist abgeschlossen.' }, 409) : undefined);
        tippe('Betrag', '4');
        await waehleKonto();
        tippe('Wo gekauft?', 'Parkhaus Beispiel');
        fireEvent.click(screen.getByRole('button', { name: 'Kein Bon da' }));
        tippe('Warum gibt es keinen Bon?', 'Automat');
        fireEvent.click(speichern());
        expect(await screen.findByText('Der Monat ist abgeschlossen.')).toBeVisible();
        expect(onGebucht).not.toHaveBeenCalled();
        expect(screen.getByLabelText('Wo gekauft?')).toHaveValue('Parkhaus Beispiel');
        expect(speichern()).toBeEnabled();
    });
});
