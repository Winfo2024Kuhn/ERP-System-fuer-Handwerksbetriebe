import { describe, expect, it } from 'vitest';
import { sortiereTopKunden } from './topKundenSortierung';
import type { TopKundeDto } from './erfolgsanalyseTypen';

const kunde = (kundenName: string, umsatzBrutto: number, ergebnisNachkalkulation: number): TopKundeDto => ({
    kundenName, umsatzBrutto, umsatzNetto: umsatzBrutto / 1.19, projektAnzahl: 1, ergebnisNachkalkulation,
});

describe('sortiereTopKunden', () => {
    const kunden = [kunde('Max Mustermann', 500, -50), kunde('Erika Musterfrau', 900, 300), kunde('anna Beispiel', 100, 20)];

    it('sortiert nach Ergebnis laut Nachkalkulation absteigend', () => {
        expect(sortiereTopKunden(kunden, 'ergebnisNachkalkulation', 'desc').map(k => k.kundenName))
            .toEqual(['Erika Musterfrau', 'anna Beispiel', 'Max Mustermann']);
    });

    it('sortiert Namen ohne Rücksicht auf Groß-/Kleinschreibung', () => {
        expect(sortiereTopKunden(kunden, 'kundenName', 'asc').map(k => k.kundenName))
            .toEqual(['anna Beispiel', 'Erika Musterfrau', 'Max Mustermann']);
    });

    it('nimmt höchstens zehn Kunden und ändert die Eingabe nicht', () => {
        const viele = Array.from({ length: 12 }, (_, i) => kunde(`Kunde ${i}`, i, i));
        expect(sortiereTopKunden(viele, 'umsatzBrutto', 'desc')).toHaveLength(10);
        expect(viele[0].kundenName).toBe('Kunde 0');
    });
});
