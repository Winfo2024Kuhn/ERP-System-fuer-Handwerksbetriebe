import { describe, expect, it } from 'vitest';
import type { EmailItem } from './emailCenterModel';
import { inBloecke, naechsteNachLoeschen, papierkorbText, zurueckText } from './emailLoeschen';

const mail = (id: number): EmailItem => ({ id, type: 'EMAIL', direction: 'IN', subject: `Mail ${id}` });

describe('Texte', () => {
    it('nennt eine oder mehrere E-Mails', () => {
        expect(papierkorbText(1)).toBe('E-Mail in den Papierkorb gelegt.');
        expect(papierkorbText(3)).toBe('3 E-Mails in den Papierkorb gelegt.');
        expect(zurueckText(1)).toBe('E-Mail ist wieder da.');
        expect(zurueckText(3)).toBe('3 E-Mails sind wieder da.');
    });

});

describe('inBloecke', () => {
    it('teilt große Mengen in Blöcke à 500', () => {
        const ids = Array.from({ length: 1201 }, (_, i) => i + 1);
        expect(inBloecke(ids, 500).map(block => block.length)).toEqual([500, 500, 201]);
        expect(inBloecke([], 500)).toEqual([]);
    });
});

describe('naechsteNachLoeschen', () => {
    const liste = [mail(1), mail(2), mail(3), mail(4)];

    it('springt auf die Mail unter der gelöschten', () => {
        expect(naechsteNachLoeschen(liste, new Set([2]))?.id).toBe(3);
    });

    it('springt bei mehreren auf die Mail unter der letzten gelöschten', () => {
        expect(naechsteNachLoeschen(liste, new Set([1, 3]))?.id).toBe(4);
    });

    it('nimmt am Listenende die Mail darüber', () => {
        expect(naechsteNachLoeschen(liste, new Set([4]))?.id).toBe(3);
        expect(naechsteNachLoeschen(liste, new Set([3, 4]))?.id).toBe(2);
    });

    it('gibt nichts zurück, wenn die Liste danach leer ist oder nichts davon sichtbar war', () => {
        expect(naechsteNachLoeschen(liste, new Set([1, 2, 3, 4]))).toBeNull();
        expect(naechsteNachLoeschen(liste, new Set([99]))).toBeNull();
    });
});
