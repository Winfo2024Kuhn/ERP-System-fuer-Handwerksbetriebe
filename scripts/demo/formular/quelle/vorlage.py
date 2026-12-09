"""Baut die Formular-Vorlage "Standard" der Demo-Firma (Speicherformat wie
react-pc-frontend/src/components/formularwesen/vorlagenFormat.ts): Briefbogen als
Hintergrund, darauf die Felder als Textblöcke mit Platzhaltern. Positionen in pt
(A4 595 × 842, Ursprung oben links), Anschrift nach DIN 5008 Form B, Text ab 25 mm vom linken Rand.
Aufruf über erzeugen.sh; schreibt ../standard.json."""
import base64, json, pathlib, urllib.parse

hier = pathlib.Path(__file__).resolve().parent
def bild(name):
    return 'data:image/png;base64,' + base64.b64encode((hier.parent / name).read_bytes()).decode()

GRAU, DUNKEL, ROSE = '#64748b', '#0f172a', '#e11d48'
bloecke = [
    # Seite 1
    ('adresse', 1, 71, 178, 227, 76, '{{KUNDENADRESSE}}', {'fontSize': 10, 'fontWeight': '400', 'color': DUNKEL}),
    ('text', 1, 354, 140, 70, 62, 'Dokument-Nr.\nDatum\nKunden-Nr.\nProjekt-Nr.', {'fontSize': 8.5, 'fontWeight': '400', 'color': GRAU}),
    ('text', 1, 426, 140, 127, 62, '{{DOKUMENTNUMMER}}\n{{DATUM}}\n{{KUNDENNUMMER}}\n{{PROJEKTNUMMER}}', {'fontSize': 8.5, 'fontWeight': '700', 'color': DUNKEL}),
    ('text', 1, 71, 266, 482, 26, '{{DOKUMENTTYP}}', {'fontSize': 16, 'fontWeight': '700', 'color': ROSE}),
    ('text', 1, 71, 292, 482, 24, '{{BETREFF}}', None),
    ('table', 1, 71, 324, 482, 448, None, None),
    # Folgeseiten
    ('text', 2, 71, 44, 300, 16, '{{DOKUMENTTYP}} {{DOKUMENTNUMMER}}', {'fontSize': 8.5, 'fontWeight': '700', 'color': DUNKEL}),
    ('seitenzahl', 2, 71, 60, 150, 16, None, {'fontSize': 8, 'fontWeight': '400', 'color': GRAU, 'textAlign': 'left'}),
    ('table', 2, 71, 100, 482, 672, None, None),
]

kopf = '<meta name="page-format" content="A4" />'
kopf += f'<meta name="background-image" content="{urllib.parse.quote(bild("briefbogen-seite1.png"), safe="")}" />'
kopf += f'<meta name="background-image-page2" content="{urllib.parse.quote(bild("briefbogen-folgeseite.png"), safe="")}" />'
kopf += '<meta name="briefform" content="B" />'
seiten = []
for seite in (1, 2):
    teile = []
    for z, (typ, s, x, y, b, h, inhalt, stil) in enumerate([bl for bl in bloecke if bl[1] == seite], start=1):
        attr = f' data-content="{urllib.parse.quote(inhalt, safe="")}"' if inhalt else ''
        if stil:
            attr += f' data-style="{urllib.parse.quote(json.dumps(stil, separators=(",", ":")), safe="")}"'
        teile.append(f'<div data-block-type="{typ}" data-page="{s}" data-x="{x}" data-y="{y}" data-z="{z}" '
                     f'data-width="{b}" data-height="{h}"{attr}></div>')
    seiten.append('<div class="page">' + ''.join(teile) + '</div>')
html = kopf + '<style>body{font-family:Inter,Arial,sans-serif;}</style>' + ''.join(seiten)

vorlage = {
    'name': 'Standard',
    'html': html,
    'assignedDokumenttypen': ['Angebot', 'Nachtragsangebot', 'Auftragsbestätigung', 'Rechnung', 'Teilrechnung',
                              'Abschlagsrechnung', 'Schlussrechnung', 'Zahlungserinnerung', '1. Mahnung',
                              '2. Mahnung', 'Stornorechnung', 'Gutschrift'],
    'created': '2026-12-09T12:00:00Z',
    'modified': '2026-12-09T12:00:00Z',
}
(hier.parent / 'standard.json').write_text(json.dumps(vorlage, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print('Vorlage standard.json geschrieben.')
