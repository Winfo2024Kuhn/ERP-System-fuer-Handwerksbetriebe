import { describe, expect, it } from 'vitest';
import { bargeldLuecke } from './bargeld';

describe('Reicht das Bargeld?', () => {
    it('meldet nichts, solange genug in der Kasse bleibt', () => {
        expect(bargeldLuecke({ jetzt: 100, danach: 60, mindestbestand: 50 })).toBeNull();
        expect(bargeldLuecke({ jetzt: 100, danach: 50, mindestbestand: 50 })).toBeNull();
    });

    it('sagt, wie viel fehlt', () => {
        const luecke = bargeldLuecke({ jetzt: 20, danach: -12.5, mindestbestand: 0 });
        expect(luecke?.fehlt).toBe(12.5);
        expect(luecke?.text.replace(/\u00a0/g, ' ')).toBe('So viel Bargeld ist nicht in der Kasse. Es fehlen 12,50 €.');
    });

    it('rechnet den Mindestbestand mit und erklärt ihn', () => {
        const luecke = bargeldLuecke({ jetzt: 80, danach: 30, mindestbestand: 50 });
        expect(luecke?.fehlt).toBe(20);
        expect(luecke?.text.replace(/\u00a0/g, ' ')).toBe('Danach wären nur noch 30,00 € in der Kasse. Mindestens 50,00 € sollen drin bleiben. Es fehlen 20,00 €.');
    });

    it('rechnet ohne Cent-Fehler', () => {
        expect(bargeldLuecke({ jetzt: 0.3, danach: 0.3 - 0.4, mindestbestand: 0 })?.fehlt).toBe(0.1);
    });

    it('hält Einnahmen nie auf, auch wenn die Kasse schon zu leer ist', () => {
        expect(bargeldLuecke({ jetzt: -50, danach: -10, mindestbestand: 0 })).toBeNull();
    });
});
