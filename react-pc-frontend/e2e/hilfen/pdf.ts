/**
 * Kleine gültige PDF mit einer Seite je Text und richtiger Querverweistabelle: PDF.js muss nichts reparieren.
 * Nur einfache Zeichen, keine Klammern oder Umlaute.
 */
export function pdfMitSeiten(texte: string[], breite = 595, hoehe = 842): Buffer {
    const seiteNr = (i: number) => 4 + i * 2;
    const objekte = [
        '<</Type/Catalog/Pages 2 0 R>>',
        `<</Type/Pages/Kids[${texte.map((_, i) => `${seiteNr(i)} 0 R`).join(' ')}]/Count ${texte.length}>>`,
        '<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>',
        ...texte.flatMap((text, i) => {
            const inhalt = `BT /F1 28 Tf 60 ${hoehe - 100} Td (${text}) Tj ET`;
            return [
                `<</Type/Page/Parent 2 0 R/MediaBox[0 0 ${breite} ${hoehe}]/Resources<</Font<</F1 3 0 R>>>>/Contents ${seiteNr(i) + 1} 0 R>>`,
                `<</Length ${inhalt.length}>>stream\n${inhalt}\nendstream `,
            ];
        }),
    ];
    let pdf = '%PDF-1.4\n';
    const versatz: number[] = [];
    objekte.forEach((inhalt, i) => {
        versatz.push(pdf.length);
        pdf += `${i + 1} 0 obj${inhalt}endobj\n`;
    });
    const xref = pdf.length;
    pdf += `xref\n0 ${objekte.length + 1}\n0000000000 65535 f \n`;
    pdf += versatz.map(v => `${String(v).padStart(10, '0')} 00000 n \n`).join('');
    pdf += `trailer<</Size ${objekte.length + 1}/Root 1 0 R>>\nstartxref\n${xref}\n%%EOF`;
    return Buffer.from(pdf);
}
