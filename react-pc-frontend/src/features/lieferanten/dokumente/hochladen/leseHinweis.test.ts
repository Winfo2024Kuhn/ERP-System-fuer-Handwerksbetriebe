import { describe, expect, it } from 'vitest';
import { NICHTS_GELESEN, gelesen } from './hochladenTestdaten';
import { leseHinweis } from './leseHinweis';

describe('leseHinweis', () => {
    it('sagt, woher die Angaben kommen', () => {
        expect(leseHinweis('GELESEN', gelesen(), true)).toMatchObject({ art: 'ki', text: 'Von der KI gelesen, bitte prüfen.' });
        expect(leseHinweis('GELESEN', gelesen({ analyseQuelle: 'ZUGFeRD' }), false)).toMatchObject({ art: 'erechnung', text: 'Aus der E-Rechnung gelesen.' });
        expect(leseHinweis('GELESEN', gelesen({ analyseQuelle: 'XML' }), true)).toMatchObject({ art: 'erechnung' });
    });

    it('erklärt leere Felder je nach Ursache', () => {
        expect(leseHinweis('GELESEN', NICHTS_GELESEN, true)).toMatchObject({ art: 'warnung', text: 'Auf der Datei war nichts zu erkennen. Trag die Angaben selbst ein.' });
        expect(leseHinweis('GELESEN', NICHTS_GELESEN, false)).toMatchObject({ art: 'kiAus', text: 'Die KI ist aus. Trag die Angaben selbst ein.' });
        expect(leseHinweis('FEHLER', null, true)?.text).toBe('Die Datei konnte nicht gelesen werden. Trag die Angaben selbst ein.');
        expect(leseHinweis('ZEIT', null, true)?.text).toBe('Das Lesen dauert zu lange. Trag die Angaben selbst ein.');
        expect(leseHinweis('SELBST', null, true)).toBeNull();
    });
});
