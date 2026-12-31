import { useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import type { LohnVorschlag } from './lohnabrechnungApi';
import { pruefePdf } from '../../components/pdfDialog/pruefePdf';
import { pruefeBruttolohn } from './lohnNachtragen';
import { ersteSeite, pruefeSeiten } from '../../lib/pdfSeiten';
import { seitenFehlen } from './lohnSeiten';
import { werteAusVorschlag, type VorschlagFeld } from './lohnVorschlag';
import { useLohnVorschlag } from './useLohnVorschlag';

interface Optionen {
    mitarbeiterId: number | null;
    jahr: number;
    monat: number;
    /** Bruttolohn beim Öffnen („“ beim Nachtragen, gespeicherter Betrag beim Bearbeiten). */
    startBrutto: string;
    /** Darf der Zeitraum aus der PDF übernommen werden? Liefert `true`, wenn er übernommen wurde. */
    zeitraumUebernehmen?: (v: LohnVorschlag, beruehrt: readonly VorschlagFeld[]) => boolean;
}

type Fehler = { brutto: string | null; seiten: string | null; datei: string | null };
const OHNE_FEHLER: Fehler = { brutto: null, seiten: null, datei: null };

/**
 * Was Nachtragen und Bearbeiten gemeinsam haben: Bruttolohn, abgelegte PDF, Seiten und der KI-Vorschlag.
 * Der Vorschlag gehört zur PDF: Eine neue oder entfernte PDF nimmt Seiten und ungeprüfte KI-Werte wieder weg.
 * Selbst geänderte Felder überschreibt die KI nie.
 */
export function useLohnPdfFelder({ mitarbeiterId, jahr, monat, startBrutto, zeitraumUebernehmen }: Optionen) {
    const toast = useToast();
    const [werte, setWerte] = useState({ bruttolohn: startBrutto, seiten: '' });
    const [fehler, setFehler] = useState<Fehler>(OHNE_FEHLER);
    const [pdf, setPdf] = useState<{ datei: File | null; nr: number }>({ datei: null, nr: 0 });
    const [vorgeschlagen, setVorgeschlagen] = useState<VorschlagFeld[]>([]);
    const beruehrt = useRef<VorschlagFeld[]>([]);

    const vorschlag = useLohnVorschlag(
        pdf.datei && mitarbeiterId ? { datei: pdf.datei, dateiNr: pdf.nr, mitarbeiterId, jahr, monat } : null,
        v => {
            const neu = werteAusVorschlag(v, beruehrt.current);
            setWerte(w => ({ ...w, ...neu }));
            const felder = Object.keys(neu) as VorschlagFeld[];
            if (zeitraumUebernehmen?.(v, beruehrt.current)) felder.push('zeitraum');
            setVorgeschlagen(felder);
        },
    );

    /** Der Nutzer hat ein Feld selbst geändert: Kennzeichen weg, die KI lässt es ab jetzt in Ruhe. */
    const beruehre = (feld: VorschlagFeld) => {
        if (!beruehrt.current.includes(feld)) beruehrt.current = [...beruehrt.current, feld];
        setVorgeschlagen(v => v.filter(f => f !== feld));
    };

    const setzeBruttolohn = (bruttolohn: string) => {
        setWerte(w => ({ ...w, bruttolohn }));
        setFehler(f => ({ ...f, brutto: null }));
        beruehre('bruttolohn');
    };

    const setzeSeiten = (seiten: string) => {
        setWerte(w => ({ ...w, seiten }));
        setFehler(f => ({ ...f, seiten: null }));
        beruehre('seiten');
    };

    const waehleDatei = (neu: File | null) => {
        const meldung = neu ? pruefePdf(neu) : null;
        setFehler(f => ({ ...f, datei: meldung, seiten: null }));
        if (meldung) {
            toast.error(meldung);
            return;
        }
        // Seiten und ungeprüfte KI-Werte gehörten zur bisherigen PDF.
        setWerte(w => ({ seiten: '', bruttolohn: vorgeschlagen.includes('bruttolohn') ? startBrutto : w.bruttolohn }));
        beruehrt.current = beruehrt.current.filter(f => f !== 'seiten');
        setVorgeschlagen([]);
        setPdf(p => ({ datei: neu, nr: p.nr + 1 }));
    };

    /** Prüft Bruttolohn und Seiten; Fehler stehen danach am Feld. */
    const pruefe = (): { bruttolohn: number; seiten: string } | null => {
        const brutto = pruefeBruttolohn(werte.bruttolohn);
        const seiten = pdf.datei ? pruefeSeiten(werte.seiten, vorschlag.ergebnis?.seitenGesamt ?? null) : { ok: true as const, wert: '' };
        setFehler(f => ({ ...f, brutto: brutto.ok ? null : brutto.meldung, seiten: seiten.ok ? null : seiten.meldung }));
        return brutto.ok && seiten.ok ? { bruttolohn: brutto.wert, seiten: seiten.wert } : null;
    };

    const seitenGesamt = vorschlag.ergebnis?.seitenGesamt ?? null;
    return {
        werte, fehler, datei: pdf.datei, vorgeschlagen,
        /** PDF mit mehreren Seiten, aber noch keine Seiten eingetragen: „Speichern“ bleibt gesperrt. */
        seitenFehlen: !!pdf.datei && seitenFehlen(werte.seiten, seitenGesamt),
        kiLiest: vorschlag.laedt,
        seitenGesamt,
        /** Satz der KI oder Fehler beim Auslesen, als Hinweis im Dialog. */
        hinweis: vorschlag.fehler ?? vorschlag.ergebnis?.hinweis ?? null,
        /** Seite, auf die die Vorschau springt (erste vorgeschlagene). */
        sprungSeite: ersteSeite(vorschlag.ergebnis?.seiten ?? null),
        setzeBruttolohn, setzeSeiten, waehleDatei, pruefe,
        /** Monat oder Jahr selbst gewählt: die KI ändert sie nicht mehr. */
        zeitraumBeruehrt: () => beruehre('zeitraum'),
    };
}

export type LohnPdfFelder = ReturnType<typeof useLohnPdfFelder>;
