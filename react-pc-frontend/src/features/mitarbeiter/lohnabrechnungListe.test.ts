import { describe, expect, it } from 'vitest';
import { filtereLohnabrechnungen, jahrOptionen, lohnabrechnungTitel, MONAT_OPTIONEN, nachJahrGruppiert } from './lohnabrechnungListe';
import type { Lohnabrechnung } from './mitarbeiterTypen';

const la = (id: number, jahr: number, monat: number): Lohnabrechnung => ({
    id, mitarbeiterId: 1, mitarbeiterName: 'Max Mustermann', steuerberaterId: null, steuerberaterName: null, jahr, monat,
    originalDateiname: `Lohn_${id}.pdf`, downloadUrl: `/api/lohnabrechnungen/${id}/download`, bruttolohn: null, nettolohn: null,
    importDatum: '2026-01-01', status: 'IMPORTIERT', hatPdf: true,
});
const LISTE = [la(1, 2025, 3), la(2, 2026, 1), la(3, 2025, 11), la(4, 2026, 3)];

describe('lohnabrechnungListe', () => {
    it('filtert nach Jahr und Monat, „alle“ lässt alles durch', () => {
        expect(filtereLohnabrechnungen(LISTE, 'alle', 'alle')).toHaveLength(4);
        expect(filtereLohnabrechnungen(LISTE, '2025', 'alle').map(x => x.id)).toEqual([1, 3]);
        expect(filtereLohnabrechnungen(LISTE, 'alle', '3').map(x => x.id)).toEqual([1, 4]);
        expect(filtereLohnabrechnungen(LISTE, '2026', '3').map(x => x.id)).toEqual([4]);
    });

    it('gruppiert nach Jahr, neuestes Jahr und neuester Monat zuerst', () => {
        expect(nachJahrGruppiert(LISTE).map(g => [g.jahr, g.eintraege.map(x => x.monat)]))
            .toEqual([[2026, [3, 1]], [2025, [11, 3]]]);
        expect(nachJahrGruppiert([])).toEqual([]);
    });

    it('bietet „Alle Jahre“ und die vorhandenen Jahre absteigend an', () => {
        expect(jahrOptionen(LISTE)).toEqual([
            { value: 'alle', label: 'Alle Jahre' }, { value: '2026', label: '2026' }, { value: '2025', label: '2025' },
        ]);
    });

    it('bietet „Alle Monate“ und zwölf Monatsnamen an', () => {
        expect(MONAT_OPTIONEN).toHaveLength(13);
        expect(MONAT_OPTIONEN[0]).toEqual({ value: 'alle', label: 'Alle Monate' });
        expect(MONAT_OPTIONEN[12]).toEqual({ value: '12', label: 'Dezember' });
    });

    it('benennt eine Abrechnung mit Monat und Jahr', () => {
        expect(lohnabrechnungTitel(la(9, 2026, 3))).toBe('März 2026');
    });
});
