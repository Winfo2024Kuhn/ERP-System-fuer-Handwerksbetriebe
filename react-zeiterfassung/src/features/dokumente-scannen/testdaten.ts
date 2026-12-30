import type { Scan, ScanRechte } from './scan'

/** Dummy-Daten für die Tests rund um „Dokumente scannen“ (DSGVO: nur Mustermann und Musterfirmen). */
export function scan(teil: Partial<Scan> = {}): Scan {
    return {
        id: 1, stand: 'FERTIG', uploadDatum: '2026-12-01T08:00:00',
        art: 'LIEFERSCHEIN', artName: 'Lieferschein', nummer: 'LS-4711', datum: '2026-11-30',
        lieferantId: 3, lieferantName: 'Stahlhandel Muster', gelesenerLieferant: 'Stahlhandel Muster',
        lieferantVorschlaege: [], betragBrutto: null, aufteilung: 'VOLLSTAENDIG',
        meldung: null, nachtraeglichErlaubt: false, positionenGelesen: true, aenderbar: true, hatVorschau: false, lieferungId: null, version: 0,
        ...teil,
    }
}

export const LIEFERSCHEIN = { typ: 'LIEFERSCHEIN', name: 'Lieferschein' }
export const RECHNUNG = { typ: 'RECHNUNG', name: 'Rechnung' }
export const BELEG = { typ: 'BELEG', name: 'Kassenbon oder Beleg' }

export function rechte(teil: Partial<ScanRechte> = {}): ScanRechte {
    return { darfScannen: true, arten: [LIEFERSCHEIN], darfAufteilen: false, nichtAngenommen: 0, ...teil }
}
