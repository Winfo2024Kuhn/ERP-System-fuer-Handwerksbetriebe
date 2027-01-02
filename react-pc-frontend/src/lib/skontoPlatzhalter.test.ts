import { describe, expect, it } from 'vitest';
import { bliebOhneSkontoLeer, entferneSkontoAbsaetze, hatSkontoPlatzhalter, skontoHinweise, skontoTexte } from './skontoPlatzhalter';

const WERTE = { prozent: 2, tage: 10 };
const rechnung = { werte: WERTE, dokumentTyp: 'RECHNUNG', datumIso: '2027-01-02', brutto: 1190 };

describe('skontoTexte', () => {
    it('Rechnung: Satz und Einzelwerte mit Datum und Betrag', () => {
        expect(skontoTexte(rechnung)).toEqual({
            SKONTO: 'Bei Zahlung bis 12.01.2027 2 % Skonto (23,80 €): 1.166,20 €',
            SKONTO_PROZENT: '2', SKONTO_TAGE: '10', SKONTO_DATUM: '12.01.2027', SKONTO_BETRAG: '23,80 €', SKONTO_ZAHLBETRAG: '1.166,20 €',
        });
    });

    it.each(['ANGEBOT', 'NACHTRAGSANGEBOT', 'AUFTRAGSBESTAETIGUNG'])('%s: ohne Datum und Betrag', dokumentTyp => {
        expect(skontoTexte({ ...rechnung, werte: { prozent: 2.5, tage: 10 }, dokumentTyp })).toEqual({
            SKONTO: '2,5 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum',
            SKONTO_PROZENT: '2,5', SKONTO_TAGE: '10', SKONTO_DATUM: '', SKONTO_BETRAG: '', SKONTO_ZAHLBETRAG: '',
        });
    });

    it('ohne Skonto und auf Gutschriften immer leer', () => {
        const leer = { SKONTO: '', SKONTO_PROZENT: '', SKONTO_TAGE: '', SKONTO_DATUM: '', SKONTO_BETRAG: '', SKONTO_ZAHLBETRAG: '' };
        expect(skontoTexte({ ...rechnung, werte: null })).toEqual(leer);
        expect(skontoTexte({ ...rechnung, dokumentTyp: 'GUTSCHRIFT' })).toEqual(leer);
    });

    it('rundet wie der Server auf Cent und sagt „1 Tag“', () => {
        expect(skontoTexte({ ...rechnung, brutto: 10.05, werte: { prozent: 5, tage: 1 } })).toMatchObject({ SKONTO_BETRAG: '0,50 €', SKONTO_ZAHLBETRAG: '9,55 €' });
        expect(skontoTexte({ ...rechnung, dokumentTyp: 'ANGEBOT', werte: { prozent: 5, tage: 1 } }).SKONTO).toBe('5 % Skonto bei Zahlung innerhalb von 1 Tag nach Rechnungsdatum');
    });

    it('Rechnung, auf der nichts zu zahlen ist: alles leer wie auf dem Server', () => {
        expect(Object.values(skontoTexte({ ...rechnung, brutto: 0 })).join('')).toBe('');
    });
});

describe('entferneSkontoAbsaetze', () => {
    it('entfernt Absätze, in denen nur {{SKONTO}} steht, auch formatiert', () => {
        expect(entferneSkontoAbsaetze('<p>Oben</p><p>{{SKONTO}}</p><p>Unten</p>')).toBe('<p>Oben</p><p>Unten</p>');
        expect(entferneSkontoAbsaetze('<p style="text-align: left"><strong> {{ skonto }}&nbsp;</strong></p>')).toBe('');
    });

    it('lässt keinen leeren Aufzählungspunkt zurück', () => {
        expect(entferneSkontoAbsaetze('<ul><li><p>Oben</p></li><li><p>{{SKONTO}}</p></li></ul>')).toBe('<ul><li><p>Oben</p></li></ul>');
        expect(entferneSkontoAbsaetze('<p>A</p><ul class="x"><li><p>{{SKONTO}}</p></li></ul>')).toBe('<p>A</p>');
    });

    it('lässt Absätze mit anderem Inhalt, Bilder und leere Zeilen stehen', () => {
        for (const html of ['<p>Hinweis: {{SKONTO}}</p>', '<p><img src="a.png">{{SKONTO}}</p>', '<p></p>', '<p>{{SKONTO_TAGE}}</p>']) {
            expect(entferneSkontoAbsaetze(html)).toBe(html);
        }
    });
});

it('hatSkontoPlatzhalter erkennt alle sechs, sonst keinen', () => {
    expect(['{{SKONTO}}', '{{ skonto_prozent }}', '{{SKONTO_TAGE}}', '{{SKONTO_DATUM}}', '{{SKONTO_BETRAG}}', '{{SKONTO_ZAHLBETRAG}}'].every(t => hatSkontoPlatzhalter([t]))).toBe(true);
    expect(hatSkontoPlatzhalter(['Skonto', '{{ZAHLUNGSZIEL}}'])).toBe(false);
});

