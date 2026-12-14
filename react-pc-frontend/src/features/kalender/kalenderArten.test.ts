import { describe, expect, it } from 'vitest';
import { CalendarDays, Clock, Flag, GraduationCap, Plane, Stethoscope, UserX } from 'lucide-react';
import {
    ART_REIHENFOLGE, KALENDER_ARTEN, STANDARD_TERMINFARBE, TERMIN_FARBEN, abwesenheitsArt, farbFlaeche, terminAnzeigeFarbe,
} from './kalenderArten';

describe('Kalender-Arten: eine Quelle für Farbe, Icon und Namen', () => {
    it('nutzt dieselben Farben und Icons wie der Handy-Kalender', () => {
        expect(KALENDER_ARTEN.URLAUB).toMatchObject({ farbe: '#0ea5e9', Icon: Plane, bezeichnung: 'Urlaub' });
        expect(KALENDER_ARTEN.KRANKHEIT).toMatchObject({ farbe: '#64748b', Icon: Stethoscope, bezeichnung: 'Krankheit' });
        expect(KALENDER_ARTEN.ABWESEND).toMatchObject({ farbe: '#64748b', Icon: UserX, bezeichnung: 'Abwesend' });
        expect(KALENDER_ARTEN.FORTBILDUNG).toMatchObject({ farbe: '#10b981', Icon: GraduationCap, bezeichnung: 'Fortbildung' });
        expect(KALENDER_ARTEN.ZEITAUSGLEICH).toMatchObject({ farbe: '#f59e0b', Icon: Clock, bezeichnung: 'Zeitausgleich' });
        expect(KALENDER_ARTEN.FEIERTAG).toMatchObject({ farbe: '#f43f5e', Icon: Flag, bezeichnung: 'Feiertag' });
        expect(KALENDER_ARTEN.TERMIN).toMatchObject({ farbe: STANDARD_TERMINFARBE, Icon: CalendarDays, bezeichnung: 'Termin' });
    });

    it('führt jede Art genau einmal in der Legende', () => {
        expect(new Set(ART_REIHENFOLGE).size).toBe(ART_REIHENFOLGE.length);
        expect([...ART_REIHENFOLGE].sort()).toEqual(Object.keys(KALENDER_ARTEN).sort());
    });
});

describe('Terminfarben', () => {
    it('bietet weder Rot noch Pink an, Standard ist Violett', () => {
        expect(STANDARD_TERMINFARBE).toBe('#7c3aed');
        const werte = TERMIN_FARBEN.map(f => f.wert);
        expect(werte).toContain('#7c3aed');
        expect(werte).not.toContain('#dc2626');
        expect(werte).not.toContain('#db2777');
        expect(TERMIN_FARBEN.map(f => f.name)).not.toEqual(expect.arrayContaining(['Rot']));
    });

    it('zeigt alte rote und pinke Termine als Violett an', () => {
        expect(terminAnzeigeFarbe('#dc2626')).toBe('#7c3aed');
        expect(terminAnzeigeFarbe('#DB2777')).toBe('#7c3aed');
    });

    it('behält wählbare Farben und macht fehlende oder unbekannte Werte violett', () => {
        expect(terminAnzeigeFarbe('#2563eb')).toBe('#2563eb');
        expect(terminAnzeigeFarbe(null)).toBe('#7c3aed');
        expect(terminAnzeigeFarbe('rot')).toBe('#7c3aed');
    });
});

describe('Hilfen', () => {
    it('leichte Fläche aus der Grundfarbe', () => {
        expect(farbFlaeche('#0ea5e9')).toBe('#0ea5e91f');
    });

    it('unbekannte Abwesenheitsart fällt auf „Abwesend“ zurück, nie auf Urlaub', () => {
        expect(abwesenheitsArt('URLAUB')).toBe('URLAUB');
        expect(abwesenheitsArt('MUTTERSCHUTZ')).toBe('ABWESEND');
    });
});
