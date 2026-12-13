import { describe, expect, it } from 'vitest';
import type { EmailItem } from './emailCenterModel';
import { emailCenterPfad, ohneVerdacht, verdachtFilterAktiv, verdachtGrund } from './spamVerdacht';

const mail = (id: number, teil: Partial<EmailItem> = {}): EmailItem => ({ id, type: 'EMAIL', direction: 'IN', ...teil });

describe('verdachtFilterAktiv – Filter „Vielleicht Spam“ aus der Adresse', () => {
    it('gilt nur im Posteingang und nur mit verdacht=true', () => {
        expect(verdachtFilterAktiv('inbox', new URLSearchParams('verdacht=true'))).toBe(true);
        expect(verdachtFilterAktiv('inbox', new URLSearchParams(''))).toBe(false);
        expect(verdachtFilterAktiv('inbox', new URLSearchParams('verdacht=1'))).toBe(false);
        expect(verdachtFilterAktiv('spam', new URLSearchParams('verdacht=true'))).toBe(false);
        expect(verdachtFilterAktiv('newsletter', new URLSearchParams('verdacht=true'))).toBe(false);
    });
});

describe('emailCenterPfad – Adresse im E-Mail-Center, behält den Filter', () => {
    it('baut Ordner und Mail ohne Filter', () => {
        expect(emailCenterPfad('inbox')).toBe('/emails/inbox');
        expect(emailCenterPfad('spam', 12)).toBe('/emails/spam/12');
    });

    it('hängt den Filter an, damit ein Klick auf eine Mail ihn nicht verliert', () => {
        expect(emailCenterPfad('inbox', null, true)).toBe('/emails/inbox?verdacht=true');
        expect(emailCenterPfad('inbox', 7, true)).toBe('/emails/inbox/7?verdacht=true');
    });
});

describe('ohneVerdacht – Hinweis nach „Kein Spam“ an Ort und Stelle entfernen', () => {
    it('nimmt nur bei den genannten Mails Hinweis und Grund weg', () => {
        const liste = [
            mail(1, { spamVerdacht: true, spamVerdachtGrund: 'Die Prüfung war nicht eindeutig.' }),
            mail(2, { spamVerdacht: true, spamVerdachtGrund: 'Die KI war sich nicht sicher.' }),
        ];
        const ergebnis = ohneVerdacht(liste, [1]);
        expect(ergebnis[0]).toMatchObject({ id: 1, spamVerdacht: false, spamVerdachtGrund: null });
        expect(ergebnis[1]).toBe(liste[1]);
    });

    it('gibt bei unbetroffener Liste dieselbe Liste zurück (kein unnötiges Neuzeichnen)', () => {
        const liste = [mail(1), mail(2)];
        expect(ohneVerdacht(liste, [5])).toBe(liste);
    });
});

describe('verdachtGrund – Grund nur als Text, ohne Leerzeilen', () => {
    it('zeigt den Satz des Servers unverändert', () => {
        expect(verdachtGrund(mail(1, { spamVerdachtGrund: 'Der Absendername passt nicht zur Adresse.' })))
            .toBe('Der Absendername passt nicht zur Adresse.');
    });

    it('liefert null ohne Grund oder bei leerem Text', () => {
        expect(verdachtGrund(mail(1))).toBeNull();
        expect(verdachtGrund(mail(1, { spamVerdachtGrund: '   ' }))).toBeNull();
    });
});