describe('skontoHinweise', () => {
    const WERTE = { prozent: 2, tage: 10 };
    const hinweise = (texte: string[], { an = true, istRechnung = true, eingesetzt = [] as string[] } = {}) =>
        skontoHinweise({ texte, skonto: an ? WERTE : null, istRechnung, eingesetzt });
    const VON_HAND = 'Im Text steht von Hand geschriebenes Skonto. Das Programm ändert es nicht mit. Lösch den Satz, das Skonto steht schon automatisch unter der Summe.';
    const OHNE_ABZUG = 'Im Text steht „ohne Abzug“, hier gibt es aber 2 % Skonto. Änder den Satz, sonst widerspricht sich das Dokument.';

    it('ein einzelner Platzhalter bliebe leer', () => {
        const leer = ['Im Text steht ein Skonto-Platzhalter, der hier leer bleibt. Nimm {{SKONTO}}, dann fällt der ganze Satz weg.'];
        expect(hinweise(['<p>{{SKONTO_PROZENT}} % in {{SKONTO_TAGE}} Tagen</p>'], { an: false })).toEqual(leer);
        expect(hinweise(['<p>bis {{SKONTO_DATUM}}</p>'], { istRechnung: false })).toEqual(leer);
        expect(hinweise(['<p>{{SKONTO_PROZENT}} %</p>'], { istRechnung: false })).toEqual([]);
        expect(hinweise(['<p>bis {{SKONTO_DATUM}}</p>'])).toEqual([]);
        expect(hinweise(['<p>{{SKONTO}}</p>'], { an: false })).toEqual([]);
    });

    it('von Hand geschriebenes Skonto, je nachdem ob es hier gilt', () => {
        expect(hinweise(['<p>Bei Zahlung in 10 Tagen 2 % <b>Skonto</b>.</p>'])).toEqual([VON_HAND]);
        expect(hinweise(['<p>2 % Skontoabzug</p>'], { an: false })).toEqual(['Im Text steht noch Skonto, obwohl es hier ausgeschaltet ist. Lösch den Satz, wenn kein Skonto gelten soll.']);
    });

    it('auch neben einem Platzhalter, aber nicht im Satz mit dem Platzhalter', () => {
        expect(hinweise(['<p>{{SKONTO}}</p><p>Dazu 3 % Skonto bei Vorkasse.</p>'])).toEqual([
            'Im Text steht von Hand geschriebenes Skonto. Das Programm ändert es nicht mit. Lösch den Satz, das Skonto steht schon über den Platzhalter im Text.',
        ]);
        expect(hinweise(['<p>{{SKONTO}}</p>', '<ul><li><p>3 % Skonto bei Vorkasse</p></li></ul>'])).toHaveLength(1);
        expect(hinweise(['<p>{{SKONTO_PROZENT}} % Skonto bis {{SKONTO_DATUM}}, danach ohne Abzug.</p>'])).toEqual([]);
        expect(hinweise(['<p>Skonto: {{SKONTO}}</p>'])).toEqual([]);
    });

    it('zählt nur sichtbaren Text, den jemand geschrieben hat', () => {
        expect(hinweise(['<p data-name="skonto">Danke</p>'])).toEqual([]);
        expect(hinweise(['<p>Diskonto</p>'])).toEqual([]);
        expect(hinweise(['<p>Bauvorhaben: Skonto&nbsp;Halle&amp;Hof</p>'], { eingesetzt: ['Skonto Halle&Hof'] })).toEqual([]);
        expect(hinweise(['<p>An: Skonto GmbH<br>Musterweg 1</p>'], { eingesetzt: ['Skonto GmbH\nMusterweg 1'] })).toEqual([]);
        expect(hinweise(['<p>Skonto-Halle: 2 % Skonto</p>'], { eingesetzt: ['Skonto-Halle'] })).toEqual([VON_HAND]);
    });

    it('„ohne Abzug“ widerspricht dem Skonto', () => {
        expect(hinweise(['<p>Zahlbar in 14 Tagen netto <b>ohne</b>&nbsp;Abzug.</p>'])).toEqual([OHNE_ABZUG]);
        expect(hinweise(['<p>Zahlbar OHNE JEDEN ABZUG.</p>'])).toEqual([OHNE_ABZUG]);
        expect(hinweise(['<p>{{SKONTO}}</p><p>Zahlbar bis {{ZAHLUNGSZIEL}} ohne Abzug.</p>'])).toEqual([OHNE_ABZUG]);
        expect(hinweise(['<p>Zahlbar ohne Abzug.</p>'], { an: false })).toEqual([]);
        expect(hinweise(['<p>Objekt „Ohne Abzug“</p>'], { eingesetzt: ['Ohne Abzug'] })).toEqual([]);
        expect(hinweise(['<p>2 % Skonto, sonst ohne Abzug.</p>'])).toEqual([VON_HAND, OHNE_ABZUG]);
    });
});

it('bliebOhneSkontoLeer: nur Textblöcke, die erst ohne Skonto leer wurden', () => {
    expect(bliebOhneSkontoLeer('<p>{{SKONTO}}</p>', '')).toBe(true);
    expect(bliebOhneSkontoLeer('<p>{{SKONTO}}</p><p>Danke</p>', '<p>Danke</p>')).toBe(false);
    expect(bliebOhneSkontoLeer('<p></p>', '<p></p>')).toBe(false);
});
