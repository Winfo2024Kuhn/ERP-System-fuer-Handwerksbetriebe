import { describe, expect, it } from 'vitest';
import type { Buchung } from './kalenderTypen';
import { findeUeberschneidungen, kuerzePassend, type Kuerzung } from './ueberschneidungen';

const b = (id: number, start: string, ende: string | null, typ: Buchung['typ'] = 'ARBEIT'): Buchung => ({
    id, projektId: typ === 'PAUSE' ? -1 : id * 10, arbeitsgangId: 1, projektName: `Projekt ${id}`, arbeitsgangName: 'Montage', startZeit: start, endeZeit: ende,
    dauerMinuten: null, dauerFormatiert: null, notiz: null, typ,
});
const paare = (buchungen: Buchung[]) => findeUeberschneidungen(buchungen).map(p => [p.frueher.id, p.spaeter.id, p.minuten]);
/** Stand als [ID oder „neu aus …“, Beginn, Ende]. */
const stand = (k: Kuerzung) => k.buchungen.map(x => [x.id > 0 ? x.id : `neu aus ${x.abgeteiltVon}`, x.startZeit, x.endeZeit]);

describe('findeUeberschneidungen', () => {
    it('findet alle Paare, auch wenn ein langer Eintrag mehrere spätere umschließt', () => {
        expect(paare([b(3, '14:00', '15:00'), b(1, '07:00', '16:00'), b(2, '08:00', '09:00')])).toEqual([[1, 2, 60], [1, 3, 60]]);
    });

    it('zählt Anschlusszeiten, Abwesenheiten, offene und unmögliche Einträge nicht', () => {
        expect(paare([b(1, '07:00', '12:00'), b(2, '12:00', '13:00')])).toEqual([]);
        expect(paare([b(1, '07:00', '12:00'), b(2, '00:00', '23:00', 'URLAUB'), b(3, '08:00', null), b(4, '11:00', '10:00')])).toEqual([]);
    });

    it('vergleicht minutengenau', () => {
        expect(paare([b(1, '07:00:00', '12:00:55'), b(2, '12:00:10', '13:00:00')])).toEqual([]);
        expect(paare([b(1, '07:00', '12:15'), b(2, '12:00', '12:30', 'PAUSE')])).toEqual([[1, 2, 15]]);
    });
});

describe('kuerzePassend: Pause gegen Arbeit', () => {
    it('kürzt das Ende, teilt oder schiebt den Beginn, die Pause bleibt', () => {
        const pause = b(9, '12:00', '12:30', 'PAUSE');
        const ende = kuerzePassend([b(1, '07:00', '12:15'), pause]);
        expect(stand(ende)).toEqual([[1, '07:00', '12:00'], [9, '12:00', '12:30']]);
        expect(ende.geaenderteIds).toEqual([1]);

        const mitte = kuerzePassend([b(1, '07:00', '16:00'), pause]);
        expect(stand(mitte)).toEqual([[1, '07:00', '12:00'], [9, '12:00', '12:30'], ['neu aus 1', '12:30', '16:00']]);
        expect(mitte.zeilen.map(z => [z.vorher.id, z.teile.map(t => [t.startZeit, t.endeZeit])])).toEqual([[1, [['07:00', '12:00'], ['12:30', '16:00']]]]);
        expect(mitte.buchungen[2]).toMatchObject({ projektId: 10, arbeitsgangId: 1 });

        expect(stand(kuerzePassend([b(1, '12:10', '16:00'), pause]))).toEqual([[9, '12:00', '12:30'], [1, '12:30', '16:00']]);
    });

    it('löscht keine Arbeit, die ganz in der Pause liegt', () => {
        const k = kuerzePassend([b(1, '12:05', '12:20'), b(9, '12:00', '12:30', 'PAUSE')]);
        expect(k.hindernisse.map(h => [h.art, h.buchung.id, h.durch?.id])).toEqual([['in-pause', 1, 9]]);
    });
});

