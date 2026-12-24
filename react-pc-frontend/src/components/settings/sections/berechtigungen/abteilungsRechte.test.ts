import { describe, expect, it } from 'vitest';
import { parsePostfaecher } from '../../../../features/email/postfach';
import { alleThemen, loeseThemaAuf } from '../../../themen/themen';
import { anzahlRechte, leseRechte, rechteThemen, schalteDokument } from './abteilungsRechte';

const roh = (abteilungId: number, abteilungName: string, mehr = {}) => ({ abteilungId, abteilungName, berechtigungen: [], ...mehr });
const themen = (...args: Parameters<typeof rechteThemen>) => alleThemen(rechteThemen(...args));

describe('abteilungsRechte', () => {
    it('sortiert nach Namen und füllt fehlende Rechte mit „nein“', () => {
        const [buero, werkstatt] = leseRechte([roh(1, 'Werkstatt', { berechtigungen: undefined }), roh(2, 'Büro', { darfLohnSehen: true })]);
        expect(buero.abteilungName).toBe('Büro');
        expect(buero.darfLohnSehen).toBe(true);
        expect(werkstatt.darfTelefonSehen).toBe(false);
        expect(werkstatt.berechtigungen).toEqual([]);
        expect(leseRechte({ kaputt: true })).toEqual([]);
    });

    it('koppelt Scannen an Sehen', () => {
        const [abt] = leseRechte([roh(1, 'Werkstatt', { berechtigungen: [{ typ: 'RECHNUNG', darfSehen: false, darfScannen: false }, { typ: 'BELEG', darfSehen: true, darfScannen: true }] })]);
        expect(schalteDokument(abt, 'RECHNUNG', 'darfScannen').berechtigungen[0]).toEqual({ typ: 'RECHNUNG', darfSehen: true, darfScannen: true });
        expect(schalteDokument(abt, 'BELEG', 'darfSehen').berechtigungen[1]).toEqual({ typ: 'BELEG', darfSehen: false, darfScannen: false });
        expect(anzahlRechte(abt)).toBe(2);
    });

    it('zeigt je Abteilung einen Eintrag mit eigener Adresse', () => {
        const liste = leseRechte([roh(7, 'Werkstatt', { darfTelefonSehen: true }), roh(3, 'Büro')]);
        const postfaecher = parsePostfaecher([{ id: 1, emailAdresse: 'max@example.com', sichtbarFuerAlle: false }, { id: 2, emailAdresse: 'info@example.com', sichtbarFuerAlle: true }]);
        expect(themen(liste, null, postfaecher, undefined).map((t) => [t.id, t.label, t.stand])).toEqual([
            ['abteilungen', 'Abteilungen', '2 Abteilungen'],
            ['abteilung-3', 'Büro', 'keine Rechte'],
            ['abteilung-7', 'Werkstatt', '1 Recht'],
            ['postfaecher', 'E-Mail-Postfächer', '1 von 2 nur für bestimmte'],
        ]);
    });

    it('hält beim Laden den Platz der gewünschten Abteilung frei und zeigt sonst einen Platzhalter', () => {
        expect(loeseThemaAuf(rechteThemen(null, null, null, 'abteilung-7'), 'abteilung-7')).toBe('abteilung-7');
        expect(themen(null, null, null, undefined)[1]).toMatchObject({ id: 'rechte', stand: undefined });
        expect(themen(null, 'Fehler', null, undefined)[1].stand).toBe('konnten nicht geladen werden');
        expect(themen([], null, [], undefined).map((t) => t.stand)).toEqual(['noch keine', 'erst eine Abteilung hinzufügen', 'noch keins eingerichtet']);
        const liste = leseRechte([roh(3, 'Büro')]);
        expect(loeseThemaAuf(rechteThemen(liste, null, null, 'abteilung-99'), 'abteilung-99')).toBe('abteilungen');
    });
});
