import { describe, expect, it } from 'vitest';
import { ENDE_VOR_BEGINN_MELDUNG, type Buchung } from './kalenderTypen';
import {
    beginnDoppelt, hatUngespeicherteAenderungen, mussGespeichertWerden, PROJEKT_UND_TAETIGKEIT_MELDUNG, pruefeVorDemSpeichern, speicherInhalt, speicherReihenfolge,
} from './tagSpeichernRegeln';

const b = (id: number, patch: Partial<Buchung> = {}): Buchung => ({
    id, projektId: 1, arbeitsgangId: 1, projektName: '', arbeitsgangName: '', startZeit: '08:00:00', endeZeit: '12:00:00',
    dauerMinuten: null, dauerFormatiert: null, notiz: null, typ: 'ARBEIT', ...patch,
});

describe('pruefeVorDemSpeichern', () => {
    it('lässt unveränderte Buchungen samt Sekunden unberührt', () => {
        const ergebnis = pruefeVorDemSpeichern([b(1)], new Set(), {});
        expect(ergebnis).toEqual({ meldungen: [], buchungen: [b(1)] });
    });

    it('übernimmt geänderte Uhrzeiten normalisiert', () => {
        const ergebnis = pruefeVorDemSpeichern([b(1)], new Set([1]), { '1:startZeit': '9' });
        expect(ergebnis.meldungen).toEqual([]);
        expect(ergebnis.buchungen[0].startZeit).toBe('09:00');
        expect(ergebnis.buchungen[0].endeZeit).toBe('12:00:00');
    });

    it('meldet fehlendes Projekt oder Tätigkeit nur einmal', () => {
        const ergebnis = pruefeVorDemSpeichern([b(-1, { arbeitsgangId: 0 }), b(-2, { projektId: 0 })], new Set(), {});
        expect(ergebnis.meldungen).toEqual([PROJEKT_UND_TAETIGKEIT_MELDUNG]);
    });

    it('lehnt Ende vor Beginn ab, auch bei gespeicherter Arbeitszeit vom Typ ARBEIT', () => {
        const ergebnis = pruefeVorDemSpeichern([b(1)], new Set([1]), { '1:endeZeit': '07:00' });
        expect(ergebnis.meldungen).toEqual([ENDE_VOR_BEGINN_MELDUNG]);
    });

    it('prüft Abwesenheiten nicht, Pausen ohne Projekt schon', () => {
        expect(pruefeVorDemSpeichern([b(-5, { typ: 'URLAUB', projektId: 0 })], new Set(), {}).meldungen).toEqual([]);
        expect(pruefeVorDemSpeichern([b(-6, { typ: 'PAUSE', projektId: -1, arbeitsgangId: undefined })], new Set(), {}).meldungen).toEqual([]);
    });
});

describe('mussGespeichertWerden', () => {
    it('schickt nur neue oder geänderte Arbeitszeiten und Pausen', () => {
        expect(mussGespeichertWerden(b(1), new Set())).toBe(false);
        expect(mussGespeichertWerden(b(1), new Set([1]))).toBe(true);
        expect(mussGespeichertWerden(b(-1), new Set())).toBe(true);
        expect(mussGespeichertWerden(b(-1, { typ: 'PAUSE', projektId: -1 }), new Set())).toBe(true);
        expect(mussGespeichertWerden(b(-1, { typ: 'URLAUB', projektId: 0 }), new Set())).toBe(false);
    });
});

describe('speicherInhalt', () => {
    it('setzt Datum und Sekunden, bei Änderungen den Änderungsgrund', () => {
        expect(speicherInhalt(b(1, { startZeit: '09:00' }), 5, '2026-11-18')).toMatchObject({
            mitarbeiterId: 5, startZeit: '2026-11-18T09:00:00', endeZeit: '2026-11-18T12:00:00', typ: 'ARBEIT',
            aenderungsgrund: 'Korrektur im Zeiterfassungskalender',
        });
    });

    it('schickt bei Änderungen nur Zeiten mit, deren Minute vom gespeicherten Stand abweicht', () => {
        const gespeichert = { startZeit: '08:00', endeZeit: '12:00' };
        const nurEnde = speicherInhalt(b(1, { startZeit: '08:00', endeZeit: '13:00' }), 5, '2026-11-18', gespeichert);
        expect(nurEnde).toMatchObject({ endeZeit: '2026-11-18T13:00:00' });
        expect(nurEnde).not.toHaveProperty('startZeit');

        const nurNotiz = speicherInhalt(b(1, { notiz: 'x' }), 5, '2026-11-18', gespeichert);
        expect(nurNotiz).not.toHaveProperty('startZeit');
        expect(nurNotiz).not.toHaveProperty('endeZeit');
        expect(nurNotiz).toMatchObject({ notiz: 'x', projektId: 1, aenderungsgrund: 'Korrektur im Zeiterfassungskalender' });
    });

    it('leert das Ende nur, wenn vorher eins gespeichert war', () => {
        expect(speicherInhalt(b(1, { endeZeit: '' }), 5, '2026-11-18', { startZeit: '08:00', endeZeit: '12:00' })).toHaveProperty('endeZeit', null);
        expect(speicherInhalt(b(1, { endeZeit: '' }), 5, '2026-11-18', { startZeit: '08:00', endeZeit: null })).not.toHaveProperty('endeZeit');
    });

    it('schickt neue Buchungen immer mit beiden Zeiten', () => {
        const neu = speicherInhalt(b(-1, { endeZeit: null, typ: null }), 5, '2026-11-18');
        expect(neu).toMatchObject({ startZeit: '2026-11-18T08:00:00', endeZeit: null, typ: 'ARBEIT' });
        expect(neu).not.toHaveProperty('aenderungsgrund');
    });
});

