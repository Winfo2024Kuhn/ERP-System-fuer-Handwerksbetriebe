import { describe, expect, it } from 'vitest';
import { kontaktZeilen, mitAnrufOben } from './kontaktZeilen';
import { anruf, nachricht } from './telefonTestdaten';

const art = (zeilen: ReturnType<typeof kontaktZeilen>) => zeilen.map((z) => (z.art === 'anruf' ? `a${z.anruf.id}${z.nachricht ? `+n${z.nachricht.id}` : ''}` : `n${z.nachricht.id}`));

describe('kontaktZeilen', () => {
    it('setzt die Nachricht unter ihren Anruf und sortiert neueste zuerst', () => {
        const zeilen = kontaktZeilen(
            [anruf({ id: 1, zeitpunkt: '2026-09-28T09:00:00' }), anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00', sprachnachrichtId: 11 })],
            [nachricht({ id: 11, zeitpunkt: '2026-09-29T11:55:00' }), nachricht({ id: 12, zeitpunkt: '2026-09-29T15:00:00' })],
            { anrufeMehr: false, nachrichtenMehr: false },
        );
        expect(art(zeilen)).toEqual(['n12', 'a2+n11', 'a1']);
    });

    it('hält ältere Einträge zurück, solange eine der beiden Listen noch mehr hat', () => {
        const anrufe = [anruf({ id: 1, zeitpunkt: '2026-09-28T09:00:00' }), anruf({ id: 2, zeitpunkt: '2026-09-01T08:00:00' })];
        const nachrichten = [nachricht({ id: 12, zeitpunkt: '2026-09-20T10:00:00' }), nachricht({ id: 13, zeitpunkt: '2026-08-15T10:00:00' })];
        // Anrufe haben mehr: nichts älter als der älteste geladene Anruf (01.09.).
        expect(art(kontaktZeilen(anrufe, nachrichten, { anrufeMehr: true, nachrichtenMehr: false }))).toEqual(['a1', 'n12', 'a2']);
        // Nachrichten haben mehr: nichts älter als die älteste geladene Nachricht (15.08.) – hier alles da.
        expect(art(kontaktZeilen(anrufe, nachrichten, { anrufeMehr: false, nachrichtenMehr: true }))).toEqual(['a1', 'n12', 'a2', 'n13']);
        // Nachrichten enden früher (20.09.): der Anruf vom 01.09. wartet, bis die Nachrichten nachgeladen sind.
        expect(art(kontaktZeilen(anrufe, nachrichten.slice(0, 1), { anrufeMehr: false, nachrichtenMehr: true }))).toEqual(['a1', 'n12']);
    });

    it('liefert ohne Einträge eine leere Liste', () => {
        expect(kontaktZeilen([], [], { anrufeMehr: false, nachrichtenMehr: false })).toEqual([]);
    });
});

describe('mitAnrufOben', () => {
    const zeilen = () => kontaktZeilen(
        [anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00' }), anruf({ id: 1, zeitpunkt: '2026-09-28T09:00:00' })],
        [nachricht({ id: 12, zeitpunkt: '2026-09-29T15:00:00' })],
        { anrufeMehr: false, nachrichtenMehr: false },
    );

    it('lässt die Zeitleiste ohne nachgeladenen Anruf unverändert', () => {
        const vorher = zeilen();
        expect(mitAnrufOben(vorher, null)).toBe(vorher);
    });

    it('stellt einen älteren Anruf an den Anfang', () => {
        expect(art(mitAnrufOben(zeilen(), anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00' })))).toEqual(['a90', 'n12', 'a2', 'a1']);
    });

    it('zeigt ihn nur einmal, auch wenn er später geladen in der Zeitleiste steht, und nimmt seine Nachricht mit', () => {
        const mitNachricht = kontaktZeilen(
            [anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00' }), anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', sprachnachrichtId: 13 })],
            [nachricht({ id: 13, zeitpunkt: '2026-06-01T08:01:00' })],
            { anrufeMehr: false, nachrichtenMehr: false },
        );
        expect(art(mitAnrufOben(mitNachricht, anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', sprachnachrichtId: 13 })))).toEqual(['a90+n13', 'a2']);
    });

    it('holt die Nachricht des Anrufs aus einer eigenen Zeile zu ihm', () => {
        const einzeln = kontaktZeilen([anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00' })], [nachricht({ id: 13, zeitpunkt: '2026-06-01T08:01:00' })],
            { anrufeMehr: false, nachrichtenMehr: false });
        expect(art(mitAnrufOben(einzeln, anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', sprachnachrichtId: 13 })))).toEqual(['a90+n13', 'a2']);
    });

    it('hängt eine einzeln geholte Nachricht an, wenn sie nicht in der Zeitleiste steht', () => {
        const ohne = kontaktZeilen([anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00' })], [], { anrufeMehr: false, nachrichtenMehr: false });
        const alt = anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', sprachnachrichtId: 13 });
        expect(art(mitAnrufOben(ohne, alt, nachricht({ id: 13 })))).toEqual(['a90+n13', 'a2']);
        // Eine fremde Nachricht wird nicht angehängt.
        expect(art(mitAnrufOben(ohne, alt, nachricht({ id: 99 })))).toEqual(['a90', 'a2']);
    });
});
