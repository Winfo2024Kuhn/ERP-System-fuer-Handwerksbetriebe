import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { KettenLinie, type KettenLinieProps } from './KettenLinie';
import type { KettenLinienDokument } from './kettenLinieLogik';
import { vergissDokumentPositionen } from './dokumentPositionen';

function dok(id: number, typ: KettenLinienDokument['typ'], nummer: string, datum: string | null, extra: Partial<KettenLinienDokument> = {}): KettenLinienDokument {
    return {
        id, typ, dokumentNummer: nummer, dokumentDatum: datum, betragBrutto: null, liefertermin: null,
        dateiname: `${nummer}.pdf`, pdfUrl: `/pdf/${nummer}`, ...extra,
    };
}

// Krönlein-Beispiel mit Dummy-Nummern
const AB = dok(1, 'AUFTRAGSBESTAETIGUNG', 'AB-55', '2026-03-14', { betragBrutto: 1250, liefertermin: '2026-03-25' });
const LS1 = dok(2, 'LIEFERSCHEIN', 'LS-1', '2026-03-20');
const LS2 = dok(3, 'LIEFERSCHEIN', 'LS-2', '2026-03-27');
const WZ = dok(4, 'WERKSTOFFZEUGNIS', '4107891', null, { eingangsDatum: '2026-03-20' });
const RE = dok(5, 'RECHNUNG', 'R-900', '2026-04-02', { betragBrutto: 1250 });
const VERBINDUNGEN = [{ vonId: 2, zuId: 1 }, { vonId: 3, zuId: 1 }, { vonId: 4, zuId: 2 }, { vonId: 5, zuId: 3 }];

function zeige(props: Partial<KettenLinieProps> = {}, mitProvidern = true) {
    const onOpenPdf = vi.fn();
    const linie = (
        <KettenLinie
            dokumente={[RE, LS2, WZ, AB, LS1]}
            verbindungen={VERBINDUNGEN}
            onOpenPdf={onOpenPdf}
            {...props}
        />
    );
    render(mitProvidern ? <ToastProvider><ConfirmProvider>{linie}</ConfirmProvider></ToastProvider> : linie);
    return { onOpenPdf };
}

const zeilenTexte = () => within(screen.getByTestId('ketten-linie')).getAllByRole('listitem').map(z => z.textContent ?? '');

