import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';

interface Ort<T extends string> {
    reiter: T;
    /** Thema im Reiter, wie es in der Adresse steht. Fehlt es oder gibt es das nicht, gilt das erste. */
    thema: string | undefined;
}

/** Teil der Adresse hinter der Seite, z. B. `#zeiterfassung/datev`. */
export const adresseVon = (reiter: string, thema?: string) => `#${reiter}${thema ? `/${encodeURIComponent(thema)}` : ''}`;

/**
 * Merkt sich Reiter und Thema in der Adresszeile (z. B. `/einstellungen#zeiterfassung/datev`).
 *
 * <p>Bewusst `replaceState` statt `pushState`: Sonst müsste man den
 * Zurück-Knopf für jeden angetippten Reiter einmal extra drücken, um die
 * Seite überhaupt zu verlassen. So bleibt die Adresse trotzdem teilbar und
 * ein Lesezeichen landet an der richtigen Stelle.</p>
 *
 * <p>Vor jedem Wechsel, ob per Klick, Pfeiltaste oder `#`-Link, läuft
 * `darfVerlassen` (siehe `components/themen/useUngespeichert.ts`).</p>
 */
export function useReiterInAdresse<T extends string>(
    reiter: readonly T[],
    start: T,
    darfVerlassen: (art: 'thema' | 'reiter') => boolean | Promise<boolean>,
) {
    const [ort, setOrt] = useState<Ort<T>>(() => ortAusAdresse(reiter) ?? { reiter: start, thema: undefined });
    const aktuell = useRef({ ort, darfVerlassen });
    useLayoutEffect(() => { aktuell.current = { ort, darfVerlassen }; });

    /** `false` (auch später), wenn der Nutzer geblieben ist. */
    const wechsle = useCallback((ziel: T, thema?: string): boolean | Promise<boolean> => {
        const { ort: hier, darfVerlassen: darf } = aktuell.current;
        if (ziel === hier.reiter && thema === hier.thema) return true;
        const umschalten = (weiter: boolean) => {
            if (weiter) {
                setOrt({ reiter: ziel, thema });
                setzeAdresse(ziel, thema);
            }
            return weiter;
        };
        const antwort = darf(ziel === hier.reiter ? 'thema' : 'reiter');
        return typeof antwort === 'boolean' ? umschalten(antwort) : antwort.then(umschalten);
    }, []);

    // Links wie „Einstellungen → Abteilungen & Rechte“ (`href="#berechtigungen"`) wechseln über die Adresse.
    useEffect(() => {
        const beiHashWechsel = () => {
            const ziel = ortAusAdresse(reiter);
            const { ort: hier } = aktuell.current;
            if (!ziel || (ziel.reiter === hier.reiter && ziel.thema === hier.thema)) return;
            // Bis zur Antwort zeigt die Adresse weiter den offenen Ort.
            setzeAdresse(hier.reiter, hier.thema);
            void wechsle(ziel.reiter, ziel.thema);
        };
        window.addEventListener('hashchange', beiHashWechsel);
        return () => window.removeEventListener('hashchange', beiHashWechsel);
    }, [reiter, wechsle]);

    return { aktiv: ort.reiter, thema: ort.thema, wechsle };
}

function setzeAdresse(reiter: string, thema?: string) {
    window.history.replaceState(window.history.state, '', `${window.location.pathname}${window.location.search}${adresseVon(reiter, thema)}`);
}

function ortAusAdresse<T extends string>(reiter: readonly T[]): Ort<T> | undefined {
    const [vorn, ...rest] = window.location.hash.replace(/^#/, '').split('/');
    const treffer = reiter.find((r) => r === vorn);
    return treffer && { reiter: treffer, thema: entschluessle(rest.join('/')) };
}

function entschluessle(text: string): string | undefined {
    try {
        return decodeURIComponent(text) || undefined;
    } catch {
        return undefined; // Kaputte Adresse, z. B. „#ki/%“: wie ohne Thema.
    }
}
