import { useEffect, useRef, useState } from 'react';
import { pruefePdf } from '../../../components/pdfDialog/pruefePdf';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { korrigiereBescheid, ladeBgVorschlag, trageBescheidEin } from './bgBeitragApi';
import { bescheidGeaendert, jahrZulaessig, lohnsummeVorbelegung, pruefeBescheid, startWerte, vorschlagAnwenden, type BgFehler } from './bgBescheidRegeln';
import type { BgBescheid, BgFeld, BgJahr, BgWerte } from './bgBeitragTypen';
import { useBgJahr } from './useBgJahr';

export type BgDialogModus = { art: 'eintragen'; jahr: number | null } | { art: 'korrigieren'; bescheid: BgBescheid };

interface Optionen {
    modus: BgDialogModus;
    heute: Date;
    onGespeichert: (bescheid: BgBescheid) => void;
    onSchliessen: () => void;
}

const FELD_NAMEN: Record<BgFeld, string> = { jahr: 'Jahr', beitrag: 'Beitrag', lohnsumme: 'Lohnsumme' };
const KI_LIEST = 'Die KI liest den Bescheid noch. Bitte kurz warten.';

/**
 * Zustand für „BG-Bescheid eintragen/korrigieren“: Felder, PDF, KI auf Wunsch, Prüfen und Speichern.
 * Selbst geänderte Felder überschreibt die KI nur nach Rückfrage. Das gewählte Jahr wird vom Server nachgeladen:
 * Es belegt die Lohnsumme vor (solange nicht selbst oder von der KI geändert) und sagt, ob es schon einen Bescheid hat.
 */
