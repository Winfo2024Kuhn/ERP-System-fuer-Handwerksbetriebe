import { describe, expect, it } from 'vitest';
import type { DokumentenKette, KetteDokument } from './ketteTypen';
import { naechsterSchritt, neuestesAngebot } from './naechsterSchritt';
import { uebereinstimmungen, type RechnungsVorschlag } from './rechnungsVorschlag';

const HEUTE = new Date(2026, 9, 5);

function dok(id: number, typ: KetteDokument['typ'], datum: string | null, extra: Partial<KetteDokument> = {}): KetteDokument {
    return {
        id, typ, dokumentNummer: `NR-${id}`, dokumentDatum: datum, betragBrutto: null, betragNetto: null, liefertermin: null,
        dateiname: `${id}.pdf`, pdfUrl: `/pdf/${id}`, positionenAnzahl: null, bezahlt: false, ...extra,
    };
}
function kette(dokumente: KetteDokument[], extra: Partial<DokumentenKette> = {}): DokumentenKette {
    return { id: '1', lieferantId: 1, lieferantName: 'Muster Stahl GmbH', dokumente, verbindungen: [], rechnungsVorschlag: null, abschluesse: [], ...extra };
}
function vorschlag(extra: Partial<RechnungsVorschlag> = {}): RechnungsVorschlag {
    return {
        rechnung: dok(9, 'RECHNUNG', '2026-10-01', { dokumentNummer: 'RE-4711' }), lieferantName: 'Muster Stahl GmbH',
        bestellDokumentId: 1, bestellDokumentTyp: 'AUFTRAGSBESTAETIGUNG', bestellDokumentNummer: 'AB-1',
        trefferquote: 90, sicher: true, eindeutig: true, gruende: ['Gleicher Lieferant', 'Gleicher Betrag', 'Gleiche Mengen', '19 Tage danach'], ...extra,
    };
}
const AB = dok(1, 'AUFTRAGSBESTAETIGUNG', '2026-09-20');

describe('uebereinstimmungen', () => {
    it('lässt weg, was gegen den Vorschlag spricht oder nichts aussagt', () => {
        expect(uebereinstimmungen(['Anderer Lieferant', 'Gleicher Betrag', 'Datum fehlt', 'Datum passt nicht zur Bestellung', 'Liegt zeitlich zu weit auseinander', '19 Tage danach', '1 Tag danach', '3 Tage Abstand']))
            .toEqual(['Gleicher Betrag']);
    });
    it('nennt den Lieferanten nur, wenn sonst nichts übereinstimmt', () => {
        expect(uebereinstimmungen(['Gleicher Lieferant', '2 von 3 Positionen gleich'])).toEqual(['2 von 3 Positionen gleich']);
        expect(uebereinstimmungen(['Gleicher Lieferant', 'Datum fehlt'])).toEqual(['Gleicher Lieferant']);
        expect(uebereinstimmungen(['Datum fehlt'])).toEqual([]);
    });
});

