/** Beispiel-Ketten für Tests: mehrere Belege je Art, wie sie im Alltag vorkommen. Nur Dummy-Daten. */
import { vi } from 'vitest';
import type { DokumentenKette, KetteDokument } from './ketteTypen';
import type { BestellungsAktionen } from './umfeld';

/** Alle Aktionen als Attrappen. */
export const aktionenAttrappe = () => ({
    oeffnePdf: vi.fn<BestellungsAktionen['oeffnePdf']>(), rechnungZuordnen: vi.fn(), rechnungSuchen: vi.fn(), dokumentHinzufuegen: vi.fn(), projektZuordnen: vi.fn(),
    abhaengen: vi.fn(), ablegen: vi.fn(), zurueckholen: vi.fn(), rechnungHochladen: vi.fn(), neueVersionFestlegen: vi.fn(), fassungEntscheiden: vi.fn(), fassungVergleichen: vi.fn(),
    fassungRueckgaengig: vi.fn(), gutschriftZuordnen: vi.fn(), gutschriftAblehnen: vi.fn(), rechnungZurGutschriftSuchen: vi.fn(),
});

export function beleg(id: number, typ: KetteDokument['typ'], nummer: string | null, datum: string | null, extra: Partial<KetteDokument> = {}): KetteDokument {
    return {
        id, typ, dokumentNummer: nummer, dokumentDatum: datum, betragBrutto: null, betragNetto: null, liefertermin: null,
        dateiname: `${nummer ?? id}.pdf`, pdfUrl: `/pdf/${id}`, positionenAnzahl: 4, bezahlt: false, ...extra,
    };
}

/** Diese Fassung hat der Lieferant durch eine neuere ersetzt; welche, sagt der Server. */
export const ersetztDurch = (alt: KetteDokument, neuId: number, bestaetigt = false): KetteDokument => ({ ...alt, ersetztDurchId: neuId, ersetzungBestaetigt: bestaetigt });

/** Drei Angebote, zwei ABs (die zweite ist die geänderte Fassung), drei Lieferscheine, zwei Rechnungen. */
export const VIELE_BELEGE: DokumentenKette = {
    id: '1', lieferantId: 1, lieferantName: 'Muster Stahl GmbH', rechnungsVorschlag: null, abschluesse: [],
    dokumente: [
        beleg(1, 'ANGEBOT', 'AN-1', '2026-08-20', { betragBrutto: 900 }), beleg(2, 'ANGEBOT', 'AN-2', '2026-08-25', { betragBrutto: 1000 }), beleg(3, 'ANGEBOT', 'AN-3', '2026-08-28', { betragBrutto: 1100 }),
        beleg(4, 'AUFTRAGSBESTAETIGUNG', 'AB-1', '2026-09-01', { betragBrutto: 1100, liefertermin: '2026-09-15', ersetztDurchId: 5 }),
        beleg(5, 'AUFTRAGSBESTAETIGUNG', 'AB-1', '2026-09-04', { betragBrutto: 1190, liefertermin: '2026-09-22' }),
        beleg(6, 'LIEFERSCHEIN', 'LS-1', '2026-09-15'), beleg(7, 'LIEFERSCHEIN', 'LS-2', '2026-09-22'), beleg(8, 'LIEFERSCHEIN', 'LS-3', '2026-09-30'),
        beleg(9, 'RECHNUNG', 'RE-1', '2026-09-24', { betragBrutto: 700 }), beleg(10, 'RECHNUNG', 'RE-2', '2026-10-01', { betragBrutto: 490 }),
    ],
    verbindungen: [[4, 1], [5, 3], [6, 4], [7, 5], [8, 5], [9, 7], [10, 8]].map(([vonId, zuId]) => ({ vonId, zuId })),
};
