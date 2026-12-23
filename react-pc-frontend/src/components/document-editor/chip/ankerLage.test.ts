import { describe, expect, it } from 'vitest';
import { ankerLage } from './ankerLage';

const FENSTER = { breite: 1280, hoehe: 800 };
const rect = (left: number, top: number) => ({ left, top, bottom: top + 20 });

describe('ankerLage', () => {
    it('klappt unter dem Chip auf, wenn dort Platz ist', () => {
        expect(ankerLage(rect(100, 200), 320, FENSTER)).toEqual({ top: 228, left: 100, maxHeight: 564 });
    });

    it('klappt aus der Summenzeile am unteren Rand nach oben auf', () => {
        expect(ankerLage(rect(500, 770), 320, FENSTER)).toEqual({ bottom: 38, left: 500, maxHeight: 754 });
    });

    it('bleibt links und rechts im Bild', () => {
        expect(ankerLage(rect(1200, 200), 320, FENSTER).left).toBe(952);
        expect(ankerLage(rect(2, 200), 320, FENSTER).left).toBe(8);
    });
});