export function useBgBescheidFormular({ modus, heute, onGespeichert, onSchliessen }: Optionen) {
    const toast = useToast();
    const confirm = useConfirm();
    const bescheid = modus.art === 'korrigieren' ? modus.bescheid : null;
    const [werte, setWerte] = useState<BgWerte>(() => startWerte(bescheid, modus.art === 'eintragen' ? modus.jahr : null, heute));
    const [fehler, setFehler] = useState<BgFehler>({});
    const [datei, setDatei] = useState<File | null>(null);
    const [ki, setKi] = useState<{ liest: boolean; gefuellt: BgFeld[]; hinweis: string | null }>({ liest: false, gefuellt: [], hinweis: null });
    const [sendet, setSendet] = useState(false);
    const beruehrt = useRef<BgFeld[]>([]);
    // Die KI-Antwort kommt später an; sie wird auf den dann aktuellen Stand angewandt.
    const werteRef = useRef(werte);
    useEffect(() => { werteRef.current = werte; });
    const kiAbbruch = useRef<AbortController | null>(null);
    useEffect(() => () => kiAbbruch.current?.abort(), []);

    const setze = (feld: BgFeld, wert: string) => {
        if (!beruehrt.current.includes(feld)) beruehrt.current = [...beruehrt.current, feld];
        setWerte(w => ({ ...w, [feld]: wert }));
        setFehler(f => ({ ...f, [feld]: undefined }));
        setKi(k => ({ ...k, gefuellt: k.gefuellt.filter(f => f !== feld) }));
    };

    const waehleDatei = (neu: File | null) => {
        const meldung = neu ? pruefePdf(neu) : null;
        setFehler(f => ({ ...f, datei: meldung ?? undefined }));
        if (meldung) { toast.error(meldung); return; }
        kiAbbruch.current?.abort();
        setKi({ liest: false, gefuellt: [], hinweis: null });
        setDatei(neu);
    };

    const kiAuslesen = () => {
        if (!datei || ki.liest) return;
        const abbruch = new AbortController();
        kiAbbruch.current?.abort();
        kiAbbruch.current = abbruch;
        setKi({ liest: true, gefuellt: [], hinweis: null });
        ladeBgVorschlag(datei, abbruch.signal)
            .then(async v => {
                if (abbruch.signal.aborted) return;
                const r = vorschlagAnwenden(werteRef.current, beruehrt.current, v);
                const ersetzen = r.konflikte.length > 0 && await confirm({
                    title: 'Werte der KI übernehmen?',
                    message: `Die KI hat bei ${r.konflikte.map(f => FELD_NAMEN[f]).join(' und ')} andere Werte gelesen als Sie eingetragen haben. Sollen die Werte der KI Ihre Eingaben ersetzen?`,
                    confirmLabel: 'Werte der KI übernehmen', cancelLabel: 'Eigene Werte behalten', variant: 'info', standardFokus: 'abbrechen',
                });
                const endgueltig = ersetzen ? vorschlagAnwenden(werteRef.current, [], v) : r;
                setWerte(endgueltig.werte);
                setKi({ liest: false, gefuellt: endgueltig.gefuellt, hinweis: v.hinweis });
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                const text = fehlerText(err, 'Die KI konnte den Bescheid gerade nicht auslesen.');
                setKi({ liest: false, gefuellt: [], hinweis: text });
                toast.error(text);
            });
    };

    // Vorbelegen nur, solange die Lohnsumme leer ist oder noch die letzte Vorbelegung trägt.
    const vorbelegt = useRef('');
    const jahrGeladen = (zeile: BgJahr) => {
        const aktuell = werteRef.current;
        if (bescheid || beruehrt.current.includes('lohnsumme') || jahrZulaessig(aktuell.jahr, heute) !== zeile.jahr) return;
        if (aktuell.lohnsumme.trim() && aktuell.lohnsumme !== vorbelegt.current) return;
        const lohnsumme = lohnsummeVorbelegung(zeile);
        vorbelegt.current = lohnsumme;
        setWerte(w => ({ ...w, lohnsumme }));
    };
    const zeile = useBgJahr(jahrZulaessig(werte.jahr, heute), jahrGeladen);

    const jahr = Number(werte.jahr);
    const belegt = zeile?.bescheid ?? null;
    const jahrBelegt = belegt !== null && belegt.id !== bescheid?.id;
    const sperrgrund = ki.liest ? KI_LIEST
        : bescheid && !bescheidGeaendert(bescheid, werte, datei) ? 'Nichts geändert.'
            : bescheid && jahrBelegt ? `Für ${jahr} ist schon ein Bescheid eingetragen. Bitte dort korrigieren.` : null;

    const speichern = () => {
        if (sendet || sperrgrund) return;
        const pruefung = pruefeBescheid(werte, datei, !bescheid, heute);
        if (!pruefung.ok) {
            setFehler(pruefung.fehler);
            toast.error(Object.values(pruefung.fehler)[0] ?? 'Bitte die Angaben prüfen.');
            return;
        }
        setSendet(true);
        const anfrage = bescheid ? korrigiereBescheid(bescheid.id, pruefung.werte, datei) : trageBescheidEin(pruefung.werte, datei as File);
        anfrage
            .then(gespeichert => {
                toast.success(`BG-Bescheid für ${pruefung.werte.jahr} ${bescheid ? 'korrigiert' : 'gespeichert'}.`);
                setSendet(false);
                onGespeichert(gespeichert);
                onSchliessen();
            })
            .catch((err: unknown) => {
                setSendet(false);
                toast.error(fehlerText(err, 'Der Bescheid konnte nicht gespeichert werden.'));
            });
    };

    return {
        bescheid, werte, fehler, datei, ki, sendet, sperrgrund, setze, waehleDatei, kiAuslesen, speichern,
        /** Eintragen für ein Jahr, das schon einen Bescheid hat: der bisherige wird frühere Fassung. */
        ersetztBisherigen: !bescheid && jahrBelegt,
        jahrBelegtBeimKorrigieren: !!bescheid && jahrBelegt,
    };
}

export type BgBescheidFormular = ReturnType<typeof useBgBescheidFormular>;
