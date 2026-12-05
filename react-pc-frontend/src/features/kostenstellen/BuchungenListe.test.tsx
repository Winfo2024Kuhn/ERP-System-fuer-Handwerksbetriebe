import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { BuchungenListe } from './BuchungenListe';
import { testBuchung, testFilter } from './testDaten';
import type { Buchung } from './auswertungApi';
import type { DetailFilter } from './adresse';

vi.mock('../../components/DocumentPreviewModal', () => ({
    default: ({ doc, isPdf, onClose }: { doc: { url: string; title: string }; isPdf?: boolean; onClose: () => void }) => (
        <div data-testid="pdf-vorschau" data-url={doc.url} data-pdf={String(isPdf)}>{doc.title}<button onClick={onClose}>zu</button></div>
    ),
}));
vi.mock('../../components/ui/image-viewer', () => ({
    ImageViewer: ({ src, alt }: { src: string; alt?: string }) => <div data-testid="bild-vorschau" data-url={src}>{alt}</div>,
}));

interface Optionen { eintraege?: Buchung[]; laedt?: boolean; fehler?: string | null; filter?: DetailFilter; hatFilter?: boolean }

function zeige({ eintraege = [], laedt = false, fehler = null, filter = testFilter(), hatFilter = false }: Optionen = {}) {
    const onErneut = vi.fn();
    const onFilterZuruecksetzen = vi.fn();
    render(
        <MemoryRouter>
            <BuchungenListe
                eintraege={eintraege} laedt={laedt} fehler={fehler} filter={filter} hatFilter={hatFilter}
                onErneut={onErneut} onFilterZuruecksetzen={onFilterZuruecksetzen}
            />
        </MemoryRouter>,
    );
    return { onErneut, onFilterZuruecksetzen };
}

describe('BuchungenListe: Zustände', () => {
    it('zeigt beim Laden Platzhalter-Zeilen', () => {
        zeige({ laedt: true });
        expect(screen.getByRole('status', { name: 'Buchungen werden geladen' })).toBeInTheDocument();
    });

    it('nennt im Leer-Zustand den Zeitraum', () => {
        zeige({ filter: testFilter({ jahr: 2026, monat: 3 }) });
        expect(screen.getByText('Keine Buchungen in März 2026.')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Filter zurücksetzen' })).not.toBeInTheDocument();
    });

    it('nennt bei einer Suche ohne Treffer den Suchbegriff und bietet „Filter zurücksetzen“ an', () => {
        const { onFilterZuruecksetzen } = zeige({ filter: testFilter({ suche: 'Reifen' }), hatFilter: true });
        expect(screen.getByText('Keine Treffer für „Reifen“.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Filter zurücksetzen' }));
        expect(onFilterZuruecksetzen).toHaveBeenCalled();
    });

    it('sagt bei anderen Filtern ohne Treffer, dass nichts zum Filter passt', () => {
        zeige({ filter: testFilter({ quelle: 'BELEG' }), hatFilter: true });
        expect(screen.getByText('Keine Buchungen passen zum Filter.')).toBeInTheDocument();
    });

    it('zeigt einen Fehler mit „Erneut versuchen“ statt einer leeren Liste', () => {
        const { onErneut } = zeige({ fehler: 'Die Buchungen konnten nicht geladen werden.' });
        expect(screen.getByRole('alert')).toHaveTextContent('Die Buchungen konnten nicht geladen werden.');
        expect(screen.queryByText(/Keine Buchungen/)).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(onErneut).toHaveBeenCalled();
    });
});

