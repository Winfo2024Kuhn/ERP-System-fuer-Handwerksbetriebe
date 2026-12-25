import { deflateSync } from 'node:zlib';

/** Prüfsumme eines PNG-Blocks (CRC-32). */
function crc32(daten: Buffer): number {
    let crc = 0xffffffff;
    for (const byte of daten) {
        crc ^= byte;
        for (let i = 0; i < 8; i++) crc = crc & 1 ? (crc >>> 1) ^ 0xedb88320 : crc >>> 1;
    }
    return (crc ^ 0xffffffff) >>> 0;
}

function block(typ: string, daten: Buffer): Buffer {
    const laenge = Buffer.alloc(4);
    laenge.writeUInt32BE(daten.length);
    const inhalt = Buffer.concat([Buffer.from(typ, 'latin1'), daten]);
    const pruefsumme = Buffer.alloc(4);
    pruefsumme.writeUInt32BE(crc32(inhalt));
    return Buffer.concat([laenge, inhalt, pruefsumme]);
}

/** PNG in Kassenbon-Form (graue Zeilen auf Weiß): Ersatz für einen mit dem Handy gescannten Beleg. */
export function belegBild(breite = 420, hoehe = 620): Buffer {
    const zeilen = Buffer.alloc((breite + 1) * hoehe, 255);
    for (let y = 0; y < hoehe; y++) {
        zeilen[y * (breite + 1)] = 0;
        const textZeile = y > 40 && y < hoehe - 40 && y % 32 < 9;
        if (textZeile) zeilen.fill(150, y * (breite + 1) + 41, y * (breite + 1) + 1 + (y % 64 < 32 ? breite - 40 : breite - 150));
    }
    const kopf = Buffer.alloc(13);
    kopf.writeUInt32BE(breite, 0);
    kopf.writeUInt32BE(hoehe, 4);
    kopf[8] = 8; // Bit je Pixel, Graustufen
    return Buffer.concat([
        Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
        block('IHDR', kopf), block('IDAT', deflateSync(zeilen)), block('IEND', Buffer.alloc(0)),
    ]);
}
