import { describe, expect, it } from 'vitest';
import type { DokumentenKette, KetteDokument } from './ketteTypen';
import { naechsterSchritt } from './naechsterSchritt';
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
        expect(schritt).toEqual({ art: 'rechnung-gefunden', ton: 'gut', titel: 'Rechnung gefunden', detail: 'Gleicher Betrag, gleiche Mengen', aktion: 'rechnung-zuordnen', pruefen: false });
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
        expect(naechsterSchritt(kette([AB], { rechnungsVorschlag: vorschlag({ eindeutig: false }) }), 'bestellt', HEUTE).detail)
            .toBe('Eine andere Rechnung passt genauso gut. Gleicher Betrag, gleiche Mengen');
        expect(naechsterSchritt(kette([AB], { rechnungsVorschlag: vorschlag({ gehoertSchonZu: 'Lieferschein 4711' }) }), 'bestellt', HEUTE).detail)
            .toBe('Gehört schon zu Lieferschein 4711. Gleicher Betrag, gleiche Mengen');
    });
    it('sagt ehrlich, wenn nichts Genaues übereinstimmt', () => {
        expect(naechsterSchritt(kette([AB], { rechnungsVorschlag: vorschlag({ sicher: false, gruende: ['Datum fehlt'] }) }), 'bestellt', HEUTE).detail)
            .toBe('Vergleich Betrag und Artikel, bevor du sie zuordnest.');
    });
    it('nennt nach über 60 Tagen, wie lange die Rechnung fehlt', () => {
        const alt = dok(1, 'AUFTRAGSBESTAETIGUNG', '2026-08-03'); // 63 Tage
        expect(naechsterSchritt(kette([alt]), 'bestellt', HEUTE)).toMatchObject({ art: 'ueberfaellig', ton: 'achtung', titel: 'Seit 9 Wochen keine Rechnung', aktion: 'rechnung-suchen' });
        expect(naechsterSchritt(kette([dok(1, 'AUFTRAGSBESTAETIGUNG', '2025-06-01')]), 'bestellt', HEUTE).titel).toBe('Seit über einem Jahr keine Rechnung');
    });
    it('nennt den kommenden Liefertermin, auch heute noch', () => {
        const mit = (liefertermin: string) => naechsterSchritt(kette([{ ...AB, liefertermin }]), 'bestellt', HEUTE);
        expect(mit('2026-10-15')).toMatchObject({ art: 'warten', titel: 'Lieferung am 15.10.2026', detail: 'Lieferschein und Rechnung fehlen noch.', aktion: 'rechnung-suchen' });
        expect(mit('2026-10-05').titel).toBe('Lieferung am 05.10.2026');
        expect(mit('2026-10-01').titel).toBe('Lieferung war am 01.10.2026 geplant');
    });
    it('nimmt bei mehreren Auftragsbestätigungen den nächsten Termin, sonst den letzten vergangenen', () => {
        const k = (...t: string[]) => naechsterSchritt(kette(t.map((liefertermin, i) => ({ ...AB, id: i + 1, liefertermin }))), 'bestellt', HEUTE).titel;
        expect(k('2026-10-01', '2026-11-20', '2026-10-20')).toBe('Lieferung am 20.10.2026');
        expect(k('2026-09-01', '2026-10-01')).toBe('Lieferung war am 01.10.2026 geplant');
    });
    it('geliefert: nennt den jüngsten Lieferschein', () => {
        const k = kette([{ ...AB, liefertermin: '2026-10-20' }, dok(2, 'LIEFERSCHEIN', '2026-09-22'), dok(3, 'LIEFERSCHEIN', '2026-09-28')]);
        expect(naechsterSchritt(k, 'bestellt', HEUTE)).toMatchObject({ titel: 'Geliefert am 28.09.2026', detail: 'Die Rechnung fehlt noch.' });
        expect(naechsterSchritt(kette([dok(2, 'LIEFERSCHEIN', null)]), 'bestellt', HEUTE).titel).toBe('Geliefert');
        // Nur der Eingang im Programm ist bekannt: das ist nicht der Liefertag
        expect(naechsterSchritt(kette([dok(2, 'LIEFERSCHEIN', null, { eingangsDatum: '2026-09-28' })]), 'bestellt', HEUTE).titel).toBe('Geliefert');
    });
    it('ohne Termin und Lieferschein: Lieferung steht aus', () => {
        expect(naechsterSchritt(kette([AB]), 'bestellt', HEUTE)).toMatchObject({ titel: 'Lieferung steht aus', detail: 'Lieferschein und Rechnung fehlen noch.' });
    });
});

describe('naechsterSchritt – übrige Orte', () => {
    it('Angebote: Angebot ansehen, ohne PDF kein Knopf', () => {
        const a = dok(1, 'ANGEBOT', '2026-09-20');
        expect(naechsterSchritt(kette([a]), 'angebote', HEUTE)).toMatchObject({ titel: 'Noch nicht bestellt', detail: 'Angebot vom 20.09.2026', aktion: 'angebot-ansehen' });
        expect(naechsterSchritt(kette([{ ...a, pdfUrl: null, dokumentDatum: null }]), 'angebote', HEUTE)).toMatchObject({ detail: 'Eine Auftragsbestätigung fehlt noch.', aktion: null });
    });
    it('Rechnung zuordnen: nennt Rechnung oder Anzahl der offenen', () => {
        const r1 = dok(5, 'RECHNUNG', '2026-09-20', { dokumentNummer: 'RE-1', betragBrutto: 1190 });
        const r2 = dok(6, 'RECHNUNG', '2026-09-21');
        expect(naechsterSchritt(kette([r1]), 'zuordnen', HEUTE)).toMatchObject({ titel: 'Rechnung einem Projekt zuordnen', detail: 'RE-1 ist noch offen.', aktion: 'projekt-zuordnen' });
        expect(naechsterSchritt(kette([r1, r2]), 'zuordnen', HEUTE)).toMatchObject({ titel: 'Rechnungen Projekten zuordnen', detail: '2 von 2 Rechnungen sind noch offen.' });
        expect(naechsterSchritt(kette([{ ...r1, zugeordnet: true }, r2]), 'zuordnen', HEUTE).detail).toBe('1 von 2 Rechnungen ist noch offen.');
        expect(naechsterSchritt(kette([dok(7, 'GUTSCHRIFT', '2026-09-20')]), 'zuordnen', HEUTE).titel).toBe('Kosten einem Projekt zuordnen');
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
            .toMatchObject({ art: 'abschluss', titel: 'Bezahlt und zugeordnet', detail: 'Hier ist nichts mehr zu tun.', aktion: null });
        expect(naechsterSchritt(kette([{ ...r, ausgeblendet: true }], { abschluesse: ['ABGELEGT'] }), 'vergangene', HEUTE))
            .toMatchObject({ titel: 'Abgelegt', detail: 'Du hast diese Bestellung weggelegt.', aktion: 'zurueckholen' });
        expect(naechsterSchritt(kette([r], { abschluesse: ['BEZAHLT'] }), 'vergangene', HEUTE).titel).toBe('Bezahlt');
        expect(naechsterSchritt(kette([r]), 'vergangene', HEUTE).titel).toBe('Abgeschlossen');
    });
});
