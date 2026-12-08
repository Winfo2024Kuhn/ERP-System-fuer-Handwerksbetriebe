import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { holeSeite } from '../../lib/holeSeite';
import { jahreZusammenfuehren, lohnabrechnungenAdresse } from './firmaHilfen';
import type { Bwa } from '../bwa/bwaTypen';
import type { SteuerberaterUnterreiter } from './firmaTypen';
import type { Lohnabrechnung } from '../mitarbeiter/mitarbeiterTypen';

interface LohnStand {
    schluessel: string;
    eintraege: Lohnabrechnung[];
    gesamt: number;
    fehler: boolean;
}

/**
 * Lohnabrechnungen und BWA des Steuerberater-Reiters: verfügbare Jahre, Filter
 * und die Liste des gewählten Unterreiters (geladen, sobald er sichtbar ist).
 * Lohnabrechnungen kommen seitenweise vom Server; jeder neue Filter springt auf Seite 1.
 */
export function useSteuerberaterUnterlagen(sichtbar: boolean, unterreiter: SteuerberaterUnterreiter) {
    const toast = useToast();
    const showError = toast.error;
    const [jahr, setJahrRoh] = useState<number>(new Date().getFullYear());
    const [verfuegbareJahre, setVerfuegbareJahre] = useState<number[]>([new Date().getFullYear()]);
    const [steuerberaterFilter, setSteuerberaterRoh] = useState<string>('ALL');
    const [monat, setMonatRoh] = useState<string>('alle');
    const [lohnSeite, setLohnSeite] = useState(0);
    // Letzte Antwort samt Schlüssel der Anfrage: weicht er vom aktuellen ab, lädt die Liste gerade.
    const [lohnStand, setLohnStand] = useState<LohnStand>({ schluessel: '', eintraege: [], gesamt: 0, fehler: false });
    const [bwaListe, setBwaListe] = useState<Bwa[]>([]);
    // Zählt hoch, wenn sich eine BWA oder Lohnabrechnung geändert hat; löst das Neuladen der Liste aus.
    const [listenStand, setListenStand] = useState(0);

    const setJahr = useCallback((j: number) => { setJahrRoh(j); setLohnSeite(0); }, []);
    const setSteuerberaterFilter = useCallback((f: string) => { setSteuerberaterRoh(f); setLohnSeite(0); }, []);
    const setMonat = useCallback((m: string) => { setMonatRoh(m); setLohnSeite(0); }, []);

    const ladeJahre = useCallback(() => Promise.all([
        fetch('/api/lohnabrechnungen/jahre'),
        fetch('/api/bwa/jahre')
    ])
        .then(async ([lohnJahreRes, bwaJahreRes]) => {
            if (!lohnJahreRes.ok || !bwaJahreRes.ok) throw new Error('Abrechnungsjahre konnten nicht geladen werden.');
            const lohnJahre = await lohnJahreRes.json();
            const bwaJahre = await bwaJahreRes.json();
            setVerfuegbareJahre(jahreZusammenfuehren(new Date().getFullYear(), lohnJahre, bwaJahre));
        })
        .catch((e) => {
            console.error('Fehler beim Laden der Jahre', e);
            showError('Abrechnungsjahre konnten nicht geladen werden.');
        }), [showError]);

    const lohnAdresse = lohnabrechnungenAdresse(steuerberaterFilter, jahr, monat, lohnSeite);
    const lohnSchluessel = `${lohnAdresse}#${listenStand}`;

    // Laden im Effekt: Jahr-, Filter-, Seiten- oder Reiterwechsel bricht die alte Anfrage ab,
    // damit ihre späte Antwort die neuere Liste nicht überschreibt.
    useEffect(() => {
        if (!sichtbar || (unterreiter !== 'lohnabrechnungen' && unterreiter !== 'bwa')) return;
        const abbruch = new AbortController();
        const melde = (fehlertext: string) => (e: unknown) => {
            if (abbruch.signal.aborted) return;
            console.error(fehlertext, e);
            showError(e instanceof Error && e.message ? e.message : fehlertext);
        };
        if (unterreiter === 'lohnabrechnungen') {
            const fehlertext = 'Lohnabrechnungen konnten nicht geladen werden.';
            holeSeite<Lohnabrechnung>(lohnAdresse, fehlertext, abbruch.signal)
                .then((seite) => {
                    if (!abbruch.signal.aborted) setLohnStand({ schluessel: lohnSchluessel, eintraege: seite.eintraege, gesamt: seite.gesamt, fehler: false });
                })
                .catch((e: unknown) => {
                    if (abbruch.signal.aborted) return;
                    setLohnStand(alt => ({ ...alt, schluessel: lohnSchluessel, fehler: true }));
                    melde(fehlertext)(e);
                });
        } else {
            const fehlertext = 'Auswertungen konnten nicht geladen werden.';
            fetch(`/api/bwa/jahr/${jahr}`, { signal: abbruch.signal })
                .then(async (res) => {
                    if (!res.ok) throw new Error(fehlertext);
                    const liste = await res.json();
                    if (!abbruch.signal.aborted) setBwaListe(liste);
                })
                .catch(melde(fehlertext));
        }
        return () => abbruch.abort();
    }, [sichtbar, unterreiter, jahr, lohnAdresse, lohnSchluessel, showError]);

    // Lädt die Liste des offenen Unterreiters neu (BWA bzw. Lohnabrechnungen).
    const ladeListeNeu = useCallback(() => setListenStand(n => n + 1), []);

    return {
        jahr, setJahr, verfuegbareJahre, steuerberaterFilter, setSteuerberaterFilter, monat, setMonat,
        lohnabrechnungen: lohnStand.eintraege, lohnGesamt: lohnStand.gesamt,
        lohnLaedt: lohnStand.schluessel !== lohnSchluessel, lohnFehler: lohnStand.fehler,
        lohnSeite, setLohnSeite, bwaListe, ladeJahre,
        ladeBwaNeu: ladeListeNeu, ladeLohnabrechnungenNeu: ladeListeNeu,
    };
}
