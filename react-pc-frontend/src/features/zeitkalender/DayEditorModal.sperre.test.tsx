import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { DayEditorModal, type TagMarkierung } from './DayEditorModal';
import type { KalenderTag } from './kalenderTypen';
import type { TagSperre } from './tagSperre';

vi.mock('../../components/ui/toast', () => ({ useToast: () => ({ error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn() }) }));
vi.mock('../../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: false }) }));
vi.mock('../../components/ui/confirm-dialog', () => ({ useConfirm: () => vi.fn() }));

const tag: KalenderTag = {
    datum: '2026-08-10', wochentag: 1, istFeiertag: false, feiertagName: null, sollStunden: 8, istStunden: 4,
    buchungen: [{
        id: 1, projektId: 1, arbeitsgangId: 1, projektName: 'Testprojekt', arbeitsgangName: 'Montage',
        startZeit: '07:00', endeZeit: '11:00', dauerMinuten: null, dauerFormatiert: null, notiz: '', typ: 'ARBEIT',
    }],
};
const onRegelNeuLaden = vi.fn();
const element = (sperre: TagSperre | null, zeigeTag = tag, markierung?: TagMarkierung) => (
    <DayEditorModal
        tag={zeigeTag} mitarbeiterId={1} projekte={[]} arbeitsgaenge={[]} onClose={vi.fn()}
        sperre={sperre} onRegelNeuLaden={onRegelNeuLaden} markierung={markierung}
    />
);
const nurAnsehen = () => {
    expect(screen.getByRole('textbox', { name: 'Von Buchung 1' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: /Speichern/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Neue Buchung/ })).not.toBeInTheDocument();
};

beforeEach(() => vi.clearAllMocks());

describe('DayEditorModal: gesperrter Tag', () => {
    it('zeigt einen anderen Tag als heute nur zum Ansehen und sagt, warum', () => {
        render(element('NICHT_HEUTE'));
        nurAnsehen();
        expect(screen.getByText('Dieser Tag ist nicht heute. Zeiten ändern kann hier nur ein Admin. Bitte melde dich bei einem Admin.')).toBeVisible();
        expect(screen.getByText('Nur zum Ansehen (nicht heute)')).toBeVisible();
        expect(screen.queryByText(/abgeschlossen/)).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Zeiten nachträglich ändern' }));
        expect(screen.getByText(/Es zählt der Tag in Deutschland/)).toBeVisible();
        expect(screen.getByText(/Du kannst nur Zeiten von heute eintragen, ändern oder löschen/)).toBeVisible();
        expect(screen.getByText(/Einstellungen → Zeiterfassung/)).toBeVisible();
    });

    it('nennt beim abgeschlossenen Monat weiter den Monat als Grund', () => {
        render(element('MONAT_ABGESCHLOSSEN'));
        nurAnsehen();
        expect(screen.getByText('Dieser Monat ist abgeschlossen (schreibgeschützt). Keine Buchungsänderungen möglich.')).toBeVisible();
        expect(screen.getByText('Schreibgeschützt (abgeschlossener Monat)')).toBeVisible();
    });

    it('sagt ehrlich, wenn die Prüfung nicht geklappt hat, und bietet Neuladen an', () => {
        render(element('REGEL_FEHLER'));
        nurAnsehen();
        expect(screen.getByText(/konnte nicht geprüft werden/)).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(onRegelNeuLaden).toHaveBeenCalledTimes(1);
    });

    it('geht auf, sobald die Regel da ist', () => {
        const { rerender } = render(element('REGEL_LAEDT'));
        nurAnsehen();
        expect(screen.getByText('Es wird geprüft, ob du diesen Tag ändern darfst …')).toBeVisible();
        rerender(element(null));
        expect(screen.getByRole('textbox', { name: 'Von Buchung 1' })).toBeEnabled();
        expect(screen.getByRole('button', { name: /Speichern/ })).toBeEnabled();
    });

    it('fordert an einem leeren gesperrten Tag nicht zum Anlegen auf', () => {
        const leer = { ...tag, buchungen: [] };
        const { rerender } = render(element('NICHT_HEUTE', leer));
        expect(screen.getByText('Keine Buchungen für diesen Tag.')).toBeVisible();
        expect(screen.queryByText(/legst du die erste Buchung an/)).not.toBeInTheDocument();
        rerender(element(null, leer));
        expect(screen.getByText(/legst du die erste Buchung an/)).toBeVisible();
    });

    it('verweist in der Meldung „ohne Feierabend“ auf den Admin statt aufs Eintragen', () => {
        render(element('NICHT_HEUTE', tag, { ids: [1], anlass: 'ohne-feierabend' }));
        fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Zeiten ohne Feierabend' }));
        expect(screen.getByText(/Das echte Ende trägt ein Admin ein\./)).toBeVisible();
        expect(screen.queryByText(/Trag das echte Ende hier ein/)).not.toBeInTheDocument();
    });

    it.each([
        ['REGEL_FEHLER', 'ohne-feierabend', 'Zeiten ohne Feierabend', /Das echte Ende muss noch eingetragen werden\./],
        ['REGEL_LAEDT', 'ohne-feierabend', 'Zeiten ohne Feierabend', /Das echte Ende muss noch eingetragen werden\./],
        ['REGEL_FEHLER', 'ueberschneidung', 'Überschneidung Handy/Büro', /Stimmen die Büro-Zeiten, müssen sie noch korrigiert werden\./],
        ['REGEL_LAEDT', 'ueberschneidung', 'Überschneidung Handy/Büro', /Stimmen die Büro-Zeiten, müssen sie noch korrigiert werden\./],
    ] as const)('fordert bei %s in der Meldung „%s“ nicht zum Eintragen auf', (sperre, anlass, titel, text) => {
        render(element(sperre, tag, { ids: [1], anlass }));
        fireEvent.click(screen.getByRole('button', { name: `Mehr zu: ${titel}` }));
        expect(screen.getByText(text)).toBeVisible();
        expect(screen.queryByText(/hier ein\.|hier wie gewohnt/)).not.toBeInTheDocument();
    });
});