describe('naechsterSchritt – Bestellt', () => {
    it('zeigt die gefundene Rechnung mit dem, was übereinstimmt, ohne Prozentzahl', () => {
        const schritt = naechsterSchritt(kette([AB], { rechnungsVorschlag: vorschlag() }), 'bestellt', HEUTE);
        expect(schritt).toEqual({ art: 'rechnung-gefunden', ton: 'gut', text: 'Rechnung gefunden', gruende: 'Gleicher Betrag, gleiche Mengen', aktion: 'rechnung-zuordnen', pruefen: false });
        expect(JSON.stringify(schritt)).not.toContain('%');
    });
    it.each([
        ['nicht sicher', { sicher: false }],
        ['nicht eindeutig', { eindeutig: false }],
        ['schon woanders zugeordnet', { gehoertSchonZu: 'Lieferschein 4711' }],
    ])('bittet um Prüfung: %s', (_, extra) => {
        const schritt = naechsterSchritt(kette([AB], { rechnungsVorschlag: vorschlag(extra) }), 'bestellt', HEUTE);
        expect(schritt).toMatchObject({ pruefen: true, ton: 'achtung' });
    });
    it('sagt dazu, wenn eine andere Rechnung genauso gut passt oder sie schon woanders hängt', () => {
        expect(naechsterSchritt(kette([AB], { rechnungsVorschlag: vorschlag({ eindeutig: false }) }), 'bestellt', HEUTE).gruende)
            .toBe('Eine andere Rechnung passt genauso gut. Gleicher Betrag, gleiche Mengen');
        expect(naechsterSchritt(kette([AB], { rechnungsVorschlag: vorschlag({ gehoertSchonZu: 'Lieferschein 4711' }) }), 'bestellt', HEUTE).gruende)
            .toBe('Gehört schon zu Lieferschein 4711. Gleicher Betrag, gleiche Mengen');
    });
    it('sagt ehrlich, wenn nichts Genaues übereinstimmt', () => {
        expect(naechsterSchritt(kette([AB], { rechnungsVorschlag: vorschlag({ sicher: false, gruende: ['Datum fehlt'] }) }), 'bestellt', HEUTE).gruende)
            .toBe('Vergleich Betrag und Artikel, bevor du sie zuordnest.');
    });
    it('nennt nach über 60 Tagen, wie lange die Rechnung fehlt', () => {
        const alt = dok(1, 'AUFTRAGSBESTAETIGUNG', '2026-08-03'); // 63 Tage
        expect(naechsterSchritt(kette([alt]), 'bestellt', HEUTE)).toMatchObject({ art: 'ueberfaellig', ton: 'achtung', text: 'Fehlt seit 9 Wochen', aktion: 'rechnung-suchen' });
        expect(naechsterSchritt(kette([dok(1, 'AUFTRAGSBESTAETIGUNG', '2025-06-01')]), 'bestellt', HEUTE).text).toBe('Fehlt seit über einem Jahr');
    });
    it('sagt nur, was zur Rechnung zu sagen ist; der Liefertermin steht in der Lieferzeile', () => {
        const mitTermin = { ...AB, liefertermin: '2026-10-15' };
        expect(naechsterSchritt(kette([mitTermin]), 'bestellt', HEUTE)).toEqual({ art: 'warten', ton: 'neutral', text: 'Rechnung fehlt noch', aktion: 'rechnung-suchen' });
        expect(naechsterSchritt(kette([mitTermin, dok(2, 'LIEFERSCHEIN', '2026-09-28')]), 'bestellt', HEUTE)).toMatchObject({ text: 'Rechnung fehlt noch' });
    });
});

