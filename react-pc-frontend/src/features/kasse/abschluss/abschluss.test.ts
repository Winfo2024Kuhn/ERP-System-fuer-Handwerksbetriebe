import { describe, expect, it } from 'vitest';
import { vorschau } from '../kasseTestdaten';
import { abschlussMonat, offenePunkte } from './abschluss';

describe('Monat abschließen', () => {
    it('nimmt den Monat nach dem letzten Abschluss, über den Jahreswechsel', () => {
        expect(abschlussMonat('2026-10', '2026-12-30')).toEqual({ monat: '2026-11', abWann: null });
        expect(abschlussMonat('2025-12', '2026-12-30')).toEqual({ monat: '2026-01', abWann: null });
    });

    it('nimmt ohne früheren Abschluss den Vormonat', () => {
        expect(abschlussMonat(null, '2026-01-05')).toEqual({ monat: '2025-12', abWann: null });
    });

    it('sagt, ab wann der laufende Monat geht', () => {
        expect(abschlussMonat('2026-11', '2026-12-30')).toEqual({ monat: '2026-12', abWann: '2027-01-01' });
    });

    it('führt ungeprüfte Belege, Belege ohne Datum und weitere Hindernisse einzeln auf', () => {
        const punkte = offenePunkte(vorschau({
            anzahlUngeprueftBar: 3, anzahlUngeprueftSonstige: 1, anzahlOhneDatum: 3, anzahlOhneDatumBar: 1, abschlussMoeglich: false,
            hindernisse: ['Es warten noch 4 ungeprüfte Belege in diesem Zeitraum.', '3 Belege haben kein Datum und gehören damit in keinen Monat.', 'Der Bestand ist an einem Tag unter null.'],
        }));
        expect(punkte).toEqual([
            { art: 'BAR', text: '3 Bar-Bons sind nicht geprüft' },
            { art: 'SONSTIGE', text: '1 Beleg, der nicht bar ist, ist nicht geprüft' },
            { art: 'OHNE_DATUM', text: '3 Belege haben kein Datum' },
            { art: 'ANDERES', text: 'Der Bestand ist an einem Tag unter null.' },
        ]);
    });

    it('nennt einen einzelnen Beleg ohne Datum in der Einzahl', () => {
        expect(offenePunkte(vorschau({ anzahlOhneDatum: 1 }))).toEqual([{ art: 'OHNE_DATUM', text: '1 Beleg hat kein Datum' }]);
    });

    it('ist leer, wenn nichts offen ist', () => {
        expect(offenePunkte(vorschau())).toEqual([]);
    });
});
