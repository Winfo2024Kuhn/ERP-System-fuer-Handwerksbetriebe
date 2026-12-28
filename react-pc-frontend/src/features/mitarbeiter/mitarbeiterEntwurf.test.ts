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
