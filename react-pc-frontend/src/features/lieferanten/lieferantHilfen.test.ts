import { describe, expect, it } from 'vitest';
import { istGueltigerTab, LIEFERANT_TABS, lieferantReiterAusAdresse } from './lieferantHilfen';

describe('istGueltigerTab', () => {
    it('kennt den Reiter Ansprechpartner direkt nach den E-Mails', () => {
        expect(LIEFERANT_TABS.slice(0, 3)).toEqual(['emails', 'ansprechpartner', 'anrufe']);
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

    it('öffnet bei einem verlinkten Anruf ohne Reiter die Anrufe', () => {
        expect(reiter('lieferantId=3&anruf=90')).toBe('anrufe');
        expect(reiter('lieferantId=3&tab=anrufe&anruf=90')).toBe('anrufe');
    });

    it('fällt sonst auf den E-Mail-Verlauf zurück', () => {
        expect(reiter('lieferantId=3')).toBe('emails');
        expect(reiter('lieferantId=3&tab=quatsch')).toBe('emails');
    });
});
