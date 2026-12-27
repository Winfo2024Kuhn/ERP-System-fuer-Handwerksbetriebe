/**
 * Tests fuer die gemeinsamen HTML-Bausteine der Mail-Editoren.
 * Schwerpunkt: nichts Ungeprueftes landet im angezeigten Editor oder im Versand.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { markiereStammtext } from './stammtext';
import {
    hatSignaturRahmen,
    hatZitiertenVerlauf,
    htmlFuerVersand,
    ladeStandardSignatur,
    setzeEditorHtml,
    signaturAlsEditorHtml,
    zerlegeEditorHtml,
} from './mailEditorHtml';

const BOESE = '<img src="x" onerror="alert(1)"><script>alert(2)</script>';
const SIGNATUR = '<div class="email-signature"><p>Max Mustermann</p></div>';
/** Signatur aus einem Signatur-Generator: das Wort steckt nur in der Bild-Adresse, nicht in einer Klasse. */
const GENERATOR_SIGNATUR = '<table><tbody><tr><td>'
    + '<img src="https://cdn.example.com/tools/email-signature-generator/icons/phone-icon-dark.png" alt="Telefon">'
    + ' 0123 456789</td></tr><tr><td>Max Mustermann</td></tr></tbody></table>';

const FREIGABE = '<div style="margin:24px 0;border-left:3px solid #500010;"><p>Online annehmen</p>'
    + '<table><tbody><tr><td><a href="https://example.org/a">Jetzt ansehen</a></td></tr></tbody></table></div>';

let fetchMock: ReturnType<typeof vi.fn>;

function antwort(daten: unknown, status = 200) {
    return Promise.resolve(new Response(status === 204 ? null : JSON.stringify(daten), { status }));
}

