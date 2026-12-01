import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { DokumentHierarchie } from './DokumentHierarchie';
import { ToastProvider } from './ui/toast';
import type { AusgangsGeschaeftsDokument, AusgangsGeschaeftsDokumentTyp } from '../types';

const mockFetch = vi.fn();
global.fetch = mockFetch as unknown as typeof fetch;

function dok(
    id: number,
    typ: AusgangsGeschaeftsDokumentTyp,
    dokumentNummer: string,
    vorgaengerId?: number
): AusgangsGeschaeftsDokument {
    return {
        id,
        dokumentNummer,
        typ,
        datum: '2026-01-15',
        betreff: 'Carport Musterstraße',
        betragNetto: 10000,
        gebucht: false,
        storniert: false,
        bearbeitbar: true,
        vorgaengerId,
    } as AusgangsGeschaeftsDokument;
}

function renderBaum(
    dokumente: AusgangsGeschaeftsDokument[],
    kontext: { projektId?: number; anfrageId?: number } = { projektId: 158 }
) {
    return render(
        <ToastProvider>
            <DokumentHierarchie
                ausgangsDokumente={dokumente}
                {...kontext}
                onRefresh={vi.fn()}
            />
        </ToastProvider>
    );
}

/** Öffnet das Aktionsmenü des Dokuments über einen Klick auf dessen Karte. */
async function oeffneAktionsmenue(dokumentNummer: string) {
    fireEvent.click(screen.getByText(dokumentNummer));
    await waitFor(() => expect(screen.getByText('Öffnen (neuer Tab)')).toBeInTheDocument());
}

/**
 * In der Anfrage entstehen keine Folgedokumente: Auftragsbestätigung und Rechnungen
 * gibt es nur im Projekt (bzw. die AB automatisch bei digitaler Angebotsannahme).
 */
describe('DokumentHierarchie – keine Folgedokumente in der Anfrage', () => {
    beforeEach(() => {
        mockFetch.mockReset();
        mockFetch.mockResolvedValue({ ok: true, json: () => Promise.resolve({}) } as unknown as Response);
    });

    it('bietet am Angebot weder Auftragsbestätigung noch Rechnung an', async () => {
        renderBaum([dok(1, 'ANGEBOT', '2026/01/00001')], { anfrageId: 42 });

        await oeffneAktionsmenue('2026/01/00001');

        expect(screen.queryByText('→ Auftragsbestätigung')).not.toBeInTheDocument();
        expect(screen.queryByText(/Rechnung erstellen/)).not.toBeInTheDocument();
    });
});

/**
 * Löschen gibt es nur für Entwürfe. Ein digital angenommenes Dokument ist verbindlich –
 * auch eine AB, deren automatischer Versand gescheitert ist (dann fehlt das Versanddatum).
 */
describe('DokumentHierarchie – Löschen nur bei Entwürfen', () => {
    beforeEach(() => {
        mockFetch.mockReset();
        mockFetch.mockResolvedValue({ ok: true, json: () => Promise.resolve({}) } as unknown as Response);
    });

    it('bietet Löschen beim Angebots-Entwurf an', async () => {
        renderBaum([dok(1, 'ANGEBOT', '2026/01/00001')]);

        await oeffneAktionsmenue('2026/01/00001');

        expect(screen.getByText('Löschen')).toBeInTheDocument();
    });

    it('bietet kein Löschen bei digital angenommener Auftragsbestätigung ohne Versanddatum', async () => {
        renderBaum([
            dok(1, 'ANGEBOT', '2026/01/00001'),
            { ...dok(2, 'AUFTRAGSBESTAETIGUNG', '2026/01/00002', 1), digitalAngenommen: true },
        ]);

        await oeffneAktionsmenue('2026/01/00002');

        expect(screen.queryByText('Löschen')).not.toBeInTheDocument();
    });

    it('bietet kein Löschen bei versandtem Angebot', async () => {
        renderBaum([{ ...dok(1, 'ANGEBOT', '2026/01/00001'), versandDatum: '2026-01-16' }]);

        await oeffneAktionsmenue('2026/01/00001');

        expect(screen.queryByText('Löschen')).not.toBeInTheDocument();
    });
});

/**
 * Issue #262: Eine direkt angelegte, später stornierte Rechnung darf den Vorgang nicht
 * blockieren — sonst lässt sich keine neue Rechnung mehr anlegen.
 */
describe('DokumentHierarchie – stornierte Basisdokumente', () => {
    beforeEach(() => {
        mockFetch.mockReset();
        mockFetch.mockResolvedValue({ ok: true, json: () => Promise.resolve({}) } as unknown as Response);
    });

    it('lässt "Dokument erstellen" nach Storno der einzigen Rechnung wieder zu', () => {
        const rechnung = { ...dok(1, 'RECHNUNG', '2026/01/00001'), gebucht: true, storniert: true };
        renderBaum([rechnung, { ...dok(2, 'STORNO', 'ST-2026/01/00002', 1), gebucht: true }]);

        expect(screen.getByRole('button', { name: /Dokument erstellen/ })).toBeEnabled();
    });

    it('sperrt "Dokument erstellen", solange eine aktive Rechnung ohne Vorgänger existiert', () => {
        renderBaum([{ ...dok(1, 'RECHNUNG', '2026/01/00001'), gebucht: true }]);

        expect(screen.getByRole('button', { name: /Dokument erstellen/ })).toBeDisabled();
    });
});

