import type { Bwa, BwaPosition } from './bwaTypen';

/** Test-BWA wie vom Server. Nur erfundene Daten (DSGVO). */
export function testBwa(teil: Partial<Bwa> = {}): Bwa {
    return {
        id: 7, jahr: 2026, monat: 9, typ: 'MONATLICH',
        dokumentArt: 'SUMMEN_SALDEN', zaehltFuerStundensatz: true,
        leseStatus: 'GELESEN', leseQuelle: 'LOKAL', kontenrahmen: 'SKR03',
        originalDateiname: 'SuSa 09-2026.pdf', pdfUrl: '/api/bwa/7/pdf', uploadDatum: '2026-10-12T08:14:00',
        herkunft: 'HOCHGELADEN', steuerberaterName: 'Kanzlei Mustermann',
        summeKosten: 3150, anzahlZeilen: 2,
        positionen: [testPosition(), testPosition({ id: 12, kontonummer: '4520', bezeichnung: 'Kfz-Steuer', kostengruppe: 'FAHRZEUG', kostengruppeName: 'Fahrzeuge', betragMonat: 50, betragKumuliert: 450, quelle: 'HAND', manuellGeaendert: true })],
        ...teil,
    };
}

export function testPosition(teil: Partial<BwaPosition> = {}): BwaPosition {
    return {
        id: 11, kontonummer: '4360', bezeichnung: 'Versicherungen', betragMonat: 300, betragKumuliert: 2700,
        kostengruppe: 'VERSICHERUNG_BEITRAG', kostengruppeName: 'Versicherungen & Beiträge', quelle: 'LOKAL', manuellGeaendert: false,
        ...teil,
    };
}
