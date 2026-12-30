import { describe, expect, it } from 'vitest';
import { antwortFehler, mitarbeiterEntwurf, mitarbeiterPayload } from './mitarbeiterEntwurf';

describe('mitarbeiterEntwurf', () => {
    it('macht aus Zahlen Text mit Dezimalkomma und aus fehlenden Werten leere Felder', () => {
        const entwurf = mitarbeiterEntwurf({ id: 1, vorname: 'Max', jahresUrlaub: 30, stundenlohn: 18.5, festerMonatslohn: null });
        expect(entwurf).toMatchObject({ id: 1, vorname: 'Max', jahresUrlaub: '30', stundenlohn: '18,5', festerMonatslohn: '' });
        expect(entwurf.produktiveStundenProWoche).toBe('');
    });
});

describe('mitarbeiterPayload', () => {
    it('verlangt den Jahresurlaub als ganze Zahl', () => {
        expect(() => mitarbeiterPayload({ vorname: 'Max', jahresUrlaub: '' })).toThrow(/Jahresurlaub/);
        expect(() => mitarbeiterPayload({ vorname: 'Max', jahresUrlaub: '2,5' })).toThrow(/Jahresurlaub/);
    });

    it('nimmt die geprüften Lohnwerte als Zahlen mit', () => {
        const payload = mitarbeiterPayload({ vorname: 'Max', jahresUrlaub: '30', stundenlohn: '20,5', lohnart: 'STUNDENLOHN' });
        expect(payload).toMatchObject({ vorname: 'Max', jahresUrlaub: 30, stundenlohn: 20.5, lohnart: 'STUNDENLOHN' });
    });

    it('meldet dem Server mit „mitLohnfeldern“, dass die Lohnfelder dabei sind (sonst lässt er sie unverändert)', () => {
        expect(mitarbeiterPayload({ vorname: 'Max', jahresUrlaub: '30' })).toHaveProperty('mitLohnfeldern', true);
    });

    it('schickt „Arbeitszeit erfassen“ nur beim Anlegen mit', () => {
        expect(mitarbeiterPayload({ jahresUrlaub: '30', fuehrtZeitkonto: false })).toHaveProperty('fuehrtZeitkonto', false);
        expect(mitarbeiterPayload({ id: 3, jahresUrlaub: '30', fuehrtZeitkonto: false })).not.toHaveProperty('fuehrtZeitkonto');
    });
});

describe('mitarbeiterPayload: Position und Austrittsdatum', () => {
    it('schickt beide immer mit, ohne Wert als null, damit der Server sie wegnimmt', () => {
        expect(mitarbeiterPayload({ jahresUrlaub: '30' })).toMatchObject({ positionId: null, austrittsdatum: null });
        expect(mitarbeiterPayload({ jahresUrlaub: '30', positionId: 4, austrittsdatum: '2099-01-31', aktiv: true }))
            .toMatchObject({ positionId: 4, austrittsdatum: '2099-01-31', aktiv: true });
        expect(mitarbeiterPayload({ jahresUrlaub: '30', austrittsdatum: '' })).toHaveProperty('austrittsdatum', null);
    });

    it('stellt bei einem vergangenen Austrittsdatum gleich auf nicht aktiv, wie am Feld angekündigt', () => {
        expect(mitarbeiterPayload({ jahresUrlaub: '30', austrittsdatum: '2020-01-31', aktiv: true })).toHaveProperty('aktiv', false);
    });

    it('lehnt ein Austrittsdatum vor dem Eintrittsdatum ab', () => {
        expect(() => mitarbeiterPayload({ jahresUrlaub: '30', eintrittsdatum: '2026-05-01', austrittsdatum: '2026-04-01' })).toThrow('Das Austrittsdatum liegt vor dem Eintrittsdatum.');
    });
});

describe('antwortFehler', () => {
    const antwort = (json: () => Promise<unknown>) => ({ json }) as unknown as Response;

    it('nimmt die Meldung des Servers', async () => {
        expect(await antwortFehler(antwort(() => Promise.resolve({ message: 'Name fehlt.' })), 'Rückfall')).toBe('Name fehlt.');
        expect(await antwortFehler(antwort(() => Promise.resolve({ error: 'Kaputt.' })), 'Rückfall')).toBe('Kaputt.');
    });

    it('fällt ohne lesbare Meldung auf den Rückfalltext zurück', async () => {
        expect(await antwortFehler(antwort(() => Promise.resolve({})), 'Rückfall')).toBe('Rückfall');
        expect(await antwortFehler(antwort(() => Promise.reject(new Error('kein JSON'))), 'Rückfall')).toBe('Rückfall');
    });
});
