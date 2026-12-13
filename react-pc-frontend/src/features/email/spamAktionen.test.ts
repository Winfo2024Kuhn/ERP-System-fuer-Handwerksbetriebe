import { describe, expect, it } from 'vitest';
import { EINORDNUNG, einordnungsKnoepfe, nichtVerschobenText, verschobenText } from './spamAktionen';

describe('einordnungsKnoepfe – ein Satz Knöpfe für Kopf der Mail und Sammelleiste', () => {
    it('bietet im Spam-Ordner nur „Kein Spam“', () => {
        expect(einordnungsKnoepfe('spam', true)).toEqual(['keinSpam']);
    });

    it('bietet im Newsletter-Ordner „Kein Newsletter“, „Newsletter bestätigen“ und zuletzt „Als Spam markieren“', () => {
        expect(einordnungsKnoepfe('newsletter', true)).toEqual(['keinNewsletter', 'newsletterBestaetigen', 'spam']);
    });

    it('lässt „Als Spam markieren“ weg, wenn keine Mail in den Spam darf (zugeordnet)', () => {
        expect(einordnungsKnoepfe('newsletter', false)).toEqual(['keinNewsletter', 'newsletterBestaetigen']);
        expect(einordnungsKnoepfe('inbox', false)).toEqual([]);
    });

    it.each(['inbox', 'projects', 'unassigned', 'starred', null] as const)('bietet in %s „Als Spam markieren“', (ordner) => {
        expect(einordnungsKnoepfe(ordner, true)).toEqual(['spam']);
    });

    it.each(['sent', 'trash', 'drafts'] as const)('bietet in %s keinen Einordnungs-Knopf', (ordner) => {
        expect(einordnungsKnoepfe(ordner, true)).toEqual([]);
    });

    it('beschriftet die Knöpfe nach dem Spec (Knopf → Kategorie)', () => {
        expect(EINORDNUNG.spam.label).toBe('Als Spam markieren');
        expect(EINORDNUNG.keinSpam.label).toBe('Kein Spam');
        expect(EINORDNUNG.keinNewsletter.label).toBe('Kein Newsletter');
        expect(EINORDNUNG.newsletterBestaetigen.label).toBe('Newsletter bestätigen');
        expect(EINORDNUNG.spam.pfad).toBe('mark-spam');
        expect(EINORDNUNG.keinSpam.pfad).toBe('mark-not-spam');
        expect(EINORDNUNG.keinNewsletter.pfad).toBe('mark-not-newsletter');
        expect(EINORDNUNG.newsletterBestaetigen.pfad).toBe('confirm-newsletter');
    });
});

describe('Meldungen der Einordnung', () => {
    it('meldet Erfolge in Einzahl und Mehrzahl, nie mit 0', () => {
        expect(EINORDNUNG.spam.erfolg(1)).toBe('Als Spam markiert.');
        expect(EINORDNUNG.spam.erfolg(3)).toBe('3 E-Mails als Spam markiert.');
        expect(EINORDNUNG.keinSpam.erfolg(1)).toBe('Kein Spam. Die E-Mail liegt wieder im Posteingang.');
        expect(EINORDNUNG.keinSpam.erfolg(2)).toBe('2 E-Mails liegen wieder im Posteingang.');
        expect(EINORDNUNG.keinNewsletter.erfolg(1)).toBe('Kein Newsletter. Die E-Mail liegt wieder im Posteingang.');
        expect(EINORDNUNG.newsletterBestaetigen.erfolg(1)).toBe('Newsletter bestätigt.');
        expect(EINORDNUNG.newsletterBestaetigen.erfolg(4)).toBe('4 Newsletter bestätigt.');
    });

    it('nennt bei Teilfehlern „n von m“ und was zu tun ist', () => {
        expect(EINORDNUNG.spam.teilFehler(1, 2)).toBe('1 von 2 E-Mails konnten nicht als Spam markiert werden. Bitte noch einmal versuchen.');
        expect(EINORDNUNG.keinSpam.teilFehler(2, 5))
            .toBe('2 von 5 E-Mails konnten nicht zurück in den Posteingang gelegt werden. Bitte noch einmal versuchen.');
        expect(EINORDNUNG.newsletterBestaetigen.teilFehler(1, 3)).toBe('1 von 3 Newsletter konnten nicht bestätigt werden. Bitte noch einmal versuchen.');
    });

    it('sagt bei jedem Fehler, was zu tun ist', () => {
        for (const regel of Object.values(EINORDNUNG)) {
            expect(regel.fehler).toMatch(/Bitte noch einmal versuchen\.$/);
            expect(regel.teilFehler(1, 2)).toMatch(/Bitte noch einmal versuchen\.$/);
        }
    });

    it('„Kein Spam“ am Hinweis „Vielleicht Spam“ nimmt nur den Hinweis weg, die Mail bleibt liegen', () => {
        const regel = EINORDNUNG.verdachtVerwerfen;
        expect(regel.pfad).toBe('mark-not-spam');
        expect(regel.label).toBe('Kein Spam');
        expect(regel.bleibtLiegen).toBe(true);
        expect(EINORDNUNG.spam.bleibtLiegen).toBeFalsy();
        expect(regel.erfolg(1)).toBe('Hinweis entfernt. Die E-Mail bleibt im Posteingang.');
        expect(regel.erfolg(2)).toBe('Hinweis bei 2 E-Mails entfernt.');
        expect(regel.fehler).toBe('Der Hinweis konnte nicht entfernt werden. Bitte noch einmal versuchen.');
        expect(regel.teilFehler(1, 3)).toBe('Bei 1 von 3 E-Mails konnte der Hinweis nicht entfernt werden. Bitte noch einmal versuchen.');
    });

    it('bietet „Kein Spam“ für den Hinweis nie im Menü oder in der Sammelleiste an', () => {
        for (const ordner of ['inbox', 'newsletter', 'spam', null] as const) {
            expect(einordnungsKnoepfe(ordner, true)).not.toContain('verdachtVerwerfen');
        }
    });

    it('meldet Verschieben mit Zielordner', () => {
        expect(verschobenText(1, 'Spam')).toBe('E-Mail nach Spam verschoben.');
        expect(verschobenText(4, 'Posteingang')).toBe('4 E-Mails nach Posteingang verschoben.');
    });

    it('erklärt nicht verschobene Mails; bei Spam als Ziel liegt es an der Zuordnung', () => {
        expect(nichtVerschobenText(1, 1, 'spam')).toBe('Die E-Mail gehört zu einem Projekt, einer Anfrage oder einem Lieferanten und bleibt, wo sie ist.');
        expect(nichtVerschobenText(2, 5, 'spam')).toBe('2 von 5 E-Mails gehören zu einem Projekt, einer Anfrage oder einem Lieferanten und bleiben, wo sie sind.');
        expect(nichtVerschobenText(1, 1, 'inbox')).toBe('Die E-Mail wurde nicht verschoben.');
        expect(nichtVerschobenText(3, 4, 'newsletter')).toBe('3 von 4 E-Mails wurden nicht verschoben.');
    });
});
