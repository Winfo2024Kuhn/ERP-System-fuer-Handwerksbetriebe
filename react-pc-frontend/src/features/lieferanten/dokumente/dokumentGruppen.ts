/**
 * Suche, Ketten-Bildung und Sortierung im Lieferanten-Reiter „Dokumente“.
 * Reine Funktionen ohne React.
 */
import type { LieferantDokument, LieferantDokumentenKette } from '../../../types';
import { alsKettenTyp, ordneKettenLinie, type KettenLinienDokument, type KettenVerbindung } from '../../bestellungen/kettenLinieLogik';
import { formatDatum } from '../../../lib/datum';
import { DOK_TYP_CONFIG, TYP_REIHENFOLGE } from './dokumentTypConfig';

export type SortFeld = 'datum' | 'betrag' | 'typ' | 'nummer';
export type SortRichtung = 'asc' | 'desc';

/** Lieferanten-Dokument in der gemeinsamen Form für die Ketten-Linie. */
export function alsLinienDokument(dok: LieferantDokument): KettenLinienDokument {
    const daten = dok.geschaeftsdaten;
    return {
        id: dok.id,
        typ: alsKettenTyp(dok.typ),
        dokumentNummer: daten?.dokumentNummer ?? null,
        dokumentDatum: daten?.dokumentDatum ?? null,
        eingangsDatum: dok.uploadDatum ?? null,
        betragBrutto: daten?.betragBrutto ?? null,
        liefertermin: daten?.liefertermin ?? null,
        dateiname: dok.originalDateiname,
        pdfUrl: dok.url ?? null,
    };
}

/** Verknüpfungen innerhalb der Kette: von = Dokument, zu = verknüpftes Dokument. */
export function kettenVerbindungen(dokumente: LieferantDokument[]): KettenVerbindung[] {
    const ids = new Set(dokumente.map(d => d.id));
    return dokumente.flatMap(dok => dok.verknuepfteDokumente
        .filter(ref => ids.has(ref.id))
        .map(ref => ({ vonId: dok.id, zuId: ref.id })));
}

/** Suche im Browser über Nummern, Dateiname, Beträge (auch mit Komma), Datum und Belegart. */
export function passtZurSuche(dok: LieferantDokument, suche: string): boolean {
    const q = suche.toLowerCase().trim();
    if (!q) return true;
    const gd = dok.geschaeftsdaten;
    return [
        gd?.dokumentNummer,
        gd?.referenzNummer,
        gd?.bestellnummer,
        dok.originalDateiname,
        gd?.betragNetto?.toString(),
        gd?.betragBrutto?.toString(),
        gd?.betragNetto?.toFixed(2).replace('.', ','),
        gd?.betragBrutto?.toFixed(2).replace('.', ','),
        gd?.dokumentDatum,
        formatDatum(gd?.dokumentDatum),
        // auch ohne führende Nullen (2.9.2026)
        gd?.dokumentDatum ? new Date(gd.dokumentDatum).toLocaleDateString('de-DE') : null,
        DOK_TYP_CONFIG[dok.typ]?.label,
    ].some(feld => feld != null && feld !== '' && feld.toLowerCase().includes(q));
}

/** Verknüpfte Belege transitiv zu Ketten zusammenfassen. */
function bildeKetten(dokumente: LieferantDokument[]): LieferantDokument[][] {
    const nachId = new Map(dokumente.map(d => [d.id, d] as const));
    const nachbarn = new Map<number, Set<number>>(dokumente.map(d => [d.id, new Set<number>()]));
    for (const dok of dokumente) {
        for (const ref of dok.verknuepfteDokumente) {
            if (!nachId.has(ref.id)) continue;
            nachbarn.get(dok.id)?.add(ref.id);
            nachbarn.get(ref.id)?.add(dok.id);
        }
    }
    const besucht = new Set<number>();
    const ketten: LieferantDokument[][] = [];
    for (const dok of dokumente) {
        if (besucht.has(dok.id) || (nachbarn.get(dok.id)?.size ?? 0) === 0) continue;
        const kette: LieferantDokument[] = [];
        const offen = [dok.id];
        while (offen.length > 0) {
            const id = offen.pop()!;
            if (besucht.has(id)) continue;
            besucht.add(id);
            kette.push(nachId.get(id)!);
            nachbarn.get(id)?.forEach(n => { if (!besucht.has(n)) offen.push(n); });
        }
        ketten.push(kette);
    }
    return ketten;
}

function vergleiche(a: LieferantDokument, b: LieferantDokument, feld: SortFeld): number {
    switch (feld) {
        case 'datum':
            return (a.geschaeftsdaten?.dokumentDatum || a.uploadDatum || '').localeCompare(b.geschaeftsdaten?.dokumentDatum || b.uploadDatum || '');
        case 'betrag':
            return (a.geschaeftsdaten?.betragBrutto ?? 0) - (b.geschaeftsdaten?.betragBrutto ?? 0);
        case 'typ':
            return TYP_REIHENFOLGE.indexOf(a.typ) - TYP_REIHENFOLGE.indexOf(b.typ);
        case 'nummer':
            return (a.geschaeftsdaten?.dokumentNummer || '').localeCompare(b.geschaeftsdaten?.dokumentNummer || '', 'de', { numeric: true });
    }
}

/** Ketten (Belege wie auf der Linie geordnet) und sortierte Einzeldokumente. */
export function gruppiereDokumente(dokumente: LieferantDokument[], feld: SortFeld, richtung: SortRichtung): { ketten: LieferantDokumentenKette[]; einzelDokumente: LieferantDokument[] } {
    const roheKetten = bildeKetten(dokumente);
    const inKette = new Set(roheKetten.flat().map(d => d.id));
    const ketten = roheKetten.map((unsortiert, idx) => {
        const nachId = new Map(unsortiert.map(d => [d.id, d] as const));
        const docs = ordneKettenLinie(unsortiert.map(alsLinienDokument), kettenVerbindungen(unsortiert))
            .flatMap(linie => nachId.get(linie.id) ?? []);
        const rechnung = docs.find(d => d.typ === 'RECHNUNG');
        return {
            id: `kette-${idx}`,
            dokumente: docs,
            hauptDokumentNummer: rechnung?.geschaeftsdaten?.dokumentNummer || docs[0]?.geschaeftsdaten?.dokumentNummer,
            gesamtBetrag: rechnung?.geschaeftsdaten?.betragBrutto,
        };
    });
    const einzelDokumente = dokumente
        .filter(dok => !inKette.has(dok.id))
        .sort((a, b) => (richtung === 'asc' ? 1 : -1) * vergleiche(a, b, feld));
    return { ketten, einzelDokumente };
}