describe('hatUngespeicherteAenderungen', () => {
    it('erkennt geänderte, neue und halb getippte Buchungen, nicht aber gebuchte Abwesenheiten', () => {
        expect(hatUngespeicherteAenderungen([b(1)], new Set(), {})).toBe(false);
        expect(hatUngespeicherteAenderungen([b(1)], new Set([1]), {})).toBe(true);
        expect(hatUngespeicherteAenderungen([b(-1)], new Set(), {})).toBe(true);
        expect(hatUngespeicherteAenderungen([b(-1, { typ: 'URLAUB' })], new Set(), {})).toBe(false);
        expect(hatUngespeicherteAenderungen([b(1)], new Set(), { '1:startZeit': '07:30' })).toBe(true);
        expect(hatUngespeicherteAenderungen([b(1)], new Set(), { '1:startZeit': '08:00' })).toBe(false);
    });
});

/** Serverstand aus [ID, Beginn, Ende]. */
const server = (...zeilen: [number, string, string | null][]) => {
    const stand = new Map(zeilen.map(([id, startZeit, endeZeit]) => [id, { startZeit, endeZeit }]));
    return (id: number) => stand.get(id);
};
const z = (id: number, startZeit: string, endeZeit: string) => b(id, { startZeit, endeZeit });

describe('speicherReihenfolge', () => {
    const ids = (liste: Buchung[]) => liste.map(x => x.id);

    it('schiebt beim Verlegen der Grenze nach hinten zuerst den späteren Eintrag', () => {
        expect(ids(speicherReihenfolge([z(1, '08:00', '12:01'), z(2, '12:01', '16:00')], server([1, '08:00', '12:00'], [2, '12:00', '16:00'])))).toEqual([2, 1]);
    });

    it('verschiebt mehrere von hinten nach vorn, wenn sie nach hinten rücken', () => {
        expect(ids(speicherReihenfolge([z(1, '09:00', '10:00'), z(2, '10:00', '11:00'), z(3, '11:00', '12:00')], server([1, '08:00', '09:00'], [2, '09:00', '10:00'], [3, '10:00', '11:00'])))).toEqual([3, 2, 1]);
    });

    it('verschiebt mehrere in Tagesreihenfolge, wenn sie nach vorn rücken', () => {
        expect(ids(speicherReihenfolge([z(2, '09:00', '10:00'), z(1, '08:00', '09:00')], server([1, '09:00', '10:00'], [2, '10:00', '11:00'])))).toEqual([1, 2]);
    });

    it('legt Neues zuletzt an, in Tagesreihenfolge', () => {
        expect(ids(speicherReihenfolge([z(-2, '14:00', '15:00'), z(-1, '07:00', '08:00'), z(1, '08:00', '12:00'), z(2, '13:00', '14:00')], server([1, '08:00', '14:00'], [2, '12:30', '14:00'])))).toEqual([2, 1, -1, -2]);
    });
});

describe('beginnDoppelt', () => {
    it('erkennt zwei Einträge, deren gleicher Beginn so gespeichert würde, auch mit verschiedenem Ende', () => {
        expect(beginnDoppelt([z(-1, '07:00', '09:00'), z(-2, '07:00', '09:00')], new Set(), server())).toBe(true);
        expect(beginnDoppelt([z(-1, '07:00', '09:00'), z(1, '07:00', '12:00')], new Set([1]), server([1, '06:00', '12:00']))).toBe(true);
        expect(beginnDoppelt([z(-1, '07:00', '09:00'), z(-2, '07:01', '09:00')], new Set(), server())).toBe(false);
    });

    it('sperrt nicht, wenn die Sekunden eines gespeicherten Beginns unbekannt sind', () => {
        const stand = server([1, '07:00', '12:00'], [2, '07:00', '08:00']);
        expect(beginnDoppelt([z(-1, '07:00', '09:00'), z(1, '07:00', '12:00')], new Set(), stand)).toBe(false);
        expect(beginnDoppelt([z(-1, '07:00', '09:00'), z(1, '07:00', '11:00')], new Set([1]), stand)).toBe(false);
        expect(beginnDoppelt([z(1, '07:00', '12:00'), z(2, '07:00', '08:00')], new Set([1, 2]), stand)).toBe(false);
    });

    it('sperrt nicht, wenn ein gespeichertes Ende in derselben Minute liegt: daran schließt der Server einen der beiden an', () => {
        expect(beginnDoppelt([z(1, '06:00', '07:00'), z(-1, '07:00', '09:00'), z(-2, '07:00', '10:00')], new Set(), server([1, '06:00', '07:00']))).toBe(false);
    });

    it('lässt Abwesenheiten außen vor', () => {
        expect(beginnDoppelt([b(-1, { typ: 'URLAUB', startZeit: '00:00' }), b(-2, { typ: 'URLAUB', startZeit: '00:00' })], new Set(), server())).toBe(false);
    });
});
