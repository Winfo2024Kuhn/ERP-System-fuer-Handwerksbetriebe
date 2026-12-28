import { toSafeResourceUrl } from './htmlSanitizer';

/**
 * Drucken von PDFs ohne sichtbare Vorschau: Das echte PDF (nicht eine
 * Canvas-Kopie) landet in einem unsichtbaren iframe, dessen Druckdialog
 * geöffnet wird. Gemeinsam genutzt von `PdfCanvasViewer` (Drucken-Knopf in der
 * Vorschau) und Listen mit einem „Drucken“-Knopf je Zeile.
 */

/** Beginnt der Inhalt wie eine PDF-Datei (`%PDF-`)? Schützt davor, HTML-Fehlerseiten als PDF zu behandeln. */
export async function istPdfBlob(blob: Blob): Promise<boolean> {
    try {
        if (!blob || blob.size < 5) return false;
        const headerBuffer = await blob.slice(0, 5).arrayBuffer();
        const header = new TextDecoder('latin1').decode(headerBuffer);
        return header.startsWith('%PDF-');
    } catch {
        return false;
    }
}

/** Aufräumfrist, falls der Browser kein `afterprint` meldet – großzügig, damit niemand mitten im Druckdialog abgeschnitten wird. */
const DRUCK_FENSTER_FRIST_MS = 10 * 60 * 1000;

export interface DruckFenster {
    /** Ob der Druckdialog aufging. Ob wirklich gedruckt wurde, meldet kein Browser. */
    geoeffnet: Promise<boolean>;
    /** Erfüllt, sobald das Druckfenster aufgeräumt ist, normalerweise nach `afterprint`. */
    beendet: Promise<void>;
}

/**
 * Öffnet den Druckdialog des Browsers für ein PDF – bewusst außerhalb des React-Lifecycles.
 *
 * Das unsichtbare iframe hängt direkt am `document.body` und überlebt deshalb, wenn die
 * Vorschau während des Druckdialogs geschlossen wird (z.B. Escape im Modal). Aufgeräumt
 * wird erst nach `afterprint` – vorher würde der Browser den Druck abbrechen.
 *
 * @param eigeneUrl true, wenn `src` eine eigens erzeugte Object-URL ist, die hier wieder freigegeben werden muss.
 */
export function oeffneDruckFenster(src: string, eigeneUrl: boolean): DruckFenster {
    let melde: (geoeffnet: boolean) => void = () => {};
    let meldeEnde: () => void = () => {};
    const ergebnis: DruckFenster = {
        geoeffnet: new Promise(resolve => { melde = resolve; }),
        beendet: new Promise(resolve => { meldeEnde = resolve; }),
    };
    const frame = document.createElement('iframe');
    frame.setAttribute('aria-hidden', 'true');
    frame.style.position = 'fixed';
    frame.style.right = '0';
    frame.style.bottom = '0';
    frame.style.width = '0';
    frame.style.height = '0';
    frame.style.border = '0';
    frame.style.visibility = 'hidden';

    let fertig = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const aufraeumen = () => {
        if (fertig) return;
        fertig = true;
        if (timer !== undefined) clearTimeout(timer);
        frame.remove();
        if (eigeneUrl) URL.revokeObjectURL(src);
        melde(false); // Nach `melde(true)` ohne Wirkung.
        meldeEnde();
    };
    const fristStellen = () => {
        if (timer !== undefined) clearTimeout(timer);
        timer = setTimeout(aufraeumen, DRUCK_FENSTER_FRIST_MS);
    };

    frame.onload = () => {
        const win = frame.contentWindow;
        if (!win) { aufraeumen(); return; }
        // Manche Browser melden `afterprint` schon, während `print()` noch läuft: Der Dialog war dann offen.
        win.addEventListener('afterprint', () => { melde(true); aufraeumen(); }, { once: true });
        fristStellen();
        try {
            win.focus();
            win.print();
            melde(true);
        } catch (fehler) {
            // Kein Toast hier – reine Hilfsfunktion ohne solche Abhängigkeit.
            // Der Hinweis in der Konsole verhindert immerhin, dass ein stiller Fehlschlag unbemerkt bleibt.
            console.warn('Drucken nicht möglich:', fehler);
            aufraeumen();
        }
    };
    const sichereSrc = toSafeResourceUrl(src);
    if (!sichereSrc) {
        aufraeumen();
        return ergebnis;
    }
    frame.src = sichereSrc;
    document.body.appendChild(frame);
    // Bewusst schon hier scharfstellen: Bleibt `onload` aus (z.B. Content-Disposition
    // "attachment" oder ein geblockter Frame), gäbe es sonst nie ein Aufräumen.
    fristStellen();
    return ergebnis;
}

