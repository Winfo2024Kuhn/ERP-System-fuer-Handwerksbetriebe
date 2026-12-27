import { fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { Buchung } from './kalenderTypen';
import { findeUeberschneidungen, kuerzePassend } from './ueberschneidungen';
import { UeberschneidungDialog } from './UeberschneidungDialog';

const b = (id: number, start: string, ende: string, patch: Partial<Buchung> = {}): Buchung => ({
    id, projektId: 1, arbeitsgangId: 1, projektName: 'Musterhaus', arbeitsgangName: '', startZeit: start, endeZeit: ende,
    dauerMinuten: null, dauerFormatiert: null, notiz: null, typ: 'ARBEIT', ...patch,
});
const pause = (start: string, ende: string) => b(9, start, ende, { typ: 'PAUSE', projektId: -1, projektName: '[INTERN] Pause', arbeitsgangId: undefined });

function zeige(buchungen: Buchung[], gleicherBeginn = false) {
    const rueckrufe = { onKuerzen: vi.fn(), onTrotzdem: vi.fn(), onAbbrechen: vi.fn() };
    render(<UeberschneidungDialog paare={findeUeberschneidungen(buchungen)} kuerzung={kuerzePassend(buchungen)} gleicherBeginn={gleicherBeginn} projekte={[]} arbeitsgaenge={[{ id: 1, beschreibung: 'Montage' }]} {...rueckrufe} />);
    return { ...rueckrufe, dialog: screen.getByRole('dialog', { name: 'Buchungen überschneiden sich' }) };
}

describe('UeberschneidungDialog', () => {
    it('nennt beide Einträge, die doppelten Minuten und was das Kürzen macht', () => {
        const { dialog } = zeige([b(1, '07:00', '12:15'), pause('12:00', '12:30')]);
        const paar = within(within(dialog).getByRole('list', { name: 'Überschneidungen' })).getByRole('listitem');
        expect(paar).toHaveTextContent('07:00–12:15 Musterhaus · Montage');
        expect(paar).toHaveTextContent('12:00–12:30 Pause');
        expect(paar).toHaveTextContent('15 Min. doppelt');
        expect(within(dialog).getByRole('list', { name: 'Nach dem Kürzen' })).toHaveTextContent('07:00–12:15 wird 07:00–12:00');
        expect(dialog).toHaveTextContent('Bei „Trotzdem speichern“ zählt die doppelte Zeit doppelt in die Stunden.');
    });

    it('zeigt beim Teilen beide Teile', () => {
        const { dialog } = zeige([b(1, '07:00', '16:00'), pause('12:00', '12:30')]);
        expect(dialog).toHaveTextContent('07:00–16:00 wird 07:00–12:00 und 12:30–16:00');
    });

    it('meldet die drei Wege, Esc heißt Abbrechen', () => {
        const { dialog, onKuerzen, onTrotzdem, onAbbrechen } = zeige([b(1, '07:00', '12:15'), pause('12:00', '12:30')]);
        fireEvent.click(within(dialog).getByRole('button', { name: 'Kürzen und speichern' }));
        expect(onKuerzen).toHaveBeenCalledOnce();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Trotzdem speichern' }));
        expect(onTrotzdem).toHaveBeenCalledOnce();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        fireEvent.keyDown(document, { key: 'Escape' });
        expect(onAbbrechen).toHaveBeenCalledTimes(2);
    });

    it.each([
        ['in der Pause', [b(1, '12:05', '12:20'), pause('12:00', '12:30')], '12:05–12:20 Musterhaus · Montage liegt ganz in der Pause 12:00–12:30.'],
        ['zeitgleich', [b(1, '07:00', '09:00'), b(2, '07:00', '09:00', { projektName: 'Musterhalle' })], '07:00–09:00 Musterhalle · Montage und 07:00–09:00 Musterhaus · Montage liegen auf genau derselben Zeit.'],
        ['ganz überdeckt', [b(1, '08:00', '10:00'), b(2, '08:00', '09:00'), b(3, '09:00', '11:00')], '08:00–10:00 Musterhaus · Montage wird ganz von anderen Einträgen überdeckt.'],
    ])('sperrt das Kürzen mit sichtbarem Grund: %s', (_fall, buchungen, grund) => {
        const { dialog } = zeige(buchungen);
        const knopf = within(dialog).getByRole('button', { name: 'Kürzen und speichern' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription(expect.stringContaining(grund));
        expect(within(dialog).queryByRole('list', { name: 'Nach dem Kürzen' })).not.toBeInTheDocument();
        expect(within(dialog).getByRole('button', { name: 'Trotzdem speichern' })).toBeEnabled();
    });

    it('sperrt „Trotzdem speichern“ bei gleichem Beginn mit Grund, Kürzen bleibt möglich', () => {
        const { dialog } = zeige([b(1, '07:00', '12:00'), b(2, '07:00', '09:00')], true);
        const knopf = within(dialog).getByRole('button', { name: 'Trotzdem speichern' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription('„Trotzdem speichern“ geht hier nicht: Zwei Einträge können nicht zur gleichen Zeit beginnen.');
        expect(within(dialog).getByRole('button', { name: 'Kürzen und speichern' })).toBeEnabled();
        expect(dialog).not.toHaveTextContent('zählt die doppelte Zeit doppelt');
    });

    it('erklärt im Info-Knopf, was im Hintergrund passiert', () => {
        const { dialog } = zeige([b(1, '07:00', '12:15'), pause('12:00', '12:30')]);
        fireEvent.click(within(dialog).getByRole('button', { name: 'Mehr zu: Passend kürzen' }));
        expect(screen.getByText(/jede Minute nur einmal gebucht ist/)).toBeVisible();
        expect(screen.getByText(/Überschneiden sich Arbeit und Pause, bleibt die Pause, wie sie ist\./)).toBeVisible();
        expect(screen.getByText(/Jede Änderung steht im Verlauf der Buchung/)).toBeVisible();
    });
});
