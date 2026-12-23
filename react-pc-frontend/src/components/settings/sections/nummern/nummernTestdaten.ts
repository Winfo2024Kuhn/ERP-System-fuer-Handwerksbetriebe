import type { NummernBereich, NummernRegel, NummernVorschau } from './nummernTypen';

/** Regeln wie bei der Auslieferung (Dummy-Daten für Tests). */
export function testRegel(bereich: NummernBereich, teil: Partial<NummernRegel> = {}): NummernRegel {
    const dokument = bereich === 'DOKUMENT';
    return {
        bereich,
        format: dokument ? 'MUSTER' : 'STANDARD',
        muster: dokument ? '{JJJJ}/{MM}/{NR:5}' : '',
        praefix: '', suffix: '',
        zaehltNeu: dokument ? 'MONAT' : 'NIE',
        zaehltJe: 'BETRIEB',
        ersteZahl: 1,
        naechsteNummer: dokument ? 43 : null,
        folgedokumenteUebernehmen: false,
        dokumentPraefixe: dokument ? [
            { typ: 'ANGEBOT', bezeichnung: 'Angebot', praefix: 'AG-' },
            { typ: 'RECHNUNG', bezeichnung: 'Rechnung', praefix: 'RE-' },
        ] : [],
        version: 0,
        ...teil,
    };
}

export function testVorschau(teil: Partial<NummernVorschau> = {}): NummernVorschau {
    return {
        gueltig: true, meldung: null, naechsteNummer: 43,
        zaehlerErklaerung: 'Zählt jeden Monat neu bei 1, gemeinsam für den ganzen Betrieb.',
        beispiele: [{ bezeichnung: 'Angebot', nummer: 'AG-2026/12/00043' }],
        ...teil,
    };
}
