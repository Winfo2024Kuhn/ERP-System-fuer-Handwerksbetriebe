import { describe, expect, it } from 'vitest';
import type { TelefonEinstellungen } from '../../../../features/telefon/types';
import { entwurfAus, fuerServer, istGeaendert, mitGemeldeten, pruefeEntwurf } from './fritzboxEntwurf';

const STAND: TelefonEinstellungen = {
    aktiv: true, host: 'fritz.box', benutzer: 'erp', passwortGesetzt: true, verschluesselungEingerichtet: true,
    geschaeftsnummern: ['0931 7654321'], anrufbeantworter: [{ index: 0, name: 'AB Tag' }],
    aufbewahrungAnrufeMonate: 12, aufbewahrungSprachnachrichtenMonate: 6, landesvorwahl: '49', ortsvorwahl: '931',
    letzteAbholung: null, letzterFehler: null, anrufmonitorVerbunden: false,
};

describe('fritzboxEntwurf', () => {
    it('beginnt unverändert, auch wenn der Server noch keine Adresse kennt', () => {
        expect(istGeaendert(entwurfAus(STAND), STAND)).toBe(false);
        const leer = { ...STAND, host: null, benutzer: null };
        expect(entwurfAus(leer).host).toBe('fritz.box');
        expect(istGeaendert(entwurfAus(leer), leer)).toBe(false);
    });

    it('ergänzt gemeldete Nummern und Anrufbeantworter, ohne die Auswahl zu ändern', () => {
        const neu = mitGemeldeten(entwurfAus(STAND), {
            eigeneNummern: ['0931 7654321', '0931 1111111'], anrufbeantworter: [{ index: 0, name: 'Neu' }, { index: 1, name: 'AB Nacht' }],
        });
        expect(neu.nummern).toEqual([{ nummer: '0931 7654321', gewaehlt: true }, { nummer: '0931 1111111', gewaehlt: false }]);
        expect(neu.anrufbeantworter).toEqual([{ index: 0, name: 'AB Tag', gewaehlt: true }, { index: 1, name: 'AB Nacht', gewaehlt: false }]);
        expect(istGeaendert(neu, STAND)).toBe(false);
    });

    it('hakt beim ersten Mal alles Gemeldete an, das zählt als Änderung', () => {
        const stand = { ...STAND, geschaeftsnummern: [], anrufbeantworter: [] };
        const neu = mitGemeldeten(entwurfAus(stand), { eigeneNummern: ['0931 7654321'], anrufbeantworter: [{ index: 0, name: 'AB Tag' }] });
        expect(fuerServer(neu)).toMatchObject({ geschaeftsnummern: ['0931 7654321'], anrufbeantworter: [{ index: 0, name: 'AB Tag' }], passwort: null });
        expect(istGeaendert(neu, stand)).toBe(true);
    });

    it('erkennt ein neues Passwort als Änderung', () => {
        expect(istGeaendert({ ...entwurfAus(STAND), passwort: 'geheim-123' }, STAND)).toBe(true);
    });

    it('nennt, was vor dem Speichern noch fehlt', () => {
        const e = entwurfAus(STAND);
        expect(pruefeEntwurf(e)).toBeNull();
        expect(pruefeEntwurf({ ...e, host: ' ' })).toBe('Trag die Adresse der FRITZ!Box ein, meist „fritz.box“.');
        expect(pruefeEntwurf({ ...e, aktiv: false, host: ' ' })).toBeNull();
        expect(pruefeEntwurf({ ...e, monateAnrufe: '500' })).toBe('Aufbewahrung bitte als ganze Zahl zwischen 1 und 120 Monaten angeben.');
        expect(pruefeEntwurf({ ...e, anrufbeantworter: [{ index: 0, name: '', gewaehlt: true }] })).toBe('Gib dem Anrufbeantworter 1 einen Namen.');
    });
});