beforeEach(() => {
    fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('hatSignaturRahmen', () => {
    it('erkennt den Rahmen nur an der Klasse email-signature', () => {
        expect(hatSignaturRahmen(SIGNATUR)).toBe(true);
        expect(hatSignaturRahmen('<p>Hallo</p><div class="mail email-signature"><p>Max</p></div>')).toBe(true);
    });

    it('wertet das Wort in Adressen, Text oder anderen Attributen nicht als Rahmen', () => {
        expect(hatSignaturRahmen(GENERATOR_SIGNATUR)).toBe(false);
        expect(hatSignaturRahmen('<p>Thema: email-signature</p>')).toBe(false);
        expect(hatSignaturRahmen('<div id="email-signature" class="email-signature-alt">Max</div>')).toBe(false);
        expect(hatSignaturRahmen('')).toBe(false);
    });

    it('führt beim Prüfen keinen Code aus', () => {
        const alarm = vi.fn();
        vi.stubGlobal('alert', alarm);
        expect(hatSignaturRahmen(BOESE)).toBe(false);
        expect(alarm).not.toHaveBeenCalled();
    });
});

describe('signaturAlsEditorHtml', () => {
    it('bereinigt und rahmt eine Signatur ein', () => {
        const html = signaturAlsEditorHtml(`<p>Max Mustermann</p>${BOESE}`);
        expect(html).toMatch(/^<div class="email-signature" style="[^"]+">/);
        expect(html).toContain('<p>Max Mustermann</p>');
        expect(html).not.toMatch(/onerror|<script/);
    });

    it('rahmt eine schon eingerahmte Signatur nicht doppelt ein', () => {
        expect(signaturAlsEditorHtml(SIGNATUR)).toBe(SIGNATUR);
    });

    it('rahmt eine Generator-Signatur ein, auch wenn eine Bild-Adresse email-signature enthält', () => {
        const html = signaturAlsEditorHtml(GENERATOR_SIGNATUR);
        const dom = new DOMParser().parseFromString(html, 'text/html');
        expect(dom.querySelectorAll('.email-signature')).toHaveLength(1);
        expect(dom.querySelector('.email-signature > table')).not.toBeNull();
    });

    it('rahmt eine gerahmte Generator-Signatur genau einmal', () => {
        const einmal = signaturAlsEditorHtml(GENERATOR_SIGNATUR);
        expect(signaturAlsEditorHtml(einmal)).toBe(einmal);
    });

    it('behaelt eingebettete Logos (data:image)', () => {
        const logo = '<img src="data:image/png;base64,AAAA" alt="Logo">';
        expect(signaturAlsEditorHtml(logo)).toContain('src="data:image/png;base64,AAAA"');
    });

    it('liefert bei leerer Signatur einen leeren String', () => {
        expect(signaturAlsEditorHtml('   ')).toBe('');
        expect(signaturAlsEditorHtml(null)).toBe('');
    });
});

describe('ladeStandardSignatur', () => {
    it('fragt mit Benutzer-ID an und liefert die bereinigte Signatur', async () => {
        fetchMock.mockReturnValue(antwort({ html: `<p>Max Mustermann</p>${BOESE}` }));
        const sig = await ladeStandardSignatur(7);
        expect(fetchMock).toHaveBeenCalledWith('/api/email/signatures/default?frontendUserId=7');
        expect(sig).toContain('Max Mustermann');
        expect(sig).not.toMatch(/onerror|<script/);
    });

    it('fragt ohne Benutzer die allgemeine Signatur an', async () => {
        fetchMock.mockReturnValue(antwort({ html: '<p>Gruß</p>' }));
        await ladeStandardSignatur(null);
        expect(fetchMock).toHaveBeenCalledWith('/api/email/signatures/default');
    });

    it('liefert leer bei 204, Fehlerstatus oder Netzwerkfehler', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        fetchMock.mockReturnValueOnce(antwort(null, 204));
        expect(await ladeStandardSignatur(1)).toBe('');
        fetchMock.mockReturnValueOnce(antwort({}, 500));
        expect(await ladeStandardSignatur(1)).toBe('');
        fetchMock.mockRejectedValueOnce(new Error('offline'));
        expect(await ladeStandardSignatur(1)).toBe('');
    });
});

describe('setzeEditorHtml', () => {
    it('schreibt nur bereinigtes HTML in den Editor und liefert es zurueck', () => {
        const editor = document.createElement('div');
        const gesetzt = setzeEditorHtml(editor, `<p>Hallo</p>${BOESE}`);
        expect(gesetzt).toBe('<p>Hallo</p><img src="x">');
        expect(editor.innerHTML).toBe(gesetzt);
    });

    it('liefert ohne Editor trotzdem das bereinigte HTML', () => {
        expect(setzeEditorHtml(null, BOESE)).toBe('<img src="x">');
    });
});

describe('htmlFuerVersand', () => {
    it('entfernt Skripte, Handler, style-Bloecke und contenteditable', () => {
        const html = htmlFuerVersand(`<p contenteditable="true">Hallo</p><style>p{color:red}</style>${BOESE}<a href="javascript:alert(1)">Link</a>`);
        expect(html).not.toMatch(/onerror|<script|<style|contenteditable|javascript:/);
        expect(html).toContain('<p>Hallo</p>');
        expect(html).toContain('Link');
    });

    it('behaelt Tabellen mit Inline-Stil und eingebettete Bilder', () => {
        const tabelle = '<table style="border-collapse: collapse;"><tbody><tr><td style="padding: 8px;">8,0</td></tr></tbody></table>';
        const logo = '<img src="data:image/png;base64,AAAA">';
        expect(htmlFuerVersand(tabelle + logo)).toBe(tabelle + logo);
    });

    it('liefert bei leerer Eingabe einen leeren String', () => {
        expect(htmlFuerVersand(undefined)).toBe('');
    });

    it('macht nackte Adressen zu Links, ohne den Punkt am Satzende', () => {
        expect(htmlFuerVersand('<p>siehe https://onedrive.example.com/f/c/abc?e=x.</p>'))
            .toBe('<p>siehe <a href="https://onedrive.example.com/f/c/abc?e=x">https://onedrive.example.com/f/c/abc?e=x</a>.</p>');
    });

    it('verlinkt vorhandene Links und Signatur-Links nicht doppelt', () => {
        const html = htmlFuerVersand(
            '<p><a href="https://onedrive.example.com/f/c/abc">Hier klicken</a></p>'
            + '<div class="email-signature"><a href="mailto:max@example.com">max@example.com</a> · www.example.com</div>',
        );
        expect(html).toBe(
            '<p><a href="https://onedrive.example.com/f/c/abc">Hier klicken</a></p>'
            + '<div class="email-signature"><a href="mailto:max@example.com">max@example.com</a> · <a href="https://www.example.com">www.example.com</a></div>',
        );
    });

    it('verlinkt keine gefährlichen Adressen und lässt maskiertes HTML Text', () => {
        const html = htmlFuerVersand('<p>javascript:alert(1) &lt;img src=x onerror=alert(1)&gt;</p>');
        expect(html).toBe('<p>javascript:alert(1) &lt;img src=x onerror=alert(1)&gt;</p>');
    });
});

describe('Stammtext im Versand', () => {
    it.each([
        '<p>Sehr geehrter Herr Mustermann,</p><p>im Anhang <b>das Angebot</b>.<br>Fragen an max@example.org</p>',
        'Guten Tag,<br><br>siehe www.example.org<br><table><tbody><tr><td>Knopf</td></tr></tbody></table>',
        FREIGABE,
    ])('verschickt eine unbearbeitete Vorlage genau wie ohne Markierung', (vorlage) => {
        expect(htmlFuerVersand(markiereStammtext(vorlage))).toBe(htmlFuerVersand(vorlage));
    });
});

describe('zerlegeEditorHtml', () => {
    it('hält den Kasten zum Online-Annehmen nicht für ein Zitat, auch wenn der Nutzer ihn ändert', () => {
        const markiert = markiereStammtext(`<p>Anbei.</p>${FREIGABE}`);
        for (const html of [markiert, markiert.replace('Online annehmen', 'Online ansehen')]) {
            expect(zerlegeEditorHtml(html).zitatHtml).toBe('');
            expect(hatZitiertenVerlauf(html)).toBe(false);
        }
        expect(zerlegeEditorHtml(`${markiert}<div style="border-left: 1px solid">Alt</div>`).zitatHtml).toContain('>Alt<');
    });

    it('trennt eigenen Text als HTML, Signatur und Zitat', () => {
        const teile = zerlegeEditorHtml(
            `<p>Sehr geehrte Damen und Herren,</p><p><br></p><p>bitte um <b>Angebot</b>.<br>Danke</p>${SIGNATUR}<div class="email-quote">Alte Nachricht</div>`,
        );
        expect(teile.eigenerHtml).toBe('<p>Sehr geehrte Damen und Herren,</p><p><br></p><p>bitte um <b>Angebot</b>.<br>Danke</p>');
        expect(teile.signaturHtml).toBe(SIGNATUR);
        expect(teile.zitatHtml).toBe('<div class="email-quote">Alte Nachricht</div>');
    });

    it('behält Tabellen im eigenen HTML, leere Zeilen vor Signatur und Zitat fallen weg', () => {
        const tabelle = '<table><tbody><tr><td>Träger</td><td>2 Stk</td></tr></tbody></table>';
        expect(zerlegeEditorHtml(`<p>Positionen:</p>${tabelle}<p><br></p>\n${SIGNATUR}<br><div class="email-quote">Alt</div>`).eigenerHtml)
            .toBe(`<p>Positionen:</p>${tabelle}`);
    });

    it('erkennt Zitate am Rand-Stil, wenn die Klasse fehlt', () => {
        const teile = zerlegeEditorHtml('<p>Text</p><div style="border-left: 3px solid #ccc">Zitat</div>');
        expect(teile.zitatHtml).toContain('>Zitat<');
        expect(teile.eigenerHtml).toBe('<p>Text</p>');
    });
});

describe('hatZitiertenVerlauf', () => {
    it('erkennt eine zitierte Mail mit Text', () => {
        expect(hatZitiertenVerlauf(`<p>Text</p>${SIGNATUR}<div class="email-quote">Alte Nachricht</div>`)).toBe(true);
        expect(hatZitiertenVerlauf(`<p>Text</p>${SIGNATUR}`)).toBe(false);
        expect(hatZitiertenVerlauf('<p>Text</p><div class="email-quote"> </div>')).toBe(false);
    });
});
