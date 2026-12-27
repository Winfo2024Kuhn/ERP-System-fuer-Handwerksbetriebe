import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { BeendenDialog } from './BeendenDialog';
import type { Krankmeldung } from './krankmeldung';
import { NACH_TAG_42, krankmeldung } from './testdaten';

const HINWEIS = 'Die Tage nach dem 11.11.2026 sind noch nicht auf Krankengeld umgestellt. Stell zuerst um, sonst stehen sie beim Steuerbüro als normale Krankheit.';

describe('BeendenDialog', () => {
    beforeEach(() => { vi.useFakeTimers({ toFake: ['Date'] }); });
    afterEach(() => { vi.useRealTimers(); });

    function zeige({ heute = '2026-10-15', meldung = krankmeldung(), speichert = false }: { heute?: string; meldung?: Krankmeldung; speichert?: boolean } = {}) {
        vi.setSystemTime(new Date(`${heute}T12:00:00`));
        const onAbschliessen = vi.fn();
        const onSchliessen = vi.fn();
        render(<BeendenDialog meldung={meldung} speichert={speichert} onAbschliessen={onAbschliessen} onSchliessen={onSchliessen} />);
        const dialog = screen.getByRole('dialog', { name: 'Wieder voll im Einsatz' });
        return { dialog, onAbschliessen, onSchliessen, knopf: within(dialog).getByRole('button', { name: 'Krankmeldung abschließen' }) };
    }

    /** Tag im Kalender des Feldes „Erster Arbeitstag“ wählen. */
    function waehle(datum: string) {
        fireEvent.click(screen.getByRole('button', { name: 'Erster Arbeitstag' }));
        fireEvent.click(document.querySelector(`[data-date="${datum}"]`)!);
    }

    it('schlägt heute vor und meldet den Vortag als letzten Krankheitstag', () => {
        const { dialog, knopf, onAbschliessen } = zeige();
        expect(within(dialog).getByText('15.10.2026')).toBeInTheDocument();
        expect(within(dialog).getByText('Letzter Krankheitstag: 14.10.2026')).toBeInTheDocument();
        fireEvent.click(knopf);
        expect(onAbschliessen).toHaveBeenCalledExactlyOnceWith('2026-10-14');
    });

    it('rechnet den letzten Krankheitstag bei anderem Datum sofort mit', () => {
        const { dialog, knopf, onAbschliessen } = zeige();
        waehle('2026-10-12');
        expect(within(dialog).getByText('Letzter Krankheitstag: 11.10.2026')).toBeInTheDocument();
        fireEvent.click(knopf);
        expect(onAbschliessen).toHaveBeenCalledWith('2026-10-11');
    });

    it('lässt Tage bis zum Krankheitsbeginn gar nicht erst wählen und nennt die Grenze am Feld', () => {
        const { dialog } = zeige();
        expect(within(dialog).getByText(/Krank seit 01\.10\.2026/)).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Erster Arbeitstag' }));
        expect(document.querySelector('[data-date="2026-10-01"]')).toBeDisabled();
        expect(document.querySelector('[data-date="2026-10-02"]')).toBeEnabled();
    });

    it('lässt höchstens ein Jahr ab heute wählen und nennt auch diese Grenze am Feld', () => {
        const { dialog } = zeige({ heute: '2026-10-15', meldung: krankmeldung() });
        expect(within(dialog).getByText(/spätestens am 15\.10\.2027/)).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Erster Arbeitstag' }));
        for (let i = 0; i < 12; i++) fireEvent.click(screen.getByRole('button', { name: 'Nächster Monat' }));
        expect(document.querySelector('[data-date="2027-10-15"]')).toBeEnabled();
        expect(document.querySelector('[data-date="2027-10-16"]')).toBeDisabled();
    });

    it('Tag 40, Arbeitstag Tag 50: warnt schon vor dem Ende der Lohnfortzahlung', () => {
        const { dialog } = zeige({ heute: '2026-11-09', meldung: krankmeldung({ restTageLohnfortzahlung: 2 }) });
        expect(within(dialog).queryByText(/Steuerbüro/)).toBeNull();
        waehle('2026-11-19');
        expect(within(dialog).getByText(/Die Lohnfortzahlung endet am 11\.11\.2026\. Danach zahlt die Krankenkasse\./)).toBeInTheDocument();
    });

    it('sperrt den Knopf ohne Datum und sagt am Feld, was fehlt', () => {
        const { dialog, knopf, onAbschliessen } = zeige();
        fireEvent.click(screen.getByRole('button', { name: 'Erster Arbeitstag' }));
        fireEvent.click(screen.getByRole('button', { name: 'Löschen' }));
        expect(within(dialog).getByRole('alert')).toHaveTextContent('Bitte wähl den ersten Arbeitstag.');
        expect(within(dialog).queryByText(/Letzter Krankheitstag/)).toBeNull();
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAttribute('title', 'Bitte wähl den ersten Arbeitstag.');
        fireEvent.click(knopf);
        expect(onAbschliessen).not.toHaveBeenCalled();
    });

    it('warnt, wenn Tage noch nicht auf Krankengeld umgestellt sind, lässt das Abschließen aber zu', () => {
        const { dialog, knopf, onAbschliessen } = zeige({ heute: '2026-11-14', meldung: krankmeldung(NACH_TAG_42) });
        expect(within(dialog).getByText(HINWEIS)).toBeInTheDocument();
        fireEvent.click(knopf);
        expect(onAbschliessen).toHaveBeenCalledWith('2026-11-13');
    });

    it('zeigt ohne fällige Umstellung keinen Hinweis', () => {
        const { dialog } = zeige();
        expect(within(dialog).queryByText(/noch nicht auf Krankengeld umgestellt/)).toBeNull();
    });

    it('erklärt über den Info-Knopf, was mit Stufenplan und Arbeitsstunden passiert', () => {
        const { dialog } = zeige();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Mehr zu: Erster Arbeitstag' }));
        const info = screen.getByRole('dialog', { name: 'Erster Arbeitstag' });
        expect(within(info).getByText('Die Krankmeldung endet am Tag davor. Geplante Abschnitte danach, zum Beispiel ein Stufenplan, fallen weg.')).toBeInTheDocument();
        expect(within(info).getByText(/Mit „Doch noch krank“ kannst du die Krankmeldung wieder öffnen, einen weggefallenen Stufenplan trägst du dann neu ein\./)).toBeInTheDocument();
    });

    it('sperrt beim Speichern alle Wege nach draußen', () => {
        const { dialog, knopf, onSchliessen } = zeige({ speichert: true });
        expect(knopf).toBeDisabled();
        expect(within(dialog).getByRole('button', { name: 'Abbrechen' })).toBeDisabled();
        act(() => { fireEvent.keyDown(document, { key: 'Escape' }); });
        expect(onSchliessen).not.toHaveBeenCalled();
    });

    it('schließt mit „Abbrechen“ ohne zu speichern', () => {
        const { dialog, onAbschliessen, onSchliessen } = zeige();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        expect(onSchliessen).toHaveBeenCalledOnce();
        expect(onAbschliessen).not.toHaveBeenCalled();
    });

    it.each([
        [5, '5 Urlaubstage liegen noch in der Krankheit. Gib sie zuerst zurück, wenn ein Attest vorliegt.'],
        [1, '1 Urlaubstag liegt noch in der Krankheit. Gib ihn zuerst zurück, wenn ein Attest vorliegt.'],
    ])('erinnert an %i Urlaubstage in der Krankheit, Abschließen bleibt möglich', (tage, text) => {
        const { dialog, knopf, onAbschliessen } = zeige({ meldung: krankmeldung({ urlaubInKrankheit: { tage, von: '2026-10-05', bis: '2026-10-09' } }) });
        expect(within(dialog).getByText(text)).toBeInTheDocument();
        fireEvent.click(knopf);
        expect(onAbschliessen).toHaveBeenCalledOnce();
    });

    it('ohne Urlaub in der Krankheit kein Hinweis', () => {
        expect(within(zeige().dialog).queryByText(/Urlaubstag/)).toBeNull();
    });

    it('erklärt, dass ein abgeschlossener Monat zuerst wieder offen sein muss', () => {
        zeige();
        fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Erster Arbeitstag' }));
        expect(screen.getByText(/Muss dabei ein automatisch eingetragener Krankheitstag in einem abgeschlossenen Monat weg, geht das Abschließen erst, wenn der Monat wieder offen ist/)).toBeInTheDocument();
    });
});
