import { describe, expect, it } from 'vitest';
import type { DraftItem, EmailItem } from './emailCenterModel';
import { entwurfsVorgaben } from './entwurfsVorgaben';

const eigene = (adresse?: string) => (adresse ?? '').includes('musterbetrieb.example');
const kundenMail: EmailItem = {
    id: 1, type: 'EMAIL', direction: 'IN', subject: 'Angebot Treppe', fromAddress: 'Max Mustermann <max@example.com>',
    recipient: 'info@musterbetrieb.example', sentAt: '2026-12-01T09:30:00', htmlBody: '<p>Hallo</p><script>alert(1)</script>',
};

describe('entwurfsVorgaben', () => {
    it('übernimmt beim Entwurf Empfänger, Betreff und Text', () => {
        const entwurf: DraftItem = { id: 9, recipient: 'max@example.com', subject: 'Angebot', body: '<p>Text</p>' };
        expect(entwurfsVorgaben({ entwurf, eigeneAdresse: eigene, modus: 'reply' })).toEqual({
            empfaenger: 'max@example.com', cc: undefined, betreff: 'Angebot', text: '<p>Text</p>', zitat: undefined,
        });
    });

    it('baut beim Antworten Empfänger, „Re:“ und ein Zitat mit Absender, ohne Skripte', () => {
        const vorgaben = entwurfsVorgaben({ antwortAuf: kundenMail, eigeneAdresse: eigene, modus: 'reply' });
        expect(vorgaben.empfaenger).toContain('max@example.com');
        expect(vorgaben.betreff).toBe('Re: Angebot Treppe');
        expect(vorgaben.zitat).toContain('schrieb Max Mustermann:');
        expect(vorgaben.zitat).toContain('<p>Hallo</p>');
        expect(vorgaben.zitat).not.toContain('<script');
    });

    it('maskiert beim Weiterleiten die Kopfzeilen und lässt den Empfänger leer', () => {
        const vorgaben = entwurfsVorgaben({
            weiterleiten: { ...kundenMail, fromAddress: '<img src=x onerror=alert(1)>@example.com' }, eigeneAdresse: eigene, modus: 'reply',
        });
        expect(vorgaben.empfaenger).toBe('');
        expect(vorgaben.betreff).toBe('Fwd: Angebot Treppe');
        expect(vorgaben.zitat).toContain('Weitergeleitete Nachricht');
        expect(vorgaben.zitat).not.toContain('<img src=x');
        expect(vorgaben.zitat).not.toContain('<script');
    });
});
