import { describe, expect, it } from 'vitest';
import { alleThemen } from '../../../themen/themen';
import { abweichenderOrdner, dateiThemen, gleicheAdresse, leseDateiOrdner } from './dateiOrdner';

const FREIGABE = '\\\\erp-dateien.example.ts.net\\CADdrawings';
const stand = leseDateiOrdner({ pfad: '/app/uploads/CADdrawings', networkUrl: FREIGABE, containerFreigabe: FREIGABE, containerFreigabePfad: '/app/uploads/CADdrawings' });

describe('dateiOrdner', () => {
    it('liest auch Antworten älterer Server ohne Freigabe', () => {
        expect(leseDateiOrdner({ pfad: 'C:\\Zeichnungen' })).toEqual({ pfad: 'C:\\Zeichnungen', networkUrl: '', containerFreigabe: null, containerFreigabePfad: null });
        expect(leseDateiOrdner(null)).toEqual({ pfad: '', networkUrl: '', containerFreigabe: null, containerFreigabePfad: null });
        expect(leseDateiOrdner({ containerFreigabe: '  ', containerFreigabePfad: '/x' }).containerFreigabePfad).toBeNull();
    });

    it('vergleicht Adressen ohne Groß- und Kleinschreibung, Ordner ohne Schrägstrich am Ende', () => {
        expect(gleicheAdresse(` ${FREIGABE.toUpperCase()} `, FREIGABE)).toBe(true);
        expect(abweichenderOrdner({ ...stand, pfad: ' /app/uploads/CADdrawings/ ' })).toBeNull();
        expect(abweichenderOrdner({ ...stand, pfad: ' C:\\Zeichnungen ' })).toEqual({ freigegeben: '/app/uploads/CADdrawings', programm: 'C:\\Zeichnungen' });
        expect(abweichenderOrdner({ ...stand, pfad: '' })).toBeNull();
    });

    it('zeigt den gespeicherten Stand im Verzeichnis und kennzeichnet Ungespeichertes', () => {
        expect(alleThemen(dateiThemen(null, false)).map((t) => [t.id, t.stand])).toEqual([['ablageort', undefined], ['oeffnen', undefined]]);
        expect(alleThemen(dateiThemen(stand, false)).map((t) => t.stand)).toEqual(['/app/uploads/CADdrawings', 'Hilfsprogramm kann eingerichtet werden']);
        const ohneAdresse = alleThemen(dateiThemen({ ...stand, pfad: '', networkUrl: 'C:\\Zeichnungen' }, true));
        expect(ohneAdresse.map((t) => t.stand)).toEqual(['kein Ordner eingetragen', 'erst Netzwerk-Adresse eintragen']);
        expect(ohneAdresse[0].kennzeichen).toEqual({ art: 'punkt', text: 'Ungespeicherte Änderungen' });
    });
});
