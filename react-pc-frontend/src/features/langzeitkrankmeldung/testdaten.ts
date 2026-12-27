import type { Krankmeldung } from './krankmeldung';

/** Dummy-Krankmeldung (DSGVO): krank seit 01.10.2026, der Betrieb zahlt 42 Tage bis 11.11.2026. */
export function krankmeldung(teil: Partial<Krankmeldung> = {}): Krankmeldung {
    return {
        id: 1,
        mitarbeiterId: 10,
        mitarbeiterName: 'Mustermann, Max',
        beginn: '2026-10-01',
        ende: null,
        status: 'LAUFEND',
        statusLabel: 'Läuft noch',
        lohnfortzahlungBis: '2026-11-11',
        notiz: null,
        version: 3,
        umstellungFaellig: false,
        aktuellePhaseTyp: 'LOHNFORTZAHLUNG',
        aktuellePhaseLabel: 'Lohnfortzahlung durch den Betrieb',
        restTageLohnfortzahlung: 12,
        heuteGeplanteStunden: null,
        geplanteRueckkehr: null,
        phasen: [{
            id: 100, typ: 'LOHNFORTZAHLUNG', label: 'Lohnfortzahlung durch den Betrieb',
            vonDatum: '2026-10-01', bisDatum: '2026-11-11', stundenProTag: null,
        }],
        krankheitstageBis: '2026-10-30',
        bemFaellig: false,
        bemAngebotenAm: null,
        attestBestaetigtAm: null,
        urlaubInKrankheit: null,
        hinweise: [],
        ...teil,
    };
}

/** So liefert der Server den Stand nach Tag 42 ohne Folgephase: keine aktuelle Phase, negative Resttage. */
export const NACH_TAG_42 = {
    umstellungFaellig: true, aktuellePhaseTyp: null, aktuellePhaseLabel: null, restTageLohnfortzahlung: -3,
} satisfies Partial<Krankmeldung>;