describe('kuerzePassend: gleiche Art', () => {
    it.each(['ARBEIT', 'PAUSE'] as const)('%s: der frühere endet, wo der spätere beginnt', typ => {
        expect(stand(kuerzePassend([b(1, '07:00', '12:00', typ), b(2, '11:00', '13:00', typ)]))).toEqual([[1, '07:00', '11:00'], [2, '11:00', '13:00']]);
    });

    it('teilt den früheren, wenn der spätere mitten darin liegt', () => {
        expect(stand(kuerzePassend([b(1, '07:00', '16:00'), b(2, '09:00', '10:00')]))).toEqual([[1, '07:00', '09:00'], [2, '09:00', '10:00'], ['neu aus 1', '10:00', '16:00']]);
    });

    it('gleicher Beginn: der kürzere bleibt, der längere beginnt danach', () => {
        expect(stand(kuerzePassend([b(1, '07:00', '12:00'), b(2, '07:00', '09:00')]))).toEqual([[2, '07:00', '09:00'], [1, '09:00', '12:00']]);
    });

    it('zeitgleiche Einträge muss der Nutzer selbst ändern', () => {
        const k = kuerzePassend([b(1, '07:00', '12:00'), b(2, '07:00', '12:00')]);
        expect(k.hindernisse.map(h => [h.art, h.buchung.id, h.durch?.id])).toEqual([['zeitgleich', 2, 1]]);
    });

    it('meldet einen Eintrag, den mehrere andere ganz überdecken', () => {
        const k = kuerzePassend([b(1, '08:00', '10:00'), b(2, '08:00', '09:00'), b(3, '09:00', '11:00')]);
        expect(k.hindernisse.map(h => [h.art, h.buchung.id])).toEqual([['ueberdeckt', 1]]);
    });
});

describe('kuerzePassend: mehrere Überschneidungen zusammen', () => {
    it('löst Arbeit, Arbeit und Pause in einem Zug', () => {
        expect(stand(kuerzePassend([b(1, '07:00', '12:20'), b(2, '08:00', '14:00'), b(9, '12:00', '12:30', 'PAUSE')])))
            .toEqual([[1, '07:00', '08:00'], [2, '08:00', '12:00'], [9, '12:00', '12:30'], ['neu aus 2', '12:30', '14:00']]);
    });

    it('lässt Unbeteiligte unberührt, auch Abwesenheiten und laufende Buchungen', () => {
        const andere = [b(3, '13:00:20', '15:00:40'), b(4, '16:00', null), b(-5, '00:00', null, 'URLAUB')];
        const k = kuerzePassend([b(1, '07:00', '09:00'), b(2, '08:00', '10:00'), ...andere]);
        andere.forEach(x => expect(k.buchungen).toContain(x));
        expect(k.geaenderteIds).toEqual([1]);
    });

    it('danach überschneidet sich nichts, keine Minute geht verloren und kein Eintrag ist leer', () => {
        let zufall = 7;
        const wuerfel = (bis: number) => { zufall = (zufall * 1103515245 + 12345) % 2147483648; return zufall % bis; };
        const uhr = (m: number) => `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
        const minute = (z: string | null) => Number(z!.slice(0, 2)) * 60 + Number(z!.slice(3, 5));
        const belegt = (liste: Buchung[]) => {
            const minuten = new Set<number>();
            liste.forEach(x => { for (let m = minute(x.startZeit); m < minute(x.endeZeit); m++) minuten.add(m); });
            return minuten.size;
        };
        let geloest = 0;
        for (let lauf = 0; lauf < 300; lauf++) {
            const liste = Array.from({ length: 2 + wuerfel(4) }, (_, i) => {
                const start = 360 + wuerfel(300);
                return b(i + 1, uhr(start), uhr(start + 1 + wuerfel(240)), wuerfel(4) === 0 ? 'PAUSE' : 'ARBEIT');
            });
            const k = kuerzePassend(liste);
            if (k.hindernisse.length > 0) continue;
            geloest++;
            expect(findeUeberschneidungen(k.buchungen)).toEqual([]);
            expect(belegt(k.buchungen)).toBe(belegt(liste));
            k.buchungen.forEach(x => expect(minute(x.endeZeit)).toBeGreaterThan(minute(x.startZeit)));
            liste.forEach(x => expect(k.buchungen.some(y => y.id === x.id)).toBe(true));
        }
        expect(geloest).toBeGreaterThan(100);
    });
});
