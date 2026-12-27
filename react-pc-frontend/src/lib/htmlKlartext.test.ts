/** Klartext aus HTML: Zwischenablage und KI. DSGVO: nur Dummy-Daten. */
import { describe, expect, it } from 'vitest';
import { htmlAlsZeilen } from './htmlKlartext';

describe('htmlAlsZeilen', () => {
    it.each([
        ['Block in Block nach blankem Text', '<div>Viele Grüße<div>Max Mustermann</div></div>', 'Viele Grüße\nMax Mustermann'],
        ['Text hinter einem Block', '<div><div>Viele Grüße</div>Max Mustermann</div>', 'Viele Grüße\nMax Mustermann'],
        ['Zitat im Zitat', 'Hallo<blockquote>Alt<br>Zeile 2</blockquote>Ende', 'Hallo\nAlt\nZeile 2\nEnde'],
        ['Liste und Überschrift', '<h2>Offen</h2><ul><li>Maß</li><li>Farbe</li></ul>', 'Offen\nMaß\nFarbe'],
        ['Trennlinie', 'Hallo<hr>Max', 'Hallo\nMax'],
        ['leere Absätze und Hüllen', '<div><p><br></p><p>&nbsp;</p><div><div>Hallo</div></div><br><br><p>Max</p></div>', 'Hallo\nMax'],
        ['Umbruch im Quelltext ist kein Umbruch im Text', '<p>Max\n   Mustermann</p>\n\n<p>Musterstadt</p>', 'Max Mustermann\nMusterstadt'],
        ['Fettes mitten im Wort bleibt ein Wort', '<p>Muster<b>mann</b>, <i>Max</i></p>', 'Mustermann, Max'],
        ['vorformatierter Text', '<pre>Viele Grüße\nMax</pre><div style="white-space: pre-wrap">Musterweg 5\n12345 Musterstadt</div>', 'Viele Grüße\nMax\nMusterweg 5\n12345 Musterstadt'],
        ['Stil, Skript und Kommentar', '<style>p{}</style><!-- x --><script>alert(1)</script><p>Max</p>', 'Max'],
    ])('trennt richtig: %s', (_fall, html, erwartet) => {
        expect(htmlAlsZeilen(html)).toBe(erwartet);
        expect(htmlAlsZeilen(html, { zellen: 'zeile' })).toBe(erwartet);
    });

    const TABELLE = '<table><tbody><tr><td>Max Mustermann</td><td>Musterweg 5</td></tr><tr><th>Tel.</th><td>0931 123456</td></tr></tbody></table>';
    it('stellt Zellen einer Zeile nebeneinander', () => {
        expect(htmlAlsZeilen(TABELLE)).toBe('Max Mustermann Musterweg 5\nTel. 0931 123456');
    });
    it('gibt auf Wunsch jeder Zelle eine eigene Zeile', () => {
        expect(htmlAlsZeilen(TABELLE, { zellen: 'zeile' })).toBe('Max Mustermann\nMusterweg 5\nTel.\n0931 123456');
    });
    it('liefert für nichts einen leeren Text', () => {
        expect(htmlAlsZeilen(null)).toBe('');
        expect(htmlAlsZeilen('<p> </p>')).toBe('');
    });
});
