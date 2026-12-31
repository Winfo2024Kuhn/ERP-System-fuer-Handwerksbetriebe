import { describe, expect, it } from 'vitest';
import { aehnlichster, suchwort } from './lieferantVorschlag';

const l = (id: number, lieferantenname: string) => ({ id, lieferantenname });

describe('suchwort', () => {
    it('nimmt das längste Wort, das keine Rechtsform ist', () => {
        expect(suchwort('Muster Baustoffe GmbH & Co. KG')).toBe('Baustoffe');
        expect(suchwort('GmbH')).toBe('GmbH');
    });
});
describe('aehnlichster', () => {
    it('findet denselben Namen trotz anderer Rechtsform und Schreibweise', () => {
        expect(aehnlichster('MUSTER Baustoffe GmbH', [l(1, 'Baustoffe Beispiel'), l(2, 'Muster Baustoffe GmbH & Co. KG')])?.id).toBe(2);
    });
    it('schlägt nichts vor, wenn kaum etwas übereinstimmt', () => {
        expect(aehnlichster('Muster Baustoffe Nord', [l(1, 'Stahlhandel Nordlicht')])).toBeNull();
        expect(aehnlichster('', [l(1, 'Muster')])).toBeNull();
    });
});
