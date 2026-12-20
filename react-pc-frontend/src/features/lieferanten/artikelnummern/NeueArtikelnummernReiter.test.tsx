import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { NeueArtikelnummernReiter } from './NeueArtikelnummernReiter';
import type { OffeneArtikelnummer } from './offeneArtikelnummern';
import type { OffeneArtikelnummernListe } from './useOffeneArtikelnummern';

vi.mock('./ArtikelWaehlenDialog', () => ({
    ArtikelWaehlenDialog: ({ offen, nummer, onWaehlen }: { offen: boolean; nummer: string; onWaehlen: (a: { id: number }) => void }) =>
        offen ? <div role="dialog" aria-label={`Artikel für Nr. ${nummer} wählen`}><button onClick={() => onWaehlen({ id: 55 })}>Testartikel nehmen</button></div> : null,
}));

const MIT_VORSCHLAG: OffeneArtikelnummer = {
    externeArtikelnummer: 'W-4711', bezeichnung: 'Sechskantschraube M8 x 40', einzelpreis: 12.34, preiseinheit: '100 Stk',
    mengeneinheit: 'Stk', belegnummer: 'RE-2026-100', belegDatum: '2026-11-03', dokumentId: 9, anzahlBelege: 2,
    vorschlag: { artikelId: 4, artikelName: 'Schraube M8 x 40', bisherigeArtikelnummer: 'W-0815', aktuellerPreis: 11.9, verrechnungseinheit: 'Stk' },
};
const OHNE_VORSCHLAG: OffeneArtikelnummer = { ...MIT_VORSCHLAG, externeArtikelnummer: 'K-99', bezeichnung: 'Flachstahl 40 x 5', vorschlag: null };

function liste(teil: Partial<OffeneArtikelnummernListe> = {}): OffeneArtikelnummernListe {
    return {
        eintraege: [MIT_VORSCHLAG, OHNE_VORSCHLAG], gesamt: 2, laedt: false, laedtMehr: false, fehler: null,
        mehrLaden: vi.fn(), neuLaden: vi.fn(), sendet: null, keinRecht: false,
        zuordnen: vi.fn().mockResolvedValue(true), ignorieren: vi.fn().mockResolvedValue(undefined),
        ...teil,
    };
}

const zeile = (nummer: string) => screen.getByRole('listitem', { name: `Nr. ${nummer}` });

describe('NeueArtikelnummernReiter', () => {
    it('zeigt Nummer, Bezeichnung, Preis, Beleg und Vorschlag', () => {
        render(<NeueArtikelnummernReiter liste={liste()} />);
        const z = zeile('W-4711');
        expect(within(z).getByText('Sechskantschraube M8 x 40')).toBeVisible();
        expect(within(z).getByText(/12,34.*je 100 Stk/)).toBeVisible();
        expect(within(z).getByText('RE-2026-100 vom 03.11.2026 · in 2 Belegen')).toBeVisible();
        expect(within(z).getByText('Passt zu: Schraube M8 x 40 (bisher Nr. W-0815)')).toBeVisible();
        expect(screen.getByRole('heading', { name: 'Neue Artikelnummern zuordnen' })).toBeVisible();
        expect(screen.getByRole('button', { name: /Neue Artikelnummern/ })).toBeVisible();
    });

    it('ordnet den vorgeschlagenen Artikel zu', async () => {
        const l = liste();
        render(<NeueArtikelnummernReiter liste={l} />);
        await userEvent.click(within(zeile('W-4711')).getByRole('button', { name: 'Zuordnen' }));
        expect(l.zuordnen).toHaveBeenCalledWith(MIT_VORSCHLAG, 4);
    });

    it('bietet ohne Vorschlag nur die Auswahl an und ordnet den gewählten Artikel zu', async () => {
        const l = liste();
        render(<NeueArtikelnummernReiter liste={l} />);
        const z = zeile('K-99');
        expect(within(z).queryByRole('button', { name: 'Zuordnen' })).toBeNull();
        expect(within(z).getByText('Kein passender Artikel gefunden.')).toBeVisible();
        await userEvent.click(within(z).getByRole('button', { name: 'Artikel wählen …' }));
        await userEvent.click(screen.getByRole('button', { name: 'Testartikel nehmen' }));
        expect(l.zuordnen).toHaveBeenCalledWith(OHNE_VORSCHLAG, 55);
        expect(screen.queryByRole('dialog')).toBeNull();
    });

    it('lässt den Auswahl-Dialog offen, wenn das Zuordnen scheitert', async () => {
        const l = liste({ zuordnen: vi.fn().mockResolvedValue(false) });
        render(<NeueArtikelnummernReiter liste={l} />);
        await userEvent.click(within(zeile('W-4711')).getByRole('button', { name: 'Anderen Artikel wählen …' }));
        await userEvent.click(screen.getByRole('button', { name: 'Testartikel nehmen' }));
        expect(screen.getByRole('dialog', { name: 'Artikel für Nr. W-4711 wählen' })).toBeVisible();
    });

    it('ignoriert eine Nummer', async () => {
        const l = liste();
        render(<NeueArtikelnummernReiter liste={l} />);
        await userEvent.click(within(zeile('K-99')).getByRole('button', { name: 'Ignorieren' }));
        expect(l.ignorieren).toHaveBeenCalledWith(OHNE_VORSCHLAG);
    });

    it('sperrt die Knöpfe der Zeile, die gerade gesendet wird', () => {
        render(<NeueArtikelnummernReiter liste={liste({ sendet: 'W-4711' })} />);
        for (const knopf of within(zeile('W-4711')).getAllByRole('button')) expect(knopf).toBeDisabled();
        for (const knopf of within(zeile('K-99')).getAllByRole('button')) expect(knopf).toBeEnabled();
    });

    it('zeigt beim ersten Laden einen Platzhalter', () => {
        render(<NeueArtikelnummernReiter liste={liste({ eintraege: [], gesamt: 0, laedt: true })} />);
        expect(screen.getByRole('status', { name: 'Neue Artikelnummern werden geladen' })).toBeInTheDocument();
    });

    it('zeigt einen Ladefehler mit „Erneut versuchen“', async () => {
        const l = liste({ eintraege: [], gesamt: 0, fehler: 'Neue Artikelnummern konnten nicht geladen werden.' });
        render(<NeueArtikelnummernReiter liste={l} />);
        expect(screen.getByText('Neue Artikelnummern konnten nicht geladen werden.')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(l.neuLaden).toHaveBeenCalled();
    });

    it('lädt weitere Einträge nach', async () => {
        const l = liste({ gesamt: 30 });
        render(<NeueArtikelnummernReiter liste={l} />);
        expect(screen.getByText('2 von 30 angezeigt')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        expect(l.mehrLaden).toHaveBeenCalled();
    });

    it('meldet, wenn alles zugeordnet ist', () => {
        render(<NeueArtikelnummernReiter liste={liste({ eintraege: [], gesamt: 0 })} />);
        expect(screen.getByText('Alle Artikelnummern sind zugeordnet.')).toBeVisible();
    });
});
