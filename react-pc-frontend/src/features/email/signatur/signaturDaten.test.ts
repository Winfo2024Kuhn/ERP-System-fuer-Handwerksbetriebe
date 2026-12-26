import { describe, expect, it } from 'vitest';
import { aufbauInfo, bildGenutzt, fehlendePlatzhalter, gleicheDaten, leereSignaturDaten, normalisiereDaten, SIGNATUR_DATEN_VERSION } from './signaturDaten';

describe('normalisiereDaten', () => {
    it('lässt vollständige Daten unverändert', () => {
        const daten = { ...leereSignaturDaten(), vorlage: 'kompakt' as const, firma: 'Mustermann Metallbau GmbH', schriftart: 'Georgia' as const, social: { facebook: 'mustermann', instagram: '', linkedin: '', whatsapp: '' } };
        expect(normalisiereDaten(daten)).toEqual(daten);
    });

    it('fehlende, fremde und kaputte Werte fallen auf Grundwerte zurück', () => {
        expect(normalisiereDaten(null)).toEqual(leereSignaturDaten());
        expect(normalisiereDaten([1, 2])).toEqual(leereSignaturDaten());
        const gelesen = normalisiereDaten({ vorlage: 'gibts-nicht', schriftart: 'Comic Sans', name: 42, telefon: null, social: ['x'], fremd: 'egal' });
        expect(gelesen).toEqual(leereSignaturDaten());
        expect(gelesen.version).toBe(SIGNATUR_DATEN_VERSION);
    });

    it('ergänzt teilweise Social-Daten', () => {
        expect(normalisiereDaten({ social: { instagram: '@mustermann', facebook: 5 } }).social)
            .toEqual({ facebook: '', instagram: '@mustermann', linkedin: '', whatsapp: '' });
    });
});

describe('Eigenes HTML', () => {
    const eigen = (eigenesHtml: string) => ({ ...leereSignaturDaten(), vorlage: 'eigenes-html' as const, eigenesHtml });

    it('bleibt beim Lesen erhalten, auch wenn ein anderer Aufbau gewählt ist', () => {
        expect(normalisiereDaten(eigen('<b>{{NAME}}</b>'))).toMatchObject({ vorlage: 'eigenes-html', eigenesHtml: '<b>{{NAME}}</b>' });
        expect(normalisiereDaten({ vorlage: 'schlicht', eigenesHtml: 'x' }).eigenesHtml).toBe('x');
        expect(normalisiereDaten({}).eigenesHtml).toBe('');
    });

    it('zeigt ein Bild nur, wenn der Aufbau oder das HTML es nutzt', () => {
        expect(bildGenutzt(eigen('<img src="{{FOTO}}">'), 'foto')).toBe(true);
        expect(bildGenutzt(eigen('<img src="{{FOTO}}">'), 'logo')).toBe(false);
        expect(bildGenutzt({ ...leereSignaturDaten(), vorlage: 'kompakt' }, 'foto')).toBe(false);
    });

    it('nennt ausgefüllte Angaben ohne Platzhalter; bei fertigen Aufbauten nie', () => {
        const daten = { ...eigen('{{FIRMA}}'), firma: 'Mustermann Metallbau GmbH', fax: '0931 1' };
        expect(fehlendePlatzhalter(daten, ['firma', 'fax', 'slogan'])).toEqual(['{{FAX}}']);
        expect(fehlendePlatzhalter({ ...daten, vorlage: 'kompakt' }, ['fax'])).toEqual([]);
    });
});

describe('gleicheDaten', () => {
    it('vergleicht jeden Wert, auch die sozialen Netzwerke', () => {
        const a = leereSignaturDaten();
        expect(gleicheDaten(a, leereSignaturDaten())).toBe(true);
        expect(gleicheDaten(a, { ...a, slogan: 'Neu' })).toBe(false);
        expect(gleicheDaten(a, { ...a, social: { ...a.social, linkedin: 'x' } })).toBe(false);
    });
});

describe('aufbauInfo', () => {
    it('kennt die Bilder jedes Aufbaus, Unbekanntes wird zum ersten', () => {
        expect(aufbauInfo('banner').bilder).toEqual({ foto: false, logo: true, banner: true });
        expect(aufbauInfo('gibts-nicht' as never).id).toBe('klassisch-foto');
    });
});
