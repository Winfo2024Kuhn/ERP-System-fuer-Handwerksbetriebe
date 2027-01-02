import { describe, expect, it } from 'vitest';
import { FIRMA_REITER, FIRMA_THEMEN, firmaPfad, leseFirmaAdresse, schreibeFirmaAdresse, themaZuFeld } from './firmaThemen';

const lies = (suche: string) => leseFirmaAdresse(new URLSearchParams(suche));

describe('leseFirmaAdresse', () => {
    it('öffnet ohne Angabe oder bei Unbekanntem das erste Thema der Firmendaten', () => {
        expect(lies('')).toEqual({ reiter: 'firma', thema: 'anschrift' });
        expect(lies('reiter=<script>&unterreiter=x')).toEqual({ reiter: 'firma', thema: 'anschrift' });
        // Die Mahnungen stehen jetzt unter Einstellungen → Nummern & Belege.
        expect(lies('reiter=firma&unterreiter=mahnverfahren')).toEqual({ reiter: 'firma', thema: 'anschrift' });
    });

    it('nimmt nur ein Thema, das zum Reiter gehört, sonst dessen erstes', () => {
        expect(lies('reiter=firma&unterreiter=bank')).toEqual({ reiter: 'firma', thema: 'bank' });
        expect(lies('reiter=lohn-stammdaten&unterreiter=bank')).toEqual({ reiter: 'lohn-stammdaten', thema: 'krankenkassen' });
    });

    it('lässt die bisherigen Links gelten', () => {
        expect(lies('reiter=steuerberater')).toEqual({ reiter: 'steuerberater', thema: 'kontakte' });
        expect(lies('reiter=steuerberater&unterreiter=lohnabrechnungen')).toEqual({ reiter: 'steuerberater', thema: 'lohnabrechnungen' });
        expect(lies('reiter=steuerberater&unterreiter=bwa')).toEqual({ reiter: 'steuerberater', thema: 'bwa' });
        expect(lies('reiter=lohn-stammdaten')).toEqual({ reiter: 'lohn-stammdaten', thema: 'krankenkassen' });
        expect(lies('reiter=unfallversicherung')).toEqual({ reiter: 'unfallversicherung', thema: 'gewerk' });
        expect(lies('reiter=steuerpruefung')).toEqual({ reiter: 'steuerpruefung', thema: 'pruefpaket' });
    });
});

describe('schreibeFirmaAdresse und firmaPfad', () => {
    it('schreibt Reiter und Thema und lässt fremde Parameter stehen', () => {
        expect(schreibeFirmaAdresse(new URLSearchParams('x=1&reiter=firma'), 'steuerberater', 'bwa').toString())
            .toBe('x=1&reiter=steuerberater&unterreiter=bwa');
    });

    it('nimmt ohne Thema das erste des Reiters', () => {
        expect(schreibeFirmaAdresse(new URLSearchParams('unterreiter=bank'), 'unfallversicherung').toString())
            .toBe('reiter=unfallversicherung&unterreiter=gewerk');
        expect(firmaPfad('firma', 'bank')).toBe('/firma?reiter=firma&unterreiter=bank');
    });

    it('führt für jedes Thema wieder zu genau diesem Thema', () => {
        for (const { id: reiter } of FIRMA_REITER) {
            for (const { id: thema } of FIRMA_THEMEN[reiter]) {
                expect(lies(firmaPfad(reiter, thema).split('?')[1])).toEqual({ reiter, thema });
            }
        }
    });
});

describe('Reiter „Organigramm“', () => {
    it('steht ganz hinten und beginnt mit der Übersicht', () => {
        expect(FIRMA_REITER.at(-1)).toEqual({ id: 'organigramm', label: 'Organigramm' });
        expect(lies('reiter=organigramm')).toEqual({ reiter: 'organigramm', thema: 'uebersicht' });
        expect(FIRMA_THEMEN.organigramm.map(t => t.label)).toEqual(['Organigramm', 'Positionen']);
    });
});

describe('themaZuFeld', () => {
    it('sagt, wo ein geprüftes Feld steht', () => {
        expect(themaZuFeld('firmenfarbe')).toEqual({ reiter: 'firma', thema: 'logo' });
        expect(themaZuFeld('bgSatzOverride')).toEqual({ reiter: 'unfallversicherung', thema: 'gewerk' });
    });
});
