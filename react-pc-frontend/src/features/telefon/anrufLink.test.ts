import { describe, expect, it } from 'vitest';
import { anrufAusAdresse, nachrichtAusAdresse, ohneAnruf } from './anrufLink';

describe('anrufAusAdresse', () => {
    it('liest die ID des hervorgehobenen Anrufs', () => {
        expect(anrufAusAdresse(new URLSearchParams('kundeId=7&anruf=90'))).toBe(90);
    });

    it('ignoriert fehlende, leere und kaputte Werte', () => {
        expect(anrufAusAdresse(new URLSearchParams('kundeId=7'))).toBeNull();
        expect(anrufAusAdresse(new URLSearchParams('anruf='))).toBeNull();
        expect(anrufAusAdresse(new URLSearchParams('anruf=abc'))).toBeNull();
        expect(anrufAusAdresse(new URLSearchParams('anruf=-3'))).toBeNull();
    });
});

describe('ohneAnruf', () => {
    it('nimmt nur die Hervorhebung aus der Adresse und lässt den Rest stehen', () => {
        const vorher = new URLSearchParams('lieferantId=3&tab=anrufe&anruf=90');
        expect(ohneAnruf(vorher).toString()).toBe('lieferantId=3&tab=anrufe');
        expect(vorher.get('anruf')).toBe('90');
    });
});

describe('nachrichtAusAdresse', () => {
    it('liest die ID der hervorgehobenen Nachricht nach derselben Regel', () => {
        expect(nachrichtAusAdresse(new URLSearchParams('nachricht=11'))).toBe(11);
        expect(nachrichtAusAdresse(new URLSearchParams('nachricht=-1'))).toBeNull();
        expect(nachrichtAusAdresse(new URLSearchParams('nachricht=1.5'))).toBeNull();
        expect(nachrichtAusAdresse(new URLSearchParams(''))).toBeNull();
    });
});