describe('BuchungenListe: Zeilen', () => {
    it('zeigt Datum, Lieferant, Nummer, Beschreibung, Art und Betrag netto', () => {
        zeige({ eintraege: [testBuchung()] });
        const zeile = screen.getByRole('listitem');
        expect(within(zeile).getByText('14.03.2026')).toBeInTheDocument();
        expect(within(zeile).getByText('Muster GmbH')).toBeInTheDocument();
        expect(within(zeile).getByText('RE-4711')).toBeInTheDocument();
        expect(within(zeile).getByText('Winterreifen')).toHaveAttribute('title', 'Winterreifen');
        expect(within(zeile).getByText('Lieferantenrechnung')).toBeInTheDocument();
        expect(within(zeile).getByText('300,00 €')).toBeInTheDocument();
        expect(within(zeile).getByText('netto')).toBeInTheDocument();
        expect(within(zeile).queryByText(/%/)).not.toBeInTheDocument();
    });

    it('zeigt bei Verteilung über Jahre den Jahresanteil als Hauptbetrag und die Laufzeit dazu', () => {
        zeige({ eintraege: [testBuchung({ betrag: 300, betragImZeitraum: 100, streckungJahre: 3, streckungStartJahr: 2025, prozent: 50 })] });
        expect(screen.getByText('100,00 €')).toBeInTheDocument();
        expect(screen.getByText('verteilt über 3 Jahre (2025–2027), Rechnung 300,00 €')).toBeInTheDocument();
        expect(screen.getByText('netto · 50 %')).toBeInTheDocument();
    });

    it('füllt fehlende Angaben mit Klartext', () => {
        zeige({ eintraege: [testBuchung({ quelle: 'BELEG_DIREKT', datum: null, lieferantId: null, lieferantName: null, nummer: null, beschreibung: null, prozent: null, belegId: 77 })] });
        expect(screen.getByText('ohne Datum')).toBeInTheDocument();
        expect(screen.getByText('Ohne Lieferant')).toBeInTheDocument();
        expect(screen.getByText('Beleg & Kasse')).toBeInTheDocument();
        expect(screen.getByText('netto · fester Betrag')).toBeInTheDocument();
    });

    it('zeigt HTML in Lieferant und Beschreibung als Text und führt nichts aus', () => {
        const boese = '<img src=x onerror=alert(1)>';
        zeige({ eintraege: [testBuchung({ lieferantName: boese, beschreibung: boese, nummer: '<script>alert(1)</script>' })] });
        expect(screen.getAllByText(boese)).toHaveLength(2);
        expect(screen.getByText('<script>alert(1)</script>')).toBeInTheDocument();
        expect(document.querySelector('img, script')).toBeNull();
    });

    it('verlinkt zum Ursprung: Lieferant bzw. Beleg', () => {
        zeige({ eintraege: [
            testBuchung(),
            testBuchung({ schluessel: 'BELEG_DIREKT-77', quelle: 'BELEG_DIREKT', belegId: 77, lieferantId: null }),
        ] });
        expect(screen.getByRole('link', { name: /Zum Lieferanten/ })).toHaveAttribute('href', '/lieferanten?lieferantId=5&tab=dokumente');
        expect(screen.getByRole('link', { name: /Zum Beleg/ })).toHaveAttribute('href', '/belege-kasse?belegId=77');
    });
});

describe('BuchungenListe: Vorschau', () => {
    it('öffnet ein PDF in der gemeinsamen Dokumentvorschau und schließt sie wieder', () => {
        zeige({ eintraege: [testBuchung()] });
        fireEvent.click(screen.getByRole('button', { name: /Muster GmbH/ }));
        const vorschau = screen.getByTestId('pdf-vorschau');
        expect(vorschau).toHaveAttribute('data-url', '/api/lieferant-dokumente/812/download');
        expect(vorschau).toHaveAttribute('data-pdf', 'true');
        expect(vorschau).toHaveTextContent('rechnung.pdf');
        expect(screen.queryByTestId('bild-vorschau')).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'zu' }));
        expect(screen.queryByTestId('pdf-vorschau')).not.toBeInTheDocument();
    });

    it('öffnet ein Bild im gemeinsamen Bildbetrachter', () => {
        zeige({ eintraege: [testBuchung({ dateiUrl: '/api/buchhaltung/belege/77/datei', dateiName: 'kassenzettel.jpg', mimeType: 'image/jpeg' })] });
        fireEvent.click(screen.getByRole('button', { name: /Muster GmbH/ }));
        expect(screen.getByTestId('bild-vorschau')).toHaveAttribute('data-url', '/api/buchhaltung/belege/77/datei');
        expect(screen.getByTestId('bild-vorschau')).toHaveTextContent('kassenzettel.jpg');
        expect(screen.queryByTestId('pdf-vorschau')).not.toBeInTheDocument();
    });

    it('zeigt andere Dateien im Dokumentfenster ohne PDF-Anzeige', () => {
        zeige({ eintraege: [testBuchung({ dateiName: 'tabelle.xlsx', mimeType: 'application/vnd.ms-excel' })] });
        fireEvent.click(screen.getByRole('button', { name: /Muster GmbH/ }));
        expect(screen.getByTestId('pdf-vorschau')).toHaveAttribute('data-pdf', 'false');
    });

    it('macht Zeilen ohne Datei nicht klickbar und sagt „keine Datei“', () => {
        zeige({ eintraege: [testBuchung({ dateiUrl: null, dateiName: null, mimeType: null })] });
        expect(screen.queryByRole('button', { name: /Muster GmbH/ })).not.toBeInTheDocument();
        expect(screen.getByText('keine Datei')).toBeInTheDocument();
    });
});
