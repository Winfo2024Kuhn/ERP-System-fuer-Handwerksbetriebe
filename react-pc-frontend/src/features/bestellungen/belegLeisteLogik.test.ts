import { describe, expect, it } from 'vitest';
import {
    anzahlOffeneBelege,
    istOffenerBeleg,
    mitLokalZugeordnet,
    naechsterOffenerBelegId,
    zuordenbareBelege,
    zuordnungsStatus,
    startBelegId,
    type LeistenDokument,
} from './belegLeisteLogik';

const dok = (id: number, extra: Partial<LeistenDokument> = {}): LeistenDokument => ({
    id,
    typ: 'RECHNUNG',
    dokumentNummer: `RE-${id}`,
    dokumentDatum: null,
    betragBrutto: 100,
    dateiname: `RE-${id}.pdf`,
    ...extra,
});

describe('belegLeisteLogik – Status', () => {
    it('erkennt offen, zugeordnet, Lager und ausgeblendet', () => {
        expect(zuordnungsStatus(dok(1))).toBe('offen');
        expect(zuordnungsStatus(dok(1, { zugeordnet: true }))).toBe('zugeordnet');
        expect(zuordnungsStatus(dok(1, { lagerbestellung: true, zugeordnet: true }))).toBe('lager');
        expect(zuordnungsStatus(dok(1, { ausgeblendet: true, lagerbestellung: true }))).toBe('ausgeblendet');
    });

    it('zählt Rechnungen und Gutschriften ohne Zuordnung, Lager und Ablage als offen', () => {
        expect(istOffenerBeleg(dok(1))).toBe(true);
        // ältere Antworten ohne die Felder = offen
        expect(istOffenerBeleg(dok(1, { zugeordnet: undefined, lagerbestellung: undefined }))).toBe(true);
        expect(istOffenerBeleg(dok(1, { zugeordnet: true }))).toBe(false);
        expect(istOffenerBeleg(dok(1, { lagerbestellung: true }))).toBe(false);
        expect(istOffenerBeleg(dok(1, { ausgeblendet: true }))).toBe(false);
        expect(istOffenerBeleg(dok(1, { typ: 'GUTSCHRIFT' }))).toBe(true);
        expect(istOffenerBeleg(dok(1, { typ: 'GUTSCHRIFT', zugeordnet: true }))).toBe(false);
        expect(istOffenerBeleg(dok(1, { typ: 'LIEFERSCHEIN' }))).toBe(false);
    });

    it('zählt offene Belege einer Kette', () => {
        expect(anzahlOffeneBelege([dok(1), dok(2, { zugeordnet: true }), dok(3), dok(4, { typ: 'GUTSCHRIFT' })])).toBe(3);
        expect(anzahlOffeneBelege([])).toBe(0);
    });
});

describe('belegLeisteLogik – Reihenfolge und Sprung', () => {
    it('erst die Rechnungen, dann die Gutschriften, je nach Datum (ohne Datum zuletzt), sonst nach ID', () => {
        const rechnungen = zuordenbareBelege([
            dok(5, { dokumentDatum: null, eingangsDatum: null }),
            dok(4, { dokumentDatum: '2026-03-12' }),
            dok(3, { typ: 'LIEFERSCHEIN', dokumentDatum: '2026-01-01' }),
            dok(2, { dokumentDatum: null, eingangsDatum: '2026-03-01' }),
            dok(1, { dokumentDatum: '2026-03-12' }),
            dok(6, { typ: 'GUTSCHRIFT', dokumentDatum: '2026-01-01' }),
            dok(7),
            dok(8, { typ: 'GUTSCHRIFT', dokumentDatum: '2025-12-01' }),
        ]);
        expect(rechnungen.map(r => r.id)).toEqual([2, 1, 4, 5, 7, 8, 6]);
    });

    it('startet bei der ersten offenen, sonst bei der ersten', () => {
        expect(startBelegId([dok(1, { zugeordnet: true }), dok(2), dok(3)])).toBe(2);
        expect(startBelegId([dok(1, { zugeordnet: true }), dok(2, { lagerbestellung: true })])).toBe(1);
        expect(startBelegId([])).toBeNull();
    });

    it('springt zur nächsten offenen, am Ende wieder vorne, nie zur aktuellen', () => {
        const rechnungen = [dok(1), dok(2, { zugeordnet: true }), dok(3), dok(4, { ausgeblendet: true })];
        expect(naechsterOffenerBelegId(rechnungen, 1)).toBe(3);
        expect(naechsterOffenerBelegId(rechnungen, 3)).toBe(1);
        expect(naechsterOffenerBelegId(rechnungen, 2)).toBe(3);
        expect(naechsterOffenerBelegId([dok(1)], 1)).toBeNull();
        expect(naechsterOffenerBelegId([dok(1), dok(2, { zugeordnet: true })], 1)).toBeNull();
        // unbekannte aktuelle: von vorne suchen
        expect(naechsterOffenerBelegId(rechnungen, 99)).toBe(1);
        expect(naechsterOffenerBelegId([], 1)).toBeNull();
    });

    it('zeigt gerade gespeicherte Rechnungen sofort als zugeordnet', () => {
        const rechnungen = [dok(1), dok(2), dok(3, { zugeordnet: true })];
        const neu = mitLokalZugeordnet(rechnungen, new Set([1, 3]));
        expect(neu.map(r => r.zugeordnet)).toEqual([true, undefined, true]);
        // unveränderte Einträge bleiben dieselben Objekte
        expect(neu[1]).toBe(rechnungen[1]);
        expect(neu[2]).toBe(rechnungen[2]);
        expect(naechsterOffenerBelegId(neu, 1)).toBe(2);
    });
});