/** Neue Rechnung aus einer stornierten Rechnung, im Anfrage-Kontext (Dummy-Nummern). */
describe('DokumentHierarchie – stornierte Rechnung als Vorlage', () => {
    beforeEach(() => {
        mockFetch.mockReset();
        mockFetch.mockResolvedValue({ ok: true, json: () => Promise.resolve({}) } as unknown as Response);
    });

    it('bietet an der stornierten Rechnung „Als neue Rechnung übernehmen“ an und öffnet den Entwurf mit Anfrage-Bezug', async () => {
        const open = vi.spyOn(window, 'open').mockReturnValue({} as Window);
        const storniert = { ...dok(14, 'RECHNUNG', 'RE-2026-014'), gebucht: true, storniert: true };
        renderBaum([storniert], { anfrageId: 3 });
        mockFetch.mockImplementation((url: string) => Promise.resolve(url.endsWith('/neu-aus-storno')
            ? new Response(JSON.stringify({ id: 20, dokumentNummer: 'RE-2026-020', typ: 'RECHNUNG' }), { status: 200 })
            : { ok: true, json: () => Promise.resolve({}) } as unknown as Response));

        await oeffneAktionsmenue('RE-2026-014');
        fireEvent.click(screen.getByRole('button', { name: 'Als neue Rechnung übernehmen' }));

        await waitFor(() => expect(open).toHaveBeenCalledWith('/dokument-editor?anfrageId=3&dokumentId=20', '_blank'));
        open.mockRestore();
    });

    it('zeigt „Ersetzt durch“ an der stornierten und „Ersatz für“ an der neuen Rechnung', () => {
        renderBaum([
            { ...dok(14, 'RECHNUNG', 'RE-2026-014'), gebucht: true, storniert: true, ersetztDurchId: 20, ersetztDurchNummer: 'RE-2026-020' },
            { ...dok(20, 'RECHNUNG', 'RE-2026-020'), ersatzFuerId: 14, ersatzFuerNummer: 'RE-2026-014' },
        ], { anfrageId: 3 });

        expect(screen.getByText('Ersetzt durch')).toBeInTheDocument();
        expect(screen.getByText('Ersatz für')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'RE-2026-020 im Editor öffnen' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'RE-2026-014 im Editor öffnen' })).toBeInTheDocument();
    });

    it('lässt „Ersetzt durch“ an der stornierten Karte voll deckend (nicht im verblassten Inhalt)', () => {
        renderBaum([
            { ...dok(14, 'RECHNUNG', 'RE-2026-014'), gebucht: true, storniert: true, ersetztDurchId: 20, ersetztDurchNummer: 'RE-2026-020' },
        ], { anfrageId: 3 });

        expect(screen.getByText('RE-2026-014').closest('[class*="opacity-"]')).not.toBeNull();
        expect(screen.getByRole('button', { name: 'RE-2026-020 im Editor öffnen' }).closest('[class*="opacity-"]')).toBeNull();
    });

    it('bietet die neue Rechnung auch an der Stornorechnung an und schickt deren ID', async () => {
        const open = vi.spyOn(window, 'open').mockReturnValue({} as Window);
        const original = { ...dok(14, 'RECHNUNG', 'RE-2026-014'), gebucht: true, storniert: true };
        const storno = { ...dok(15, 'STORNO', 'ST-2026-001', 14), gebucht: true };
        renderBaum([original, storno], { anfrageId: 3 });
        mockFetch.mockImplementation((url: string) => Promise.resolve(url.endsWith('/neu-aus-storno')
            ? new Response(JSON.stringify({ id: 20, dokumentNummer: 'RE-2026-020', typ: 'RECHNUNG' }), { status: 200 })
            : { ok: true, json: () => Promise.resolve({}) } as unknown as Response));

        await oeffneAktionsmenue('ST-2026-001');
        fireEvent.click(screen.getByRole('button', { name: 'Als neue Rechnung übernehmen' }));

        await waitFor(() => expect(open).toHaveBeenCalledWith('/dokument-editor?anfrageId=3&dokumentId=20', '_blank'));
        expect(mockFetch).toHaveBeenCalledWith('/api/ausgangs-dokumente/15/neu-aus-storno', { method: 'POST' });
        open.mockRestore();
    });

    it('bietet am Storno einer Gutschrift keine neue Rechnung an', async () => {
        renderBaum([
            { ...dok(16, 'GUTSCHRIFT', 'GU-2026-002'), gebucht: true, storniert: true },
            { ...dok(17, 'STORNO', 'ST-2026-002', 16), gebucht: true },
        ], { anfrageId: 3 });

        await oeffneAktionsmenue('ST-2026-002');
        expect(screen.queryByRole('button', { name: 'Als neue Rechnung übernehmen' })).not.toBeInTheDocument();
    });

    it('zeigt „Ersetzt durch“ auch an der Stornorechnung', () => {
        renderBaum([
            { ...dok(14, 'RECHNUNG', 'RE-2026-014'), gebucht: true, storniert: true, ersetztDurchId: 20, ersetztDurchNummer: 'RE-2026-020' },
            { ...dok(15, 'STORNO', 'ST-2026-001', 14), gebucht: true, ersetztDurchId: 20, ersetztDurchNummer: 'RE-2026-020' },
        ], { anfrageId: 3 });

        const knoepfe = screen.getAllByRole('button', { name: 'RE-2026-020 im Editor öffnen' });
        expect(knoepfe).toHaveLength(2);
        for (const knopf of knoepfe) expect(knopf.closest('[class*="opacity-"]')).toBeNull();
    });
});
