import { fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AblaufAnzeige } from './AblaufAnzeige';
import type { Krankmeldung } from './krankmeldung';
import { NACH_TAG_42, krankmeldung } from './testdaten';

describe('AblaufAnzeige', () => {
    beforeEach(() => { vi.useFakeTimers({ toFake: ['Date'] }); vi.setSystemTime(new Date('2026-11-14T12:00:00')); });
    afterEach(() => { vi.useRealTimers(); });

    function zeige(teil: Partial<Krankmeldung> = {}, beschaeftigt = false) {
        const rueckrufe = { onUmstellen: vi.fn(), onBeenden: vi.fn(), onUrlaubZurueckgeben: vi.fn(), onGespraechAngeboten: vi.fn() };
        const { container } = render(<AblaufAnzeige meldung={krankmeldung(teil)} beschaeftigt={beschaeftigt} {...rueckrufe} />);
        return { ...rueckrufe, rote: () => [...container.querySelectorAll('button')].filter((k) => k.className.split(' ').includes('bg-rose-600')).map((k) => k.textContent) };
    }

    it('zeigt den aktuellen Schritt und was jetzt dran ist', () => {
        const { rote, onUmstellen } = zeige(NACH_TAG_42);
        expect(screen.getByText('Krankenkasse zahlt').closest('li')).toHaveAttribute('aria-current', 'step');
        const kasten = screen.getByRole('region', { name: 'Jetzt dran' });
        expect(within(kasten).getByText(/Jetzt zahlt die Krankenkasse/)).toBeInTheDocument();
        expect(rote()).toEqual(['Auf Krankengeld umstellen']);
        fireEvent.click(screen.getByRole('button', { name: 'Auf Krankengeld umstellen' }));
        expect(onUmstellen).toHaveBeenCalledOnce();
    });

    it('hält „Wieder voll im Einsatz“ immer bereit, rot erst in der Wiedereingliederung', () => {
        const { rote, onBeenden } = zeige({ aktuellePhaseTyp: 'KRANKENGELD' });
        expect(rote()).toEqual([]);
        fireEvent.click(screen.getByRole('button', { name: 'Wieder voll im Einsatz' }));
        expect(onBeenden).toHaveBeenCalledOnce();
    });

    it('macht „Wieder voll im Einsatz“ in der Wiedereingliederung zum Hauptknopf', () => {
        expect(zeige({ aktuellePhaseTyp: 'WIEDEREINGLIEDERUNG' }).rote()).toEqual(['Wieder voll im Einsatz']);
    });

    it('nennt Urlaub in der Krankheit und das offene Gespräch als ruhige Punkte', () => {
        const { rote, onUrlaubZurueckgeben, onGespraechAngeboten } = zeige({
            ...NACH_TAG_42, bemFaellig: true, urlaubInKrankheit: { tage: 5, von: '2026-11-02', bis: '2026-11-06' },
        });
        expect(screen.getByText('5 Urlaubstage liegen in der Krankheit (02.11.2026 bis 06.11.2026).')).toBeInTheDocument();
        expect(screen.getByText('Seit über sechs Wochen krank. Biete ein Gespräch zur Rückkehr an.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Attest liegt vor, Urlaub zurückgeben' }));
        fireEvent.click(screen.getByRole('button', { name: 'Gespräch angeboten' }));
        expect(onUrlaubZurueckgeben).toHaveBeenCalledOnce();
        expect(onGespraechAngeboten).toHaveBeenCalledOnce();
        expect(rote()).toEqual(['Auf Krankengeld umstellen']);
    });

    it('spricht einen einzelnen Urlaubstag in der Einzahl an', () => {
        zeige({ urlaubInKrankheit: { tage: 1, von: '2026-11-02', bis: '2026-11-02' } });
        expect(screen.getByText('1 Urlaubstag liegt in der Krankheit (02.11.2026).')).toBeInTheDocument();
    });

    it('zeigt halbe Urlaubstage mit Komma', () => {
        zeige({ urlaubInKrankheit: { tage: 1.5, von: '2026-11-02', bis: '2026-11-03' } });
        expect(screen.getByText(/^1,5 Urlaubstage liegen/)).toBeInTheDocument();
    });

    it('merkt an, was erledigt ist', () => {
        zeige({ bemAngebotenAm: '2026-11-13', attestBestaetigtAm: '2026-11-10' });
        expect(screen.getByText('Gespräch angeboten am 13.11.2026.')).toBeInTheDocument();
        expect(screen.getByText('Attest bestätigt am 10.11.2026. Urlaub in dieser Krankheit wird zurückgegeben.')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Gespräch angeboten' })).toBeNull();
    });

    it('sagt, bis wann die Krankheitstage eingetragen sind, und erklärt es', () => {
        zeige({ krankheitstageBis: '2026-11-14' });
        expect(screen.getByText('Krankheitstage eingetragen bis 14.11.2026.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Krankheitstage' }));
        expect(screen.getByText(/Das Programm trägt jeden Arbeitstag bis heute als Krankheitstag ein/)).toBeInTheDocument();
        expect(screen.getByText(/Ganze Feiertage, freie Tage und abgeschlossene Monate lässt es aus/)).toBeInTheDocument();
        expect(screen.getByText(/Tage mit einer anderen Abwesenheit, etwa Urlaub, bleiben, wie sie sind\./)).toBeInTheDocument();
        expect(screen.getByText('An diesen Tagen entstehen keine Minusstunden, und niemand muss sie von Hand eintragen. Während der Wiedereingliederung wird normal gestempelt.')).toBeInTheDocument();
    });

    it('zeigt Hinweise des Servers als Text', () => {
        zeige({ hinweise: ['Der Oktober 2026 ist abgeschlossen. Dort fehlen 3 Krankheitstage.'] });
        expect(screen.getByText('Der Oktober 2026 ist abgeschlossen. Dort fehlen 3 Krankheitstage.')).toBeInTheDocument();
    });

    it('sperrt alle Knöpfe, solange eine Aktion läuft', () => {
        zeige({ ...NACH_TAG_42, bemFaellig: true, urlaubInKrankheit: { tage: 2, von: '2026-11-02', bis: '2026-11-03' } }, true);
        for (const name of ['Auf Krankengeld umstellen', 'Wieder voll im Einsatz', 'Attest liegt vor, Urlaub zurückgeben', 'Gespräch angeboten']) {
            expect(screen.getByRole('button', { name })).toBeDisabled();
        }
    });

    it('zeigt nach dem Abschluss nur noch die Schritte', () => {
        zeige({ status: 'BEENDET', ende: '2026-11-01', aktuellePhaseTyp: null });
        expect(screen.queryByRole('region', { name: 'Jetzt dran' })).toBeNull();
        expect(screen.getByText('Langsam zurück').closest('li')).toHaveTextContent('nicht nötig');
        expect(screen.queryAllByRole('button')).toHaveLength(0);
    });
});
