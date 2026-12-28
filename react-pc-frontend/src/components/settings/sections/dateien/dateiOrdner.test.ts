import { afterEach, describe, expect, it, vi } from 'vitest';
import { alleThemen } from '../../../themen/themen';
import { abweichenderOrdner, dateiThemen, gleicheAdresse, leseDateiOrdner, speichereDateiOrdner } from './dateiOrdner';

const FREIGABE = '\\\\erp-dateien.example.ts.net\\CADdrawings';
const stand = leseDateiOrdner({ pfad: '/app/uploads/CADdrawings', networkUrl: FREIGABE, containerFreigabe: FREIGABE, containerFreigabePfad: '/app/uploads/CADdrawings' });

describe('dateiOrdner', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('erkennt nur ein ausdrückliches false als Server ohne Windows', () => {
        expect(leseDateiOrdner({ windowsServer: false }).windowsServer).toBe(false);
        expect(leseDateiOrdner({ windowsServer: true }).windowsServer).toBe(true);
        expect(leseDateiOrdner({ windowsServer: null }).windowsServer).toBe(true);
        expect(leseDateiOrdner({}).windowsServer).toBe(true);
    });

    it('schickt beim Speichern nur Ordner und Adresse und behält den Rest', async () => {
        const fetchStub = vi.fn<typeof fetch>(async () => new Response('{}', { status: 200 }));
        vi.stubGlobal('fetch', fetchStub);

        const ohneWindows = { ...stand, windowsServer: false };
        expect(await speichereDateiOrdner({ ...ohneWindows, pfad: ' /app/neu ' })).toEqual({ ...ohneWindows, pfad: '/app/neu' });
        expect(JSON.parse(String(fetchStub.mock.calls[0][1]?.body))).toEqual({ pfad: ' /app/neu ', networkUrl: FREIGABE });
    });

    it('liest auch Antworten älterer Server ohne Freigabe', () => {
        expect(leseDateiOrdner({ pfad: 'C:\\Zeichnungen' })).toEqual({ pfad: 'C:\\Zeichnungen', networkUrl: '', containerFreigabe: null, containerFreigabePfad: null, windowsServer: true });
        expect(leseDateiOrdner(null)).toEqual({ pfad: '', networkUrl: '', containerFreigabe: null, containerFreigabePfad: null, windowsServer: true });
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
