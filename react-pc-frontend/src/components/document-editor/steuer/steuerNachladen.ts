import type { AusgangsGeschaeftsDokument } from '../../../types';

type Steuerangaben = Pick<AusgangsGeschaeftsDokument,
    'steuerart' | 'mwstSatz' | 'steuerHinweis' | 'steuerartVorschlag' | 'steuerartVorschlagGrund' | 'steuerartSperrgrund'>;

/**
 * Umsatzsteuer eines Dokuments frisch vom Server. Lehnt er das Buchen ab, weil im Auftrag
 * inzwischen anders abgerechnet wurde, erscheint damit gleich der Knopf zum Umstellen.
 * null, wenn das Laden scheitert – die Meldung zum Buchen steht dann schon da.
 */
export async function ladeSteuerangaben(dokumentId: number): Promise<Steuerangaben | null> {
    try {
        const res = await fetch(`/api/ausgangs-dokumente/${encodeURIComponent(dokumentId)}`);
        if (!res.ok) return null;
        const { steuerart, mwstSatz, steuerHinweis, steuerartVorschlag, steuerartVorschlagGrund, steuerartSperrgrund } =
            await res.json() as AusgangsGeschaeftsDokument;
        return { steuerart, mwstSatz, steuerHinweis, steuerartVorschlag, steuerartVorschlagGrund, steuerartSperrgrund };
    } catch (err) {
        console.warn('Umsatzsteuer nach abgelehntem Buchen nicht nachladbar:', err);
        return null;
    }
}