/** Holt das PDF und wirft einen `Error` mit einem Satz für die Nutzer, wenn das nicht geht. */
async function ladePdf(anfrage: () => Promise<Response>): Promise<Blob> {
    let antwort: Response;
    try {
        antwort = await anfrage();
    } catch {
        throw new Error('Keine Verbindung zum Server. Das Dokument konnte nicht gedruckt werden.');
    }
    if (!antwort.ok) throw new Error('Das Dokument konnte nicht geladen werden.');
    const blob = await antwort.blob();
    if (!(await istPdfBlob(blob))) throw new Error('Die Datei ist kein lesbares PDF und kann nicht gedruckt werden.');
    return blob;
}

/**
 * Lädt das PDF hinter `url` und öffnet dafür den Druckdialog.
 * Wirft einen `Error` mit einem Satz für die Nutzer, wenn das nicht geht.
 */
export async function druckePdfAusUrl(url: string): Promise<void> {
    const blob = await ladePdf(() => fetch(url));
    oeffneDruckFenster(URL.createObjectURL(blob), true);
}

/** So lange darf das PDF im unsichtbaren Druckfenster laden, bevor es als gescheitert gilt. */
const DRUCKDIALOG_FRIST_MS = 20 * 1000;
/** Manche Browser öffnen den Druckdialog erst kurz nach dem Aufruf von `print()`. */
const DIALOG_ANLAUF_MS = 300;

/** So oft wird nachgesehen, ob der Druckdialog zu ist. */
const FOKUS_ABFRAGE_MS = 250;
/** Danach geht es auch ohne Zeichen vom Browser weiter, sonst bliebe der Knopf gesperrt. */
const DIALOG_HOECHSTENS_MS = 60 * 1000;

/** Wie `versprechen`, aber spätestens nach `ms` mit `ersatz`. Lässt keinen Timer zurück. */
async function mitFrist<T>(versprechen: Promise<T>, ms: number, ersatz: T): Promise<T> {
    let timer: ReturnType<typeof setTimeout> | undefined;
    const frist = new Promise<T>(resolve => { timer = setTimeout(() => resolve(ersatz), ms); });
    try {
        return await Promise.race([versprechen, frist]);
    } finally {
        clearTimeout(timer);
    }
}

/**
 * Wartet, bis kein Druckdialog mehr vor der Seite steht. Das Ereignis `focus` allein reicht nicht:
 * Es bleibt aus, wenn der Fokus nach dem Dialog im Druck-iframe landet. Deshalb zählen auch
 * `document.hasFocus()` und das Ende des Druckfensters.
 */
async function dialogGeschlossen(beendet: Promise<void>): Promise<void> {
    await mitFrist(beendet, DIALOG_ANLAUF_MS, undefined);
    if (document.hasFocus()) return;
    const abbruch = new AbortController();
    let abfrage: ReturnType<typeof setInterval> | undefined;
    const wiederVorn = new Promise<void>(resolve => {
        window.addEventListener('focus', () => resolve(), { signal: abbruch.signal });
        abfrage = setInterval(() => { if (document.hasFocus()) resolve(); }, FOKUS_ABFRAGE_MS);
    });
    try {
        await mitFrist(Promise.race([wiederVorn, beendet]), DIALOG_HOECHSTENS_MS, undefined);
    } finally {
        abbruch.abort();
        clearInterval(abfrage);
    }
}

/**
 * Wie {@link druckePdfAusUrl}, aber erst fertig, wenn der Druckdialog wieder zu ist (höchstens
 * eine Minute) – für eine Rückfrage danach. Wirft auch, wenn der Druckdialog nicht aufgeht.
 */
export async function druckePdfUndWarte(url: string): Promise<void> {
    const blob = await ladePdf(() => fetch(url));
    const { geoeffnet, beendet } = oeffneDruckFenster(URL.createObjectURL(blob), true);
    if (!(await mitFrist(geoeffnet, DRUCKDIALOG_FRIST_MS, false))) throw new Error('Der Druckdialog konnte nicht geöffnet werden.');
    await dialogGeschlossen(beendet);
}
