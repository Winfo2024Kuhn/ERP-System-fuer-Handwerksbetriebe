import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';

type Teil = Record<string, string | number | null>;

const speicherName = (seite: string) => `seiten-adresse-${seite}`;

function leseGemerkt(seite: string): string {
    try { return sessionStorage.getItem(speicherName(seite)) ?? ''; } catch { return ''; }
}

function mit(params: URLSearchParams, teil: Teil): URLSearchParams {
    const neu = new URLSearchParams(params);
    for (const [name, wert] of Object.entries(teil)) {
        if (wert === null || wert === '') neu.delete(name); else neu.set(name, String(wert));
    }
    return neu;
}

/**
 * Zustand einer Seite in der Adresse: Monat, Reiter, Suche, offener Beleg. So gehen „Zurück“, Neuladen
 * und Weitergeben des Links wie überall. `gemerkt` nennt die Angaben, die beim Wechsel zwischen Kasse und
 * Belege stehen bleiben (nur für diese Browser-Sitzung); eine Adresse mit eigenen Angaben hat Vorrang.
 */
export function useSeitenAdresse(seite: string, gemerkt: readonly string[]) {
    const [params, setParams] = useSearchParams();
    const { state } = useLocation() as { state: { vonHier?: boolean } | null };
    const navigate = useNavigate();
    const [start] = useState(() => leseGemerkt(seite));
    const [offen, setOffen] = useState(params.size === 0 && start !== '');
    if (offen && params.size > 0) setOffen(false);
    const gueltig = useMemo(() => offen ? new URLSearchParams(start) : params, [offen, start, params]);

    useEffect(() => { if (offen) setParams(new URLSearchParams(start), { replace: true }); }, [offen, start, setParams]);

    const zuMerken = new URLSearchParams(gemerkt.flatMap((name) => { const wert = gueltig.get(name); return wert ? [[name, wert]] : []; })).toString();
    useEffect(() => {
        try { sessionStorage.setItem(speicherName(seite), zuMerken); } catch { /* Speicher gesperrt: Dann fängt die Seite eben vorn an. */ }
    }, [seite, zuMerken]);

    // Die Suche meldet sich entprellt, also mit einem `setze` von vorhin. Es muss auf den heutigen Stand
    // schreiben, sonst nähme es einen inzwischen gewechselten Monat wieder zurück.
    const jetzt = useRef({ gueltig, state });
    useEffect(() => { jetzt.current = { gueltig, state }; }, [gueltig, state]);

    const wert = useCallback((name: string) => gueltig.get(name), [gueltig]);
    /** Angaben ändern; `ersetzen` legt keinen Schritt für „Zurück“ an (beim Tippen und Weiterblättern). */
    const setze = useCallback((teil: Teil, { ersetzen = false } = {}) => {
        const neu = { gueltig: mit(jetzt.current.gueltig, teil), state: ersetzen ? jetzt.current.state : { vonHier: true } };
        jetzt.current = neu;
        setParams(neu.gueltig, { replace: ersetzen, state: neu.state });
    }, [setParams]);
    /** Fenster schließen: denselben Weg zurück, wenn es hier aufging, sonst nur die Angaben entfernen. */
    const schliesse = useCallback((...namen: string[]) => {
        if (state?.vonHier) navigate(-1);
        else setParams(mit(gueltig, Object.fromEntries(namen.map((n) => [n, null]))), { replace: true });
    }, [gueltig, navigate, setParams, state]);

    return { wert, setze, schliesse };
}

export type SeitenAdresse = ReturnType<typeof useSeitenAdresse>;
