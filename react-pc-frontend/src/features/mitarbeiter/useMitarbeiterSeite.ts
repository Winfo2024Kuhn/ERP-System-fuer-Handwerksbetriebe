import { useCallback, useEffect, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { seitenAnzahl } from '../../lib/seitenAnzahl';
import { ladeMitarbeiterSeite, leseUebersichtAdresse, MITARBEITER_JE_SEITE, uebersichtParameter } from './mitarbeiterSeite';

/**
 * Mitarbeiter-Übersicht seitenweise: Seite und Suche stehen in der Adresse (`?seite=&suche=`), der Server
 * sucht und zählt. Eine neue Suche springt auf Seite 1, Tippen ersetzt den Verlaufseintrag. Späte Antworten
 * verwirft `useGeladeneDaten`; gibt es die gewählte Seite nicht mehr, geht es auf die letzte.
 */
export function useMitarbeiterSeite() {
    const [params, setParams] = useSearchParams();
    const zeigeFehler = useToast().error;
    const { seite, suche } = useMemo(() => leseUebersichtAdresse(params), [params]);
    const lader = useCallback((signal: AbortSignal) => ladeMitarbeiterSeite({ seite, suche }, signal), [seite, suche]);
    const geladen = useGeladeneDaten(`${seite}|${suche}`, lader, zeigeFehler, 'Mitarbeiter konnten nicht geladen werden.');
    const gesamt = geladen.daten?.gesamt ?? 0;
    const letzte = seitenAnzahl(gesamt, MITARBEITER_JE_SEITE) - 1;
    const gibtSeiteNichtMehr = !!geladen.daten && !geladen.laedt && !geladen.veraltet && seite > letzte;

    const setzeSeite = useCallback((neu: number) => {
        setParams(alt => uebersichtParameter(alt, { ...leseUebersichtAdresse(alt), seite: neu }));
    }, [setParams]);

    const setzeSuche = useCallback((text: string) => {
        setParams(alt => uebersichtParameter(alt, { seite: 0, suche: text }), { replace: true });
    }, [setParams]);

    useEffect(() => {
        if (gibtSeiteNichtMehr) setParams(alt => uebersichtParameter(alt, { ...leseUebersichtAdresse(alt), seite: letzte }), { replace: true });
    }, [gibtSeiteNichtMehr, letzte, setParams]);

    return {
        eintraege: geladen.daten?.eintraege ?? [],
        gesamt,
        seite,
        suche,
        laedt: geladen.laedt,
        /** Die gezeigten Einträge gehören noch zur vorherigen Seite oder Suche. */
        veraltet: geladen.veraltet,
        fehler: geladen.fehler,
        setzeSeite,
        setzeSuche,
        neuLaden: geladen.neuLaden,
    };
}

export type MitarbeiterSeiteStand = ReturnType<typeof useMitarbeiterSeite>;
