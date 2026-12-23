import { istSteuerfrei, type Bauleistung, type Umsatzsteuer } from '../../../lib/umsatzsteuer';
import type { AusgangsGeschaeftsDokument, AusgangsGeschaeftsDokumentTyp } from '../../../types';

const ERST_SPEICHERN = 'Speichere das Dokument zuerst.';

interface Angaben {
    dokument: AusgangsGeschaeftsDokument | null;
    /** Noch nie gespeichert: Dann gilt die Einstellung der Firma. */
    istNeu: boolean;
    steuer: Umsatzsteuer | null;
    dokumentTyp: AusgangsGeschaeftsDokumentTyp;
    /** Alter Stand, gebucht oder gerade nicht in Bearbeitung. */
    nurLesen: boolean;
}

/**
 * Was der Schalter „Bauleistung an Baubetrieb“ zeigt; null = kein Schalter. Ob er umschalten
 * darf, entscheidet immer der Server (`dokument.bauleistung`). Nur ein noch nie gespeichertes
 * Dokument kennt er nicht: Bei Regelbesteuerung steht der Schalter dann gesperrt da.
 */
export function bauleistungLage({ dokument, istNeu, steuer, dokumentTyp, nurLesen }: Angaben): Bauleistung | null {
    if (nurLesen) return null;
    if (dokument) return dokument.bauleistung ?? null;
    const moeglich = istNeu && steuer !== null && !istSteuerfrei(steuer) && dokumentTyp !== 'GUTSCHRIFT' && dokumentTyp !== 'STORNO';
    return moeglich ? { aktiv: false, sperrgrund: ERST_SPEICHERN } : null;
}
