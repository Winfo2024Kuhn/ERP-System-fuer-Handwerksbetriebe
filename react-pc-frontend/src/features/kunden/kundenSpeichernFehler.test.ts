import { describe, expect, it } from 'vitest';
import { kundenSpeichernFehler } from './kundenSpeichernFehler';

describe('kundenSpeichernFehler', () => {
    it('nimmt bei Prüffehlern die Feldmeldungen statt der allgemeinen Meldung und erkennt den Geburtstag', () => {
        const body = {
            status: 400,
            message: 'Die Eingaben sind unvollstaendig oder ungueltig.',
            fields: [{ field: 'geburtstag', label: 'Geburtstag', message: 'Der Geburtstag darf nicht in der Zukunft liegen.' }],
        };
        expect(kundenSpeichernFehler(body)).toEqual({ meldung: 'Der Geburtstag darf nicht in der Zukunft liegen.', geburtstag: true });
    });

    it('verbindet mehrere Feldmeldungen', () => {
        const body = { message: 'x', fields: [{ field: 'name', message: 'Name fehlt.' }, { field: 'plz', message: 'PLZ falsch.' }] };
        expect(kundenSpeichernFehler(body)).toEqual({ meldung: 'Name fehlt. PLZ falsch.', geburtstag: false });
    });

    it('nimmt sonst die Meldung des Servers, ohne alles den Ersatztext', () => {
        expect(kundenSpeichernFehler({ message: 'Kundennummer ist bereits vergeben.' })).toEqual({ meldung: 'Kundennummer ist bereits vergeben.', geburtstag: false });
        expect(kundenSpeichernFehler(null)).toEqual({ meldung: 'Speichern fehlgeschlagen.', geburtstag: false });
        expect(kundenSpeichernFehler({ fields: 'kaputt' })).toEqual({ meldung: 'Speichern fehlgeschlagen.', geburtstag: false });
    });
});
