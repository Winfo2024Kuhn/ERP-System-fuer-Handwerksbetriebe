/**
 * Vitest-Suite: Auswahlfenster für Textbaustein, Leistung und Stundensatz
 * bleiben beim Einfügen offen, zählen mit und schließen über „Fertig“/Escape.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, within } from '@testing-library/react';
import type { ReactElement } from 'react';
import { TextbausteinPickerModal } from '../textbaustein/TextbausteinPickerModal';
import { LeistungPickerModal, StundensatzPickerModal } from '../document-editor/Modals';
import type { MehrfachEinfuegenStand } from './useMehrfachEinfuegen';
import type { ArbeitszeitartApiDto, LeistungApiDto } from '../document-editor/types';

afterEach(() => vi.unstubAllGlobals());

const mehrfach = (anzahl: Record<string, number> = {}): MehrfachEinfuegenStand => ({
    anzahlVon: (k) => anzahl[k] ?? 0,
    gesamt: Object.values(anzahl).reduce((a, b) => a + b, 0),
    ansage: '',
    onFertig: vi.fn(),
});

const faelle: { name: string; eintrag: string; baue: (p: { onSelect: () => void; onClose: () => void; mehrfach: MehrfachEinfuegenStand }) => ReactElement }[] = [
    {
        name: 'Textbaustein', eintrag: 'Zahlungshinweis',
        baue: (p) => <TextbausteinPickerModal textbausteine={[{ id: 1, name: 'Zahlungshinweis' }]} {...p} />,
    },
    {
        name: 'Leistung', eintrag: 'Mauerwerk erstellen',
        baue: (p) => <LeistungPickerModal leistungen={[{ id: 1, name: 'Mauerwerk erstellen', price: 10 } as LeistungApiDto]} {...p} />,
    },
    {
        name: 'Stundensatz', eintrag: 'Geselle',
        baue: (p) => <StundensatzPickerModal arbeitszeitarten={[{ id: 1, bezeichnung: 'Geselle', stundensatz: 55 } as ArbeitszeitartApiDto]} {...p} />,
    },
];

describe.each(faelle)('$name-Auswahl beim mehrfachen Einfügen', ({ eintrag, baue }) => {
    const knopf = () => screen.getByText(eintrag).closest('button')!;

    it('fügt per Klick ein, ein Doppelklick zählt nur einmal', () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('[]', { status: 200 })));
        const onSelect = vi.fn();
        render(baue({ onSelect, onClose: vi.fn(), mehrfach: mehrfach() }));

        fireEvent.click(knopf(), { detail: 1 });
        fireEvent.click(knopf(), { detail: 2 });
        expect(onSelect).toHaveBeenCalledTimes(1);
    });

    it('zeigt am Eintrag „2× eingefügt“ und im Fuß die Gesamtzahl', () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('[]', { status: 200 })));
        render(baue({ onSelect: vi.fn(), onClose: vi.fn(), mehrfach: mehrfach({ '1': 2 }) }));
        expect(screen.getByText('2× eingefügt')).toBeInTheDocument();
        expect(screen.getByText('2 eingefügt')).toBeInTheDocument();
    });

    it('schließt über „Fertig“ und über Escape', () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('[]', { status: 200 })));
        const stand = mehrfach();
        const onClose = vi.fn();
        render(baue({ onSelect: vi.fn(), onClose, mehrfach: stand }));
        fireEvent.click(within(screen.getByRole('group', { name: 'Auswahl abschließen' })).getByRole('button', { name: 'Schließen' }));
        expect(stand.onFertig).toHaveBeenCalledTimes(1);
        fireEvent.keyDown(window, { key: 'Escape' });
        expect(onClose).toHaveBeenCalled();
    });
});
