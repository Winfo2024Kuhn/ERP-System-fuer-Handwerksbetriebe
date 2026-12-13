import { useCallback, useState, type PointerEvent as ReactPointerEvent } from 'react';

const SPEICHER = {
    ordner: 'email_center_sidebar_width',
    liste: 'email_center_list_width',
    eingeklappt: 'email_center_sidebar_collapsed',
} as const;

function gemerkteBreite(schluessel: string, min: number, max: number, standard: number): number {
    const wert = parseInt(localStorage.getItem(schluessel) ?? '', 10);
    return !isNaN(wert) && wert >= min && wert <= max ? wert : standard;
}

/** Zieht eine Spalte mit der Maus; Breite in Grenzen, im Browser gemerkt. */
function ziehen(start: ReactPointerEvent, ausgang: number, min: number, max: number, schluessel: string,
    setzeBreite: (breite: number) => void, setzeZieht: (zieht: boolean) => void) {
    start.preventDefault();
    setzeZieht(true);
    const startX = start.clientX;
    document.body.style.userSelect = 'none';
    document.body.style.cursor = 'col-resize';
    const beiBewegung = (bewegung: PointerEvent) => {
        const breite = Math.min(Math.max(ausgang + bewegung.clientX - startX, min), max);
        setzeBreite(breite);
        localStorage.setItem(schluessel, String(breite));
    };
    const beiLoslassen = () => {
        setzeZieht(false);
        document.body.style.userSelect = '';
        document.body.style.cursor = '';
        window.removeEventListener('pointermove', beiBewegung);
        window.removeEventListener('pointerup', beiLoslassen);
    };
    window.addEventListener('pointermove', beiBewegung);
    window.addEventListener('pointerup', beiLoslassen);
}

/**
 * Breiten von Ordnerleiste und Mailliste im E-Mail-Center: ziehbar, einklappbar und im Browser gemerkt.
 * Alte Einstellungen dürfen den Lesebereich auf kleineren Fenstern nicht verdrängen.
 */
export function useEmailSpalten(verfuegbar: number) {
    const [ordnerWunsch, setOrdnerWunsch] = useState(() => gemerkteBreite(SPEICHER.ordner, 180, 400, 240));
    const [listenWunsch, setListenWunsch] = useState(() => gemerkteBreite(SPEICHER.liste, 280, 700, 380));
    const [eingeklappt, setEingeklappt] = useState(() => localStorage.getItem(SPEICHER.eingeklappt) === 'true');
    const [ziehtOrdner, setZiehtOrdner] = useState(false);
    const [ziehtListe, setZiehtListe] = useState(false);

    const ordnerBreite = eingeklappt ? 56 : Math.min(ordnerWunsch, Math.max(180, verfuegbar * 0.2));
    const listenBreite = Math.min(listenWunsch, Math.max(280, verfuegbar - ordnerBreite - 468));

    const ordnerUmschalten = useCallback(() => {
        setEingeklappt(vorher => {
            localStorage.setItem(SPEICHER.eingeklappt, String(!vorher));
            return !vorher;
        });
    }, []);

    const ordnerZiehen = useCallback((e: ReactPointerEvent) =>
        ziehen(e, ordnerBreite, 180, 400, SPEICHER.ordner, setOrdnerWunsch, setZiehtOrdner), [ordnerBreite]);
    const listeZiehen = useCallback((e: ReactPointerEvent) =>
        ziehen(e, listenBreite, 280, 700, SPEICHER.liste, setListenWunsch, setZiehtListe), [listenBreite]);

    return { ordnerBreite, listenBreite, eingeklappt, ziehtOrdner, ziehtListe, ordnerUmschalten, ordnerZiehen, listeZiehen };
}
