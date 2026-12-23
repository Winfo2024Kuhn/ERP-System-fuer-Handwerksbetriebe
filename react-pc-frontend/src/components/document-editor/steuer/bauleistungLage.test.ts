import { describe, expect, it } from 'vitest';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { bauleistungLage } from './bauleistungLage';
import { BAULEISTUNG, KLEINUNTERNEHMER, REGEL } from './steuerTestHilfe';

const dokument = (bauleistung?: AusgangsGeschaeftsDokument['bauleistung']) => ({ id: 1, bauleistung } as AusgangsGeschaeftsDokument);
const basis = { dokument: null, istNeu: false, steuer: REGEL, dokumentTyp: 'ANGEBOT' as const, nurLesen: false };

describe('bauleistungLage', () => {
    it('nimmt bei gespeicherten Dokumenten, was der Server sagt', () => {
        expect(bauleistungLage({ ...basis, dokument: dokument({ aktiv: false, sperrgrund: null }) })).toEqual({ aktiv: false, sperrgrund: null });
        expect(bauleistungLage({ ...basis, steuer: BAULEISTUNG, dokument: dokument({ aktiv: true, sperrgrund: 'Grund' }) })).toEqual({ aktiv: true, sperrgrund: 'Grund' });
    });

    it('zeigt keinen Schalter, wenn der Server keinen vorsieht', () => {
        expect(bauleistungLage({ ...basis, dokument: dokument(null) })).toBeNull();
        expect(bauleistungLage({ ...basis, dokument: dokument() })).toBeNull();
    });

    it('zeigt beim reinen Lesen keinen Schalter', () => {
        expect(bauleistungLage({ ...basis, nurLesen: true, dokument: dokument({ aktiv: true, sperrgrund: null }) })).toBeNull();
    });

    it('sperrt vor dem ersten Speichern', () => {
        expect(bauleistungLage({ ...basis, istNeu: true })).toEqual({ aktiv: false, sperrgrund: 'Speichere das Dokument zuerst.' });
    });

    it.each([
        ['Firma ist Kleinunternehmer', { steuer: KLEINUNTERNEHMER }],
        ['Umsatzsteuer noch nicht geladen', { steuer: null }],
        ['Dokument wird noch geladen', { istNeu: false }],
        ['Gutschrift', { dokumentTyp: 'GUTSCHRIFT' as const }],
        ['Storno', { dokumentTyp: 'STORNO' as const }],
    ])('zeigt ohne gespeichertes Dokument keinen Schalter: %s', (_, abweichung) => {
        expect(bauleistungLage({ ...basis, istNeu: true, ...abweichung })).toBeNull();
    });
});
