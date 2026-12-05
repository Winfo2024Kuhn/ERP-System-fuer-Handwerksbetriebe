import { useState } from 'react';
import { FileSearch, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { ImageViewer } from '../../components/ui/image-viewer';
import { VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { BuchungZeile } from './BuchungZeile';
import { vorschauArt } from './buchungFormat';
import { zeitraumText } from './zeitraum';
import { SUCHE_MIN_ZEICHEN, type Buchung } from './auswertungApi';
import type { DetailFilter } from './adresse';

interface Props {
    eintraege: Buchung[];
    laedt: boolean;
    fehler: string | null;
    filter: DetailFilter;
    /** Ist außer dem Zeitraum etwas gefiltert (Suche, Lieferant, Art)? */
    hatFilter: boolean;
    onErneut: () => void;
    onFilterZuruecksetzen: () => void;
}

/** Text des Leer-Zustands: nennt den Suchbegriff, sonst den Filter, sonst den Zeitraum. */
function leerText(filter: DetailFilter, hatFilter: boolean): string {
    if (filter.suche.trim().length >= SUCHE_MIN_ZEICHEN) return `Keine Treffer für „${filter.suche.trim()}“.`;
    if (hatFilter) return 'Keine Buchungen passen zum Filter.';
    return filter.jahr === null ? 'Noch keine Buchungen.' : `Keine Buchungen in ${zeitraumText(filter.jahr, filter.monat)}.`;
}

/** Vorschau wie im restlichen Programm: Bilder im Bildbetrachter, PDFs und anderes im Dokumentfenster. */
function BuchungVorschau({ buchung, onClose }: { buchung: Buchung; onClose: () => void }) {
    const art = vorschauArt(buchung);
    if (!art || !buchung.dateiUrl) return null;
    const titel = buchung.dateiName || buchung.nummer || 'Beleg';
    if (art === 'bild') return <ImageViewer src={buchung.dateiUrl} alt={titel} onClose={onClose} />;
    return <DocumentPreviewModal doc={{ url: buchung.dateiUrl, title: titel }} isPdf={art === 'pdf'} onClose={onClose} />;
}

/** Zeilen der Buchungsliste samt Laden, Fehler, Leer-Zustand und Vorschau. */
export function BuchungenListe({ eintraege, laedt, fehler, filter, hatFilter, onErneut, onFilterZuruecksetzen }: Props) {
    const [vorschau, setVorschau] = useState<Buchung | null>(null);

    if (laedt && eintraege.length === 0) {
        return (
            <div role="status" aria-label="Buchungen werden geladen" className="divide-y divide-slate-100 motion-safe:animate-pulse">
                {Array.from({ length: 5 }, (_, i) => (
                    <div key={i} className="flex items-center gap-4 px-4 py-4">
                        <span className="h-4 w-20 rounded bg-slate-200" />
                        <span className="h-4 flex-1 rounded bg-slate-100" />
                        <span className="h-4 w-24 rounded bg-slate-200" />
                    </div>
                ))}
            </div>
        );
    }
    if (fehler && eintraege.length === 0) {
        return <div role="alert" className="flex justify-center px-4 py-10"><VerbindungsHinweis text={fehler} onErneut={onErneut} /></div>;
    }
    if (eintraege.length === 0) {
        return (
            <div className="flex flex-col items-center gap-3 px-4 py-10 text-center">
                <FileSearch className="h-8 w-8 text-slate-400" aria-hidden="true" />
                <p className="font-medium text-slate-800">{leerText(filter, hatFilter)}</p>
                {hatFilter && (
                    <Button variant="outline" size="sm" onClick={onFilterZuruecksetzen}>
                        <X className="h-4 w-4" aria-hidden="true" />
                        Filter zurücksetzen
                    </Button>
                )}
            </div>
        );
    }
    return (
        <>
            <ul className="divide-y divide-slate-100">
                {eintraege.map(buchung => <BuchungZeile key={buchung.schluessel} buchung={buchung} onVorschau={setVorschau} />)}
            </ul>
            {vorschau && <BuchungVorschau buchung={vorschau} onClose={() => setVorschau(null)} />}
        </>
    );
}
