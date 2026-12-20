import { describe, expect, it } from 'vitest';
import { istGueltigerTab, LIEFERANT_TABS, lieferantReiterAusAdresse, zeigeArtikelnummernReiter } from './lieferantHilfen';

describe('istGueltigerTab', () => {
    it('kennt den Reiter Ansprechpartner direkt nach den E-Mails', () => {
        expect(LIEFERANT_TABS.slice(0, 4)).toEqual(['emails', 'ansprechpartner', 'bankverbindungen', 'anrufe']);
        expect(istGueltigerTab('ansprechpartner')).toBe(true);
    });

    it('lehnt Unbekanntes und fehlende Werte ab', () => {
        expect(istGueltigerTab('quatsch')).toBe(false);
        expect(istGueltigerTab(null)).toBe(false);
    });
});

describe('lieferantReiterAusAdresse', () => {
    const reiter = (adresse: string) => lieferantReiterAusAdresse(new URLSearchParams(adresse));

    it('nimmt den Reiter aus ?tab=', () => {
        expect(reiter('lieferantId=3&tab=dokumente')).toBe('dokumente');
    });

    it('öffnet über den Link der Glocke direkt die Bankverbindungen', () => {
        expect(reiter('lieferantId=31&tab=bankverbindungen')).toBe('bankverbindungen');
    });

    it('öffnet bei einem verlinkten Anruf ohne Reiter die Anrufe', () => {
        expect(reiter('lieferantId=3&anruf=90')).toBe('anrufe');
        expect(reiter('lieferantId=3&tab=anrufe&anruf=90')).toBe('anrufe');
    });

    it('fällt sonst auf den E-Mail-Verlauf zurück', () => {
        expect(reiter('lieferantId=3')).toBe('emails');
        expect(reiter('lieferantId=3&tab=quatsch')).toBe('emails');
    });
});

describe('zeigeArtikelnummernReiter', () => {
    const stand = { aktiv: 'emails' as const, anzahl: 0, fehler: null, keinRecht: false };

    it('kennt den Reiter direkt nach den Dokumenten', () => {
        expect(LIEFERANT_TABS.indexOf('artikelnummern')).toBe(LIEFERANT_TABS.indexOf('dokumente') + 1);
    });

    it('zeigt den Reiter nur, wenn es offene Nummern gibt', () => {
        expect(zeigeArtikelnummernReiter(stand)).toBe(false);
        expect(zeigeArtikelnummernReiter({ ...stand, anzahl: 3 })).toBe(true);
    });

    it('zeigt ihn bei einem Ladefehler, damit „Erneut versuchen“ erreichbar ist', () => {
        expect(zeigeArtikelnummernReiter({ ...stand, fehler: 'Keine Verbindung' })).toBe(true);
    });

    it('lässt ihn stehen, solange er offen ist, auch wenn alles zugeordnet ist', () => {
        expect(zeigeArtikelnummernReiter({ ...stand, aktiv: 'artikelnummern' })).toBe(true);
    });

    it('zeigt ihn ohne Recht auf Belege nie', () => {
        expect(zeigeArtikelnummernReiter({ ...stand, aktiv: 'artikelnummern', anzahl: 3, keinRecht: true })).toBe(false);
    });
});