describe('naechsterSchritt – übrige Orte', () => {
    it('„Angebot ansehen“ öffnet das neueste Angebot, das gilt', () => {
        const angebot = (id: number, dokumentNummer: string, datum: string, ausgeblendet = false) => dok(id, 'ANGEBOT', datum, { dokumentNummer, ausgeblendet });
        expect(neuestesAngebot(kette([{ ...angebot(1, 'AN-1', '2026-08-01'), ersetztDurchId: 3 }, angebot(3, 'AN-1', '2026-08-20', true), angebot(2, 'AN-2', '2026-08-10')]))?.id).toBe(2);
    });
    it('Angebote: Angebot ansehen, ohne PDF kein Knopf', () => {
        const a = dok(1, 'ANGEBOT', '2026-09-20');
        expect(naechsterSchritt(kette([a]), 'angebote', HEUTE)).toMatchObject({ text: 'Noch nicht bestellt', aktion: 'angebot-ansehen' });
        expect(naechsterSchritt(kette([{ ...a, pdfUrl: null, dokumentDatum: null }]), 'angebote', HEUTE)).toMatchObject({ text: 'Noch nicht bestellt', aktion: null });
    });
    it('Rechnung zuordnen: nennt Rechnung oder Anzahl der offenen', () => {
        const r1 = dok(5, 'RECHNUNG', '2026-09-20', { dokumentNummer: 'RE-1', betragBrutto: 1190 });
        const r2 = dok(6, 'RECHNUNG', '2026-09-21');
        expect(naechsterSchritt(kette([r1]), 'zuordnen', HEUTE)).toMatchObject({ text: 'RE-1 ist noch offen', aktion: 'projekt-zuordnen' });
        expect(naechsterSchritt(kette([r1, r2]), 'zuordnen', HEUTE)).toMatchObject({ text: '2 von 2 Rechnungen offen' });
        expect(naechsterSchritt(kette([{ ...r1, zugeordnet: true }, r2]), 'zuordnen', HEUTE).text).toBe('1 von 2 Rechnungen offen');
        // Ohne Nummer kein roher Dateiname, der steht schon an der Belegzeile
        expect(naechsterSchritt(kette([{ ...r1, dokumentNummer: null }]), 'zuordnen', HEUTE).text).toBe('Die Rechnung ist noch offen');
    });
    it('Rechnung zuordnen: offene Gutschriften stehen dabei, erledigte nicht', () => {
        const r1 = dok(5, 'RECHNUNG', '2026-09-20', { dokumentNummer: 'RE-1' });
        const r2 = dok(6, 'RECHNUNG', '2026-09-21', { zugeordnet: true });
        const g1 = dok(7, 'GUTSCHRIFT', '2026-09-22', { dokumentNummer: 'GS-2041' });
        const g2 = dok(8, 'GUTSCHRIFT', '2026-09-23');
        const text = (...belege: KetteDokument[]) => naechsterSchritt(kette(belege), 'zuordnen', HEUTE).text;
        expect(text(g1)).toBe('Gutschrift GS-2041 ist noch offen');
        expect(text(r2, g1)).toBe('Gutschrift GS-2041 ist noch offen');
        expect(text({ ...g1, dokumentNummer: null })).toBe('Die Gutschrift ist noch offen');
        expect(text(g1, g2)).toBe('2 von 2 Gutschriften offen');
        expect(text(r1, r2, g1)).toBe('1 von 2 Rechnungen offen, 1 Gutschrift offen');
        expect(text(r1, g1, g2)).toBe('1 Rechnung offen, 2 Gutschriften offen');
        expect(text(r1, { ...g1, zugeordnet: true })).toBe('RE-1 ist noch offen');
        expect(text(dok(9, 'LIEFERSCHEIN', '2026-09-20'))).toBe('Ein Projekt fehlt noch');
    });
    it('Vergangene: Zurückholen auch bei Bezahltem, aber nie, wenn alles zugeordnet ist', () => {
        const r = dok(3, 'RECHNUNG', '2026-09-20', { ausgeblendet: true });
        const aktion = (abschluesse: DokumentenKette['abschluesse']) => naechsterSchritt(kette([r], { abschluesse }), 'vergangene', HEUTE).aktion;
        expect(aktion(['BEZAHLT'])).toBe('zurueckholen');
        expect(aktion(['ZUGEORDNET'])).toBeNull();
        expect(aktion(['BEZAHLT', 'ZUGEORDNET'])).toBeNull();
    });

    it('Vergangene: zeigt den Abschluss, Zurückholen nur bei abgelegten Belegen', () => {
        const r = dok(5, 'RECHNUNG', '2026-07-01');
        expect(naechsterSchritt(kette([r], { abschluesse: ['BEZAHLT', 'ZUGEORDNET'] }), 'vergangene', HEUTE))
            .toMatchObject({ art: 'abschluss', text: 'Bezahlt und zugeordnet', aktion: null });
        expect(naechsterSchritt(kette([{ ...r, ausgeblendet: true }], { abschluesse: ['ABGELEGT'] }), 'vergangene', HEUTE))
            .toMatchObject({ text: 'Abgelegt', aktion: 'zurueckholen' });
        expect(naechsterSchritt(kette([r], { abschluesse: ['BEZAHLT'] }), 'vergangene', HEUTE).text).toBe('Bezahlt');
        expect(naechsterSchritt(kette([r]), 'vergangene', HEUTE).text).toBe('Abgeschlossen');
    });
});
