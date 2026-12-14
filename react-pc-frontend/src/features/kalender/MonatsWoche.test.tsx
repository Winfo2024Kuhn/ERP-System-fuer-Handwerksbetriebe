import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { MonatsWoche } from './MonatsWoche';
import type { AbwesenheitBlock, DetailEintrag, Termin } from './kalenderTypen';

const TAGE = ['2026-10-05', '2026-10-06', '2026-10-07', '2026-10-08', '2026-10-09', '2026-10-10', '2026-10-11'];

function zeige(bloecke: AbwesenheitBlock[]) {
    const { container } = render(
        <MonatsWoche tage={TAGE} monat="2026-10" heute="2026-10-07" gewaehlt="2026-10-07" bloecke={bloecke}
            termine={new Map()} feiertage={new Map()} onOeffnen={vi.fn()} onTagZeigen={vi.fn()} onNeu={vi.fn()} />,
    );
    return container.firstElementChild as HTMLElement;
}

const urlaub: AbwesenheitBlock = {
    key: 'u', art: 'URLAUB', mitarbeiterId: 2, mitarbeiterName: 'Max Mustermann', von: '2026-10-05', bis: '2026-10-09',
    tage: 5, urlaubsantragId: null, antragStatus: null, notiz: null,
};

describe('MonatsWoche', () => {
    it('hat ohne Balken ein gültiges Zeilenraster, damit die Tagesflächen bis unten reichen', () => {
        // `repeat(0, …)` ist ungültiges CSS: der Browser verwirft dann die ganze Vorlage.
        expect(zeige([]).style.gridTemplateRows).toBe('auto 1fr');
    });

    it('legt je Balkenspur eine eigene Zeile an', () => {
        expect(zeige([urlaub]).style.gridTemplateRows).toBe('auto 1.625rem 1fr');
    });
});

/** Dummy-Daten (DSGVO): nur Mustermann-Namen. */
const frist: Termin = {
    id: 50, titel: 'Rückmeldung: Max Mustermann – Carport', beschreibung: null, datum: '2026-10-07', startZeit: null, endeZeit: null,
    ganztaegig: true, farbe: null, projektId: null, projektName: null, kundeId: null, kundeName: null, lieferantId: null, lieferantName: null,
    anfrageId: 9, anfrageBetreff: 'Carport', erstellerId: null, erstellerName: null, teilnehmer: [], art: 'ANFRAGE_FRIST',
    erledigtAm: '2026-10-06T10:00:00',
};

describe('MonatsWoche: Chips für Geburtstage und Website-Anfragen', () => {
    it('zeigt Geburtstag und erledigte Website-Anfrage als Chips; ein Klick öffnet das Panel', () => {
        const onOeffnen = vi.fn();
        const eintraege: DetailEintrag[] = [
            { art: 'GEBURTSTAG', geburtstag: { datum: '2026-10-07', art: 'KUNDE', name: 'Erika Musterfrau', firma: null, mitarbeiterId: null, kundeId: 7, lieferantId: null } },
            { art: 'ANFRAGE_FRIST', termin: frist },
        ];
        render(
            <MonatsWoche tage={TAGE} monat="2026-10" heute="2026-10-07" gewaehlt="2026-10-07" bloecke={[]}
                termine={new Map([['2026-10-07', eintraege]])} feiertage={new Map()} onOeffnen={onOeffnen} onTagZeigen={vi.fn()} onNeu={vi.fn()} />,
        );
        fireEvent.click(screen.getByRole('button', { name: 'Erika Musterfrau, Geburtstag' }));
        expect(onOeffnen).toHaveBeenCalledWith(eintraege[0]);

        const fristChip = screen.getByRole('button', { name: 'Rückmeldung: Max Mustermann – Carport, Website-Anfrage, erledigt' });
        expect(fristChip.className).toContain('line-through');
        fireEvent.click(fristChip);
        expect(onOeffnen).toHaveBeenCalledWith(eintraege[1]);
    });
});
