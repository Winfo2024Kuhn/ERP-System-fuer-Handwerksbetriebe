import { useMemo, useState } from 'react';
import { usePruefRahmen } from '../../../../components/dokumentPruefen/usePruefRahmen';
import { useToast } from '../../../../components/ui/toast';
import { useVerwerfenFrage } from '../../../../hooks/useVerwerfenFrage';
import { fehlerText } from '../../../../lib/apiFehler';
import {
    formularAus, istGeaendert, pruefeFormular, zuMetadaten, type BestellVorgabe, type DokumentFormular, type DokumentMetadaten, type GelesenerEintrag,
} from './dokumentFormular';
import { dokumentTypLabel } from './dokumentWoerter';
import type { LeseAusgang } from './leseHinweis';
import { gespeichertText, offeneFrage, teilDatei } from './sammelPdf';
import { useDateiLesen, type LeseErgebnis } from './useDateiLesen';

/** Wohin gespeichert wird: zum Lieferanten oder gleich an eine Bestellung. */
export interface HochladenZiel {
    lieferantId: number | string;
    bestellung?: BestellVorgabe & { lieferantName: string; dokument: string };
    speichere: (datei: File, metadaten: DokumentMetadaten) => Promise<void>;
}

interface Pruefung {
    ausgang: LeseAusgang;
    eintraege: GelesenerEintrag[];
    nr: number;
    gespeichert: number;
    start: DokumentFormular;
    f: DokumentFormular;
}

/** Ablauf im Fenster: Datei wählen, lesen lassen, je Rechnung prüfen und speichern oder überspringen. */
export function useDokumentHochladen(ziel: HochladenZiel | null, onClose: () => void) {
    const toast = useToast();
    const frage = useVerwerfenFrage();
    const [pruefung, setPruefung] = useState<Pruefung | null>(null);
    const [speichert, setSpeichert] = useState(false);
    const [fehler, setFehler] = useState<string | null>(null);
    /** Erst nach dem ersten Versuch meckern, nicht beim Tippen. */
    const [versucht, setVersucht] = useState(false);
    const [zuletzt, setZuletzt] = useState('');

    const gesamt = Math.max(pruefung?.eintraege.length ?? 0, 1);
    const zugeordnet = Boolean(ziel?.bestellung);

    const rahmen = usePruefRahmen(() => {
        if (pruefung && gesamt > 1 && pruefung.gespeichert > 0) {
            const { nr, gespeichert } = pruefung;
            toast.success(gespeichertText({ gespeichert, uebersprungen: nr - gespeichert, offen: gesamt - nr }, zugeordnet));
        }
        onClose();
    });

    const beginne = (ausgang: LeseAusgang, eintraege: GelesenerEintrag[], nr: number, gespeichert: number) => {
        const start = formularAus(eintraege[nr]?.analyzeResponse ?? null, ziel?.bestellung);
        setPruefung({ ausgang, eintraege, nr, gespeichert, start, f: start });
        setVersucht(false);
        setFehler(null);
        rahmen.merke(eintraege.length > 1 ? offeneFrage(eintraege.length - nr, gespeichert) : false);
    };

    const lesen = useDateiLesen(({ ausgang, eintraege, meldung }: LeseErgebnis) => {
        if (meldung) toast.error(meldung);
        else if (ausgang === 'ZEIT') toast.warning('Das Lesen hat zu lange gedauert. Die Datei ist noch da.');
        setZuletzt('');
        beginne(ausgang, eintraege, 0, 0);
    });

    const eintrag = pruefung?.eintraege[pruefung.nr] ?? null;
    const { datei } = lesen;
    // Dieselbe Datei bleibt dieselbe: Sonst lüde die Vorschau bei jedem Tastendruck neu.
    const teil = useMemo(() => !datei ? null : eintrag && gesamt > 1 ? teilDatei(datei, eintrag) : { datei, ganzeDatei: false }, [datei, eintrag, gesamt]);

    const setze = (werte: Partial<DokumentFormular>) => {
        if (!pruefung) return;
        const f = { ...pruefung.f, ...werte };
        setPruefung({ ...pruefung, f });
        if (gesamt === 1) rahmen.merke(istGeaendert(pruefung.start, f));
    };

    const weiter = (gespeichertJetzt: boolean) => {
        if (!pruefung) return;
        const { ausgang, eintraege, nr, f } = pruefung;
        const gespeichert = pruefung.gespeichert + (gespeichertJetzt ? 1 : 0);
        const nummer = f.dokumentNummer.trim();
        if (nr + 1 < gesamt) {
            setZuletzt(gespeichertJetzt ? `${nummer} gespeichert.` : `${nummer || 'Rechnung'} übersprungen.`);
            beginne(ausgang, eintraege, nr + 1, gespeichert);
            return;
        }
        rahmen.merke(false);
        if (gesamt > 1) toast[gespeichert ? 'success' : 'info'](gespeichertText({ gespeichert, uebersprungen: gesamt - gespeichert, offen: 0 }, zugeordnet));
        else toast.success(zugeordnet ? 'Rechnung gespeichert und zugeordnet.' : `${dokumentTypLabel(f.dokumentTyp)} ${nummer} gespeichert.`);
        onClose();
    };

    const speichere = async () => {
        if (!ziel || !teil || !pruefung || speichert) return;
        setVersucht(true);
        if (Object.keys(pruefeFormular(pruefung.f)).length > 0) return;
        setSpeichert(true);
        setFehler(null);
        try {
            await ziel.speichere(teil.datei, zuMetadaten(pruefung.f, eintrag?.analyzeResponse.bankkonto));
        } catch (err) {
            const text = fehlerText(err, 'Das Dokument konnte nicht gespeichert werden.');
            setFehler(text);
            toast.error(text);
            return;
        } finally {
            setSpeichert(false);
        }
        weiter(true);
    };

    const ueberspringe = async () => {
        if (pruefung && istGeaendert(pruefung.start, pruefung.f) && !await frage()) return;
        weiter(false);
    };

    return {
        rahmen, pruefung, eintrag, teil, gesamt, speichert, fehler, zuletzt,
        liest: lesen.liest,
        feldFehler: versucht && pruefung ? pruefeFormular(pruefung.f) : {},
        setze, speichere, ueberspringe,
        lies: (neu: File) => { if (ziel) { setPruefung(null); lesen.lies(ziel.lieferantId, neu); } },
        selbstEintragen: lesen.selbstEintragen,
        /** Erst möglich, solange aus dieser Datei noch nichts entschieden ist. */
        andereDatei: !speichert && (pruefung?.nr ?? 0) === 0
            ? () => void rahmen.erstFragen(() => { lesen.verwirf(); setPruefung(null); setFehler(null); })
            : null,
    };
}
