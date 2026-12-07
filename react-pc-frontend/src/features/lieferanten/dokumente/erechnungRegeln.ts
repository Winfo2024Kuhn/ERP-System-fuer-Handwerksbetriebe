/** Die zwei Angaben, die der Server zu einem Beleg mit gespeicherter Original-XML mitschickt. */
export interface ERechnungAngaben {
    /** Download-Adresse der Original-XML; fehlt oder `null` = keine XML gespeichert. */
    originalXmlUrl?: string | null;
    /** `true` = das angezeigte PDF hat das Programm aus der XML erzeugt. */
    lesefassung?: boolean | null;
}

/** Lesefassung (nur XML), E-Rechnung mit PDF des Lieferanten oder die Vorschau im Import-Dialog. */
export type ERechnungArt = 'lesefassung' | 'mitPdf' | 'vorschau';

export interface ERechnungInfoText {
    titel: string;
    hintergrund: string;
    wirkung: string;
}

const XML_ADRESSE = /^\/api\/lieferanten\/\d+\/dokumente\/\d+\/original-xml$/;

/** Nur die Download-Adresse der Original-XML auf dem eigenen Server wird abgerufen, nie eine andere. */
export function sichereXmlAdresse(url: string | null | undefined): string | null {
    return url && XML_ADRESSE.test(url) ? url : null;
}

/** Welche Art E-Rechnung ein gespeicherter Beleg ist; `null`, wenn keine Original-XML dazu gespeichert ist. */
export function erechnungArt(angaben: ERechnungAngaben): Exclude<ERechnungArt, 'vorschau'> | null {
    if (!sichereXmlAdresse(angaben.originalXmlUrl)) return null;
    return angaben.lesefassung === true ? 'lesefassung' : 'mitPdf';
}

/** Text des Kennzeichens am Beleg. */
export function kennzeichenText(art: ERechnungArt): string {
    return art === 'mitPdf' ? 'E-Rechnung' : 'E-Rechnung · Lesefassung';
}

const LESEFASSUNG_INFO: ERechnungInfoText = {
    titel: 'Lesefassung einer E-Rechnung',
    hintergrund: 'Der Lieferant hat diese Rechnung nur als Datei für Programme geschickt (XML), ohne PDF. Das Programm hat daraus ein PDF zum Ansehen und Drucken erzeugt.',
    wirkung: 'Beträge und Positionen stammen direkt aus der Datei des Lieferanten. Maßgeblich bleibt die XML-Datei. Sie bleibt unverändert gespeichert und lässt sich hier herunterladen, zum Beispiel für den Steuerberater. Schickt der Lieferant später noch ein PDF zur selben Rechnung, zeigt das Programm dieses PDF an.',
};

const MIT_PDF_INFO: ERechnungInfoText = {
    titel: 'E-Rechnung mit PDF',
    hintergrund: 'Der Lieferant hat zu dieser Rechnung ein PDF und eine Datei für Programme (XML) geschickt. Das Programm hat beides zu einem Beleg zusammengefasst, auch wenn die Dateien nacheinander kamen.',
    wirkung: 'Angezeigt wird das PDF des Lieferanten. Kamen beide Dateien zusammen, stammen Rechnungsnummer, Beträge und Positionen aus der XML-Datei und mussten nicht geschätzt werden. Kam die XML-Datei erst später, bleiben die schon erfassten Rechnungsdaten unverändert. Die XML-Datei bleibt gespeichert und lässt sich hier herunterladen.',
};

/** Info-Text an der Vorschau einer XML im Import-Dialog. */
export const VORSCHAU_INFO: ERechnungInfoText = {
    titel: 'Vorschau einer E-Rechnung',
    hintergrund: 'Die gewählte Datei ist eine E-Rechnung ohne PDF. Das Programm erzeugt daraus eine Lesefassung, damit die Rechnung vor dem Speichern geprüft werden kann.',
    wirkung: 'Gespeichert wird noch nichts. Beim Speichern legt das Programm die XML-Datei und die Lesefassung zusammen als einen Beleg ab.',
};

/** Erklärung zum Kennzeichen, je Art. */
export function erechnungInfo(art: ERechnungArt): ERechnungInfoText {
    if (art === 'lesefassung') return LESEFASSUNG_INFO;
    return art === 'mitPdf' ? MIT_PDF_INFO : VORSCHAU_INFO;
}

const ERSATZNAME = 'E-Rechnung';

/**
 * Dateiname für den Download der Original-XML, falls der Server keinen mitschickt:
 * der Name des Belegs mit der Endung `.xml`, ohne Pfad und ohne Zeichen, die in Dateinamen stören.
 */
export function xmlDateiname(belegDateiname: string | null | undefined): string {
    const ohnePfad = (belegDateiname ?? '').split(/[\\/]/).pop() ?? '';
    const sauber = ohnePfad.replace(/[:*?"<>|]/g, '_').trim();
    if (/\.xml$/i.test(sauber) && sauber.length > 4) return sauber;
    const punkt = sauber.lastIndexOf('.');
    const stamm = (punkt >= 0 ? sauber.slice(0, punkt) : sauber).trim();
    return `${stamm || ERSATZNAME}.xml`;
}

/** Ob die gewählte Datei eine XML ist (E-Rechnung ohne PDF). */
export function istXmlDatei(datei: File | null | undefined): boolean {
    return !!datei && /\.xml$/i.test(datei.name);
}