describe('KettenLinie', () => {
    beforeEach(() => {
        vergissDokumentPositionen();
        vi.stubGlobal('fetch', vi.fn());
    });
    afterEach(() => vi.unstubAllGlobals());

    it('zeigt alle Belege auf einer Linie, Zeugnis unter seinem Lieferschein, und öffnet das PDF', async () => {
        const { onOpenPdf } = zeige();
        expect(screen.getByRole('list', { name: 'Belege der Kette' })).toBeInTheDocument();
        expect(zeilenTexte()).toEqual([
            expect.stringContaining('AB-55'),
            expect.stringContaining('LS-1'),
            expect.stringContaining('4107891'),
            expect.stringContaining('LS-2'),
            expect.stringContaining('R-900'),
        ]);
        // Liefertermin bei der AB, Betrag rechts
        expect(screen.getByText(/Liefertermin 25\.0?3\.2026/)).toBeInTheDocument();
        expect(screen.getAllByText('1.250,00 €')).toHaveLength(2);
        expect(screen.getAllByText('1.250,00 €')[0]).toHaveAttribute('title', 'Betrag brutto');

        // Eine gerade Linie: fünf Punkte, eine Rechnung hervorgehoben, keine gestrichelten Stücke
        const linie = screen.getByTestId('ketten-linie');
        expect(linie.querySelectorAll('[data-punkt]')).toHaveLength(5);
        expect(linie.querySelectorAll('[data-punkt="rechnung"]')).toHaveLength(1);
        expect(linie.querySelector('[data-punkt="rechnung"]')).toHaveClass('bg-emerald-500');
        expect(linie.querySelector('[data-punkt="beleg"]')).toHaveClass('border-rose-500');
        // 5 Punkte → 4 Abstände, je ein Stück unten und oben
        expect(linie.querySelectorAll('[data-linie="durchgehend"]')).toHaveLength(8);
        expect(linie.querySelectorAll('[data-linie="gestrichelt"]')).toHaveLength(0);

        await userEvent.click(screen.getByRole('button', { name: /^Lieferschein LS-2 \d/ }));
        expect(onOpenPdf).toHaveBeenCalledWith('/pdf/LS-2', 'LS-2');
    });

    it('zeigt das Eingangsdatum mit Hinweis, wenn kein Dokumentdatum erkannt wurde', () => {
        zeige({ dokumente: [WZ] });
        const hinweis = screen.getByText('Eingang');
        expect(hinweis.parentElement).toHaveAttribute('title', 'Kein Dokumentdatum erkannt – Eingangsdatum');
        expect(hinweis.parentElement?.textContent).toMatch(/20\.0?3\.2026/);
    });

    it('zeigt abgelegte Belege gedämpft mit Hinweis und öffnet sie trotzdem', async () => {
        const versteckt = dok(9, 'RECHNUNG', 'RE-9', '2026-09-02', { ausgeblendet: true });
        const versteckterLs = dok(8, 'LIEFERSCHEIN', 'LS-8', '2026-09-01', { ausgeblendet: true });
        const { onOpenPdf } = zeige({ dokumente: [AB, versteckterLs, versteckt], verbindungen: [] });
        expect(screen.getAllByText('abgelegt')).toHaveLength(2);
        const linie = screen.getByTestId('ketten-linie');
        expect(linie.querySelector('[data-punkt="rechnung"]')).toHaveClass('bg-slate-300');
        expect(linie.querySelectorAll('[data-punkt="beleg"]')[1]).toHaveClass('border-slate-300');
        await userEvent.click(screen.getByRole('button', { name: /^Rechnung RE-9 \d/ }));
        expect(onOpenPdf).toHaveBeenCalledWith('/pdf/RE-9', 'RE-9');
    });

    it('sperrt Zeilen ohne Vorschau und nimmt sonst Dateiname oder Art als Titel', async () => {
        const ohneNummer = dok(6, 'SONSTIG', '', '2026-08-01', { dokumentNummer: null, dateiname: null, pdfUrl: '/pdf/x' });
        const { onOpenPdf } = zeige({ dokumente: [dok(7, 'LIEFERSCHEIN', 'LS-7', '2026-08-01', { pdfUrl: null }), ohneNummer], verbindungen: null });
        expect(screen.getByRole('button', { name: /^Lieferschein LS-7 \d/ })).toBeDisabled();
        expect(screen.getByRole('button', { name: /^Lieferschein LS-7 \d/ })).toHaveAttribute('title', 'Keine Vorschau vorhanden');
        await userEvent.click(screen.getByRole('button', { name: /^Sonstiges \d/ }));
        expect(onOpenPdf).toHaveBeenCalledWith('/pdf/x', 'Sonstiges');
    });

    it('ruft statt des PDFs den Zeilen-Klick auf und zeigt eine Zusatzzeile', async () => {
        const onZeileKlick = vi.fn();
        zeige({
            dokumente: [dok(7, 'LIEFERSCHEIN', 'LS-7', null, { pdfUrl: null })],
            onOpenPdf: undefined,
            onZeileKlick,
            zeilenZusatz: d => `Ref: REF-${d.id}`,
        }, false);
        const knopf = screen.getByRole('button', { name: /^Lieferschein LS-7/ });
        expect(knopf).toBeEnabled();
        expect(within(knopf).getByText('Ref: REF-7')).toBeInTheDocument();
        expect(within(knopf).getByText('–')).toBeInTheDocument();
        await userEvent.click(knopf);
        expect(onZeileKlick).toHaveBeenCalledWith(expect.objectContaining({ id: 7 }));
    });

    it('zeigt unlesbare Daten als Strich, lässt ungültige Beträge weg und dämpft abgelegte ABs', () => {
        zeige({
            dokumente: [
                dok(20, 'AUFTRAGSBESTAETIGUNG', 'AB-9', '2026-03-01', { ausgeblendet: true, liefertermin: '2026-03-10', betragBrutto: 50 }),
                dok(21, 'LIEFERSCHEIN', 'LS-9', 'kein Datum', { betragBrutto: Number.POSITIVE_INFINITY }),
            ],
            verbindungen: [],
        }, false);
        const ab = screen.getByText(/Liefertermin 10\.0?3\.2026/).closest('span[title]') as HTMLElement;
        expect(ab).not.toHaveClass('text-rose-600');
        expect(screen.getByText('50,00 €')).not.toHaveClass('font-medium');
        const ls = screen.getByRole('button', { name: /^Lieferschein LS-9/ });
        expect(within(ls).getByText('–')).toBeInTheDocument();
        expect(ls.textContent).not.toContain('€');
    });

    it('zeigt auf Wunsch den Nettobetrag', () => {
        zeige({ dokumente: [dok(7, 'RECHNUNG', 'RE-7', '2026-08-01', { betragBrutto: 119, betragNetto: 100 })], betrag: 'netto' }, false);
        expect(screen.getByText('100,00 €')).toHaveAttribute('title', 'Betrag netto');
        expect(screen.queryByText('119,00 €')).not.toBeInTheDocument();
    });

    it('nennt die Liste wie gewünscht und zeigt ohne Belege nichts', () => {
        zeige({ dokumente: [AB], listenName: 'Belege der Bestellung' }, false);
        expect(screen.getByRole('list', { name: 'Belege der Bestellung' })).toBeInTheDocument();
    });

    it('zeigt nichts ohne Belege', () => {
        zeige({ dokumente: [] }, false);
        expect(screen.queryByTestId('ketten-linie')).not.toBeInTheDocument();
    });

    describe('Artikelpositionen aufklappen', () => {
        const positionen = [
            { id: 1, positionNr: 1, positionsArt: 'WARE', externeArtikelnummer: 'ART-1', bezeichnung: 'Flachstahl 50x5', menge: 12, mengeneinheit: 'Stk',
                einzelpreis: 3.5, preiseinheit: null, gesamtpreisNetto: 42, projektId: null, projektName: null, kostenstelleId: null, kostenstelleName: null },
        ];

        it('klappt die Positionen unter der Zeile auf, ohne das PDF zu öffnen, und lädt nur einmal', async () => {
            vi.mocked(fetch).mockResolvedValue({ ok: true, status: 200, json: async () => ({ positionen }) } as Response);
            const { onOpenPdf } = zeige({ suchbegriff: 'flachstahl' });
            const knopf = screen.getByRole('button', { name: 'Positionen von Lieferschein LS-1 anzeigen' });
            expect(knopf).toHaveAttribute('aria-expanded', 'false');
            await userEvent.click(knopf);

            const zeile = knopf.closest('li') as HTMLElement;
            const tabelle = await within(zeile).findByRole('table', { name: 'Artikelpositionen' });
            expect(tabelle).toHaveTextContent('Flachstahl 50x5');
            expect(tabelle.closest('[id]')).toHaveAttribute('id', knopf.getAttribute('aria-controls'));
            expect(within(tabelle).getAllByRole('row')[1]).toHaveClass('bg-rose-50');
            expect(onOpenPdf).not.toHaveBeenCalled();
            expect(vi.mocked(fetch).mock.calls[0][0]).toBe('/api/bestellungen-uebersicht/positionen/2');
            // Linie läuft neben den Positionen weiter (unteres Stück reicht bis zum Zeilenende)
            expect(zeile.querySelector('[data-linie="durchgehend"]')).toBeInTheDocument();

            // Mehrere gleichzeitig offen
            await userEvent.click(screen.getByRole('button', { name: 'Positionen von Rechnung R-900 anzeigen' }));
            await waitFor(() => expect(screen.getAllByRole('table', { name: 'Artikelpositionen' })).toHaveLength(2));

            await userEvent.click(screen.getByRole('button', { name: 'Positionen von Lieferschein LS-1 ausblenden' }));
            expect(within(zeile).queryByRole('table')).not.toBeInTheDocument();
            await userEvent.click(screen.getByRole('button', { name: 'Positionen von Lieferschein LS-1 anzeigen' }));
            expect(within(zeile).getByRole('table', { name: 'Artikelpositionen' })).toBeInTheDocument();
            expect(fetch).toHaveBeenCalledTimes(2);
        });

        it('zeigt keinen Pfeil bei Sonstigem', () => {
            zeige({ dokumente: [AB, dok(10, 'SONSTIG', 'SO-1', '2026-03-30')], verbindungen: [] }, false);
            expect(screen.getByRole('button', { name: 'Positionen von Auftragsbestätigung AB-55 anzeigen' })).toBeInTheDocument();
            expect(screen.queryByRole('button', { name: /Positionen von Sonstiges/ })).not.toBeInTheDocument();
        });
    });

    it('zeigt mit onBearbeiten je Beleg einen Stift, der nur dieses Dokument öffnet', async () => {
        const onBearbeiten = vi.fn();
        const { onOpenPdf } = zeige({ onBearbeiten });

        await userEvent.click(screen.getByRole('button', { name: 'Lieferschein LS-2 bearbeiten' }));

        expect(onBearbeiten).toHaveBeenCalledWith(expect.objectContaining({ id: 3 }));
        expect(onOpenPdf).not.toHaveBeenCalled();
    });

    it('zeigt ohne onBearbeiten keinen Stift', () => {
        zeige();
        expect(screen.queryByRole('button', { name: /bearbeiten$/ })).not.toBeInTheDocument();
    });
});
