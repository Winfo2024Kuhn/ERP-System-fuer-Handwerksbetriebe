import { describe, expect, it } from 'vitest';
import { MAX_SEITE, stillAktualisiert } from './stilleAktualisierung';

const mails = (von: number, bis: number) => Array.from({ length: bis - von + 1 }, (_, i) => ({ id: von + i }));
const ids = (liste: { id: number }[]) => liste.map(m => m.id);

describe('stillAktualisiert', () => {
    it('fragt höchstens die Server-Grenze von 200 an', () => {
        expect(MAX_SEITE).toBe(200);
    });

    it('ersetzt die Liste, solange nicht mehr als die Grenze geladen war', () => {
        const ergebnis = stillAktualisiert(mails(1, 50), [{ id: 0 }, ...mails(1, 49)], 50);
        expect(ids(ergebnis.emails)).toEqual([0, ...ids(mails(1, 49))]);
        expect(ergebnis.hasMore).toBe(true);
    });

    it('meldet kein „mehr“, wenn der Server weniger als angefragt liefert und nicht mehr geladen war', () => {
        expect(stillAktualisiert(mails(1, 30), mails(1, 29), 50).hasMore).toBe(false);
    });

    it('lässt den nachgeladenen Rest hinter der Grenze stehen', () => {
        const ergebnis = stillAktualisiert(mails(1, 250), mails(1, 200), MAX_SEITE);
        expect(ids(ergebnis.emails)).toEqual(ids(mails(1, 250)));
        expect(ergebnis.hasMore).toBe(true);
    });

    it('verliert und verdoppelt nichts, wenn oben eine neue Mail dazukam', () => {
        const ergebnis = stillAktualisiert(mails(1, 250), [{ id: 999 }, ...mails(1, 199)], MAX_SEITE);
        expect(ids(ergebnis.emails)).toEqual([999, ...ids(mails(1, 250))]);
    });

    it('nimmt eine leere Antwort bei 250 geladenen Mails als ganze Liste', () => {
        const ergebnis = stillAktualisiert(mails(1, 250), [], MAX_SEITE);
        expect(ergebnis.emails).toEqual([]);
        expect(ergebnis.hasMore).toBe(false);
    });

    it('nimmt eine kürzere Antwort als die Grenze als ganze Liste, auch wenn mehr geladen war', () => {
        const ergebnis = stillAktualisiert(mails(1, 250), mails(1, 120), MAX_SEITE);
        expect(ids(ergebnis.emails)).toEqual(ids(mails(1, 120)));
        expect(ergebnis.hasMore).toBe(false);
    });

    it('hängt bei 200 neuen Mails ohne Überschneidung die bisherige Liste lückenlos und ohne Doppelte an', () => {
        const ergebnis = stillAktualisiert(mails(1, 250), mails(1001, 1200), MAX_SEITE);
        expect(ids(ergebnis.emails)).toEqual([...ids(mails(1001, 1200)), ...ids(mails(1, 250))]);
        expect(ergebnis.hasMore).toBe(true);
    });

    it('nimmt oben gelöschte Mails heraus und schließt den Rest lückenlos an', () => {
        const neu = [...mails(1, 9), ...mails(11, 201)];
        const ergebnis = stillAktualisiert(mails(1, 250), neu, MAX_SEITE);
        expect(ids(ergebnis.emails)).toEqual([...ids(mails(1, 9)), ...ids(mails(11, 250))]);
    });
});
