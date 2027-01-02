import { describe, expect, it } from 'vitest';
import { bliebOhneSkontoLeer, entferneSkontoAbsaetze, hatSkontoPlatzhalter, skontoHinweis, skontoTexte } from './skontoPlatzhalter';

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

describe('skontoHinweis', () => {
    const hinweis = (texte: string[], an = true, istRechnung = true) => skontoHinweis({ texte, an, istRechnung });

    it('ein einzelner Platzhalter bliebe leer', () => {
        const leer = 'Im Text steht ein Skonto-Platzhalter, der hier leer bleibt. Nimm {{SKONTO}}, dann fällt der ganze Satz weg.';
        expect(hinweis(['<p>{{SKONTO_PROZENT}} % in {{SKONTO_TAGE}} Tagen</p>'], false)).toBe(leer);
        expect(hinweis(['<p>bis {{SKONTO_DATUM}}</p>'], true, false)).toBe(leer);
        expect(hinweis(['<p>{{SKONTO_PROZENT}} %</p>'], true, false)).toBeNull();
        expect(hinweis(['<p>bis {{SKONTO_DATUM}}</p>'])).toBeNull();
        expect(hinweis(['<p>{{SKONTO}}</p>'], false)).toBeNull();
    });

    it('von Hand geschriebenes Skonto, je nachdem ob es hier gilt', () => {
        expect(hinweis(['<p>Bei Zahlung in 10 Tagen 2 % <b>Skonto</b>.</p>'])).toBe('Im Text steht von Hand geschriebenes Skonto. Das Programm ändert es nicht mit. Lösch den Satz, das Skonto steht schon automatisch unter der Summe.');
        expect(hinweis(['<p>2 % Skontoabzug</p>'], false)).toBe('Im Text steht noch Skonto, obwohl es hier ausgeschaltet ist. Lösch den Satz, wenn kein Skonto gelten soll.');
    });

    it('zählt nur sichtbaren Text und keinen Text mit Platzhalter', () => {
        expect(hinweis(['<p data-name="skonto">Danke</p>'])).toBeNull();
        expect(hinweis(['<p>Skonto: {{SKONTO}}</p>'])).toBeNull();
        expect(hinweis(['<p>Diskonto</p>'])).toBeNull();
    });
});

it('bliebOhneSkontoLeer: nur Textblöcke, die erst ohne Skonto leer wurden', () => {
    expect(bliebOhneSkontoLeer('<p>{{SKONTO}}</p>', '')).toBe(true);
    expect(bliebOhneSkontoLeer('<p>{{SKONTO}}</p><p>Danke</p>', '<p>Danke</p>')).toBe(false);
    expect(bliebOhneSkontoLeer('<p></p>', '<p></p>')).toBe(false);
});
