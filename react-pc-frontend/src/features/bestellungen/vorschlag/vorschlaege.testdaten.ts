/** Vorschläge für Tests: neue Version einer AB und Gutschrift zu Rechnung. Nur Dummy-Daten. */
import { beleg } from '../ketteBeispiele.testdaten';
import type { DokumentenKette, GutschriftOption } from '../ketteTypen';

export const AB_ALT = beleg(1, 'AUFTRAGSBESTAETIGUNG', '1184', '2026-09-01', { betragBrutto: 1190 });
export const AB_NEU = beleg(2, 'AUFTRAGSBESTAETIGUNG', '1201', '2026-09-08', { betragBrutto: 1166.2 });
export const GUTSCHRIFT = beleg(20, 'GUTSCHRIFT', 'GS-2041', '2026-10-02', { betragBrutto: -119, betragNetto: -100 });
export const RECHNUNG = beleg(9, 'RECHNUNG', 'RE-4711', '2026-09-20', { betragBrutto: 1190, zugeordnet: true });

export const option = (extra: Partial<GutschriftOption> = {}): GutschriftOption => ({
    rechnung: RECHNUNG, verbunden: false, sicher: true, gruende: ['Nennt Rechnung RE-4711', 'Gleicher Artikel'], art: 'POSITION',
    aufteilung: [{ projektId: 30, projektName: 'Garage Musterweg', projektAuftragsnummer: '2026/11/09600', projektKunde: 'Max Mustermann', kostenstelleId: null, kostenstelleName: null, betrag: 100 }],
    hinweis: null, stand: 'stand-1', ...extra,
});

export const mitFassung: DokumentenKette = {
    id: '2', lieferantId: 1, lieferantName: 'Muster Stahl GmbH', dokumente: [AB_NEU], verbindungen: [], rechnungsVorschlag: null, abschluesse: [],
    fassungsVorschlaege: [{ neu: AB_NEU, alt: AB_ALT, unterschiede: ['gleiche Artikel', '2 % günstiger'], gruende: ['Gleiche Bestellnummer 4711'] }], gutschriftVorschlaege: [],
};

export const mitGutschrift = (...optionen: GutschriftOption[]): DokumentenKette => ({
    id: '20', lieferantId: 1, lieferantName: 'Muster Stahl GmbH', dokumente: [GUTSCHRIFT], verbindungen: [], rechnungsVorschlag: null, abschluesse: [],
    fassungsVorschlaege: [], gutschriftVorschlaege: [{ gutschriftId: 20, gutschriftNummer: 'GS-2041', optionen }],
});
