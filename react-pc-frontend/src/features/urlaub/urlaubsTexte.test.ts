import { describe, expect, it } from 'vitest';
import { abwesenheitLink, kostenSatz, rueckzugFrage, sperrGrund, statusText, zurueckziehenFrage } from './urlaubsTexte';
import type { MeinAntrag } from './meinUrlaubApi';

const antrag: MeinAntrag = { id: 3, typ: 'URLAUB', von: '2026-12-23', bis: '2027-01-10', status: 'OFFEN', bemerkung: null, rueckzug: 'SOFORT', abwesenheitVorschlagen: false };

describe('Texte zu den eigenen Anträgen', () => {
    it('sagt, was der Urlaub kostet und was übrig bleibt', () => {
        expect(kostenSatz({ arbeitstage: 8, verbleibend: 20, reicht: true })).toBe('Kostet 8 Urlaubstage, danach bleiben 12.');
        expect(kostenSatz({ arbeitstage: 1, verbleibend: 2, reicht: true })).toBe('Kostet 1 Urlaubstag, danach bleibt 1.');
        expect(kostenSatz({ arbeitstage: 0.5, verbleibend: 12.5, reicht: true })).toBe('Kostet 0,5 Urlaubstage, danach bleiben 12.');
        expect(kostenSatz({ arbeitstage: 0, verbleibend: 12, reicht: true })).toBe('In diesem Zeitraum liegt kein Arbeitstag.');
    });

    it('ohne Kontingent (Geschäftsführung) ohne Rest', () => {
        expect(kostenSatz({ arbeitstage: 8, verbleibend: null, reicht: true })).toBe('Das sind 8 Arbeitstage.');
    });

    it('reicht es nicht, steht klar da, was fehlt', () => {
        expect(kostenSatz({ arbeitstage: 8, verbleibend: 5, reicht: false })).toBe('Das reicht nicht: Du brauchst 8 Urlaubstage, hast aber nur noch 5.');
        // Rest aus dem Vorjahr verfällt mitten im Zeitraum: Die Zahlen allein erklären es nicht.
        expect(kostenSatz({ arbeitstage: 8, verbleibend: 9, reicht: false })).toBe('Das reicht nicht: Ein Teil deines Resturlaubs verfällt vor diesen Tagen.');
    });

    it('nennt den Grund am gesperrten Knopf', () => {
        const eingabe = { typ: 'URLAUB' as const, von: '', bis: '', bemerkung: '' };
        expect(sperrGrund(eingabe, null)).toBe('Wähl den ersten Tag aus.');
        expect(sperrGrund({ ...eingabe, von: '2026-12-23' }, null)).toBe('Wähl den letzten Tag aus.');
        expect(sperrGrund({ ...eingabe, von: '2026-12-23', bis: '2026-12-01' }, null)).toBe('Der letzte Tag liegt vor dem ersten.');
        expect(sperrGrund({ ...eingabe, von: '2026-12-23', bis: '2027-01-10' }, { arbeitstage: 8, verbleibend: 5, reicht: false })).toBe('Dein Resturlaub reicht nicht.');
        expect(sperrGrund({ ...eingabe, typ: 'FORTBILDUNG', von: '2026-12-23', bis: '2027-01-10' }, { arbeitstage: 8, verbleibend: 5, reicht: false })).toBeUndefined();
    });

    it('Rückfrage mit richtigem Artikel je Art', () => {
        expect(zurueckziehenFrage(antrag)).toBe('Deinen Urlaubsantrag vom 23.12.2026 bis 10.01.2027 zurückziehen? Du kannst danach jederzeit neu beantragen.');
        expect(zurueckziehenFrage({ ...antrag, typ: 'KRANKHEIT', bis: antrag.von })).toMatch(/^Deine Krankmeldung am 23.12.2026 zurückziehen\?/);
    });

    it('Rückfrage bei Genehmigtem: Ein Admin muss zustimmen, bis dahin bleibt alles bestehen', () => {
        const genehmigt: MeinAntrag = { ...antrag, status: 'GENEHMIGT', rueckzug: 'MIT_GENEHMIGUNG' };
        expect(rueckzugFrage(genehmigt)).toBe('Dein Urlaub vom 23.12.2026 bis 10.01.2027 bleibt bestehen, bis ein Admin zustimmt.');
        expect(rueckzugFrage({ ...genehmigt, typ: 'ZEITAUSGLEICH', bis: antrag.von })).toBe('Dein Zeitausgleich am 23.12.2026 bleibt bestehen, bis ein Admin zustimmt.');
        expect(rueckzugFrage({ ...genehmigt, typ: 'FORTBILDUNG' })).toMatch(/^Deine Fortbildung vom/);
        expect(rueckzugFrage({ ...genehmigt, typ: 'KRANKHEIT' })).toMatch(/^Deine Krankmeldung vom/);
    });

    it('Geschäftsführung: Genehmigtes wird ohne Admin sofort storniert, das steht in der Rückfrage', () => {
        expect(zurueckziehenFrage({ ...antrag, status: 'GENEHMIGT' })).toBe('Deinen Urlaubsantrag vom 23.12.2026 bis 10.01.2027 zurückziehen? Er wird sofort storniert, eingetragene Tage verschwinden aus dem Kalender.');
    });

    it('zeigt Status in Klartext und baut den Link zur Abwesenheit', () => {
        expect(statusText('STORNIERT')).toBe('Storniert');
        expect(abwesenheitLink(antrag)).toBe('/email-einstellungen?reiter=abwesenheit&von=2026-12-23&bis=2027-01-10');
    });
});
