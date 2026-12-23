import type { AusgangsGeschaeftsDokument } from '../../../types';

type Steuerangaben = Pick<AusgangsGeschaeftsDokument,
    'steuerart' | 'mwstSatz' | 'steuerHinweis' | 'steuerartVorschlag' | 'steuerartVorschlagGrund' | 'steuerartSperrgrund' | 'bauleistung'>;

/**
 * Umsatzsteuer eines Dokuments frisch vom Server. Lehnt er das Buchen ab, weil im Auftrag
 * inzwischen anders abgerechnet wurde, erscheint damit gleich der Knopf zum Umstellen.
 * Auch beim Zurückkommen in den Tab (`useSteuerangabenAuffrischen`). null, wenn das Laden
 * scheitert: Die Meldung zum Buchen steht dann schon da, bzw. der Editor zeigt weiter den
 * bisherigen Stand.
 */
export async function ladeSteuerangaben(dokumentId: number): Promise<Steuerangaben | null> {
    try {
        const res = await fetch(`/api/ausgangs-dokumente/${encodeURIComponent(dokumentId)}`);
        if (!res.ok) return null;
        const { steuerart, mwstSatz, steuerHinweis, steuerartVorschlag, steuerartVorschlagGrund, steuerartSperrgrund, bauleistung } =
            await res.json() as AusgangsGeschaeftsDokument;
        return { steuerart, mwstSatz, steuerHinweis, steuerartVorschlag, steuerartVorschlagGrund, steuerartSperrgrund, bauleistung };
    } catch (err) {
        console.warn('Umsatzsteuer nicht nachladbar:', err);
        return null;
    }
}
