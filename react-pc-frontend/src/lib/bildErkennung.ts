const dateiKopf = async (blob: Blob) => new TextDecoder('latin1').decode(await blob.slice(0, 12).arrayBuffer());

/**
 * Ist der Inhalt ein Bild, das der Browser zeigen kann (JPEG, PNG, WebP, GIF)? Entscheidet nach
 * den ersten Bytes, nicht nach dem gemeldeten Typ. SVG zählt bewusst nicht dazu.
 */
export async function istBildBlob(blob: Blob): Promise<boolean> {
    const kopf = await dateiKopf(blob);
    // latin1 (windows-1252) macht aus 0x89 ein „‰“; deshalb zählt bei PNG der Text dahinter.
    return kopf.startsWith('\u00ff\u00d8\u00ff')
        || kopf.slice(1, 8) === 'PNG\r\n\u001a\n'
        || kopf.startsWith('GIF8')
        || (kopf.startsWith('RIFF') && kopf.slice(8, 12) === 'WEBP');
}

/** Ist der Inhalt ein iPhone-Foto (HEIC/HEIF)? Das können die meisten Browser nicht zeigen. */
export async function istHeicBlob(blob: Blob): Promise<boolean> {
    return /^ftyp(hei[cxms]|hev[cx]|mif1|msf1)$/.test((await dateiKopf(blob)).slice(4, 12));
}
