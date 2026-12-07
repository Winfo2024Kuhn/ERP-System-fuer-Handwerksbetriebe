import { useCallback, useEffect, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { holeSeite } from '../../lib/holeSeite';
import { seitenAnzahl } from '../../lib/seitenAnzahl';
import {
    filterGesetzt as istGefiltert, ladeMitarbeiterSeite, leseUebersichtAdresse, MITARBEITER_JE_SEITE, mitarbeiterSeiteUrl,
    STANDARD_STAND, uebersichtParameter, type UebersichtFilter,
} from './mitarbeiterSeite';
import type { Mitarbeiter } from './mitarbeiterTypen';

const FEHLER = 'Mitarbeiter konnten nicht geladen werden.';

/**
 * Mitarbeiter-Übersicht seitenweise: Seite, Suche, Abteilung und Status stehen in der Adresse
 * (`?seite=&suche=&abteilung=&status=`), der Server filtert und zählt. Suche und Filter springen auf Seite 1,
 * Tippen ersetzt den Verlaufseintrag. Späte Antworten verwirft `useGeladeneDaten`; gibt es die gewählte Seite
 * nicht mehr, geht es auf die letzte.
 */
export function useMitarbeiterSeite() {
    const [params, setParams] = useSearchParams();
    const zeigeFehler = useToast().error;
    const stand = useMemo(() => leseUebersichtAdresse(params), [params]);
    const { seite, suche, abteilungId, status } = stand;
    const lader = useCallback(
        (signal: AbortSignal) => ladeMitarbeiterSeite({ seite, suche, abteilungId, status }, signal),
        [seite, suche, abteilungId, status],
    );
    const geladen = useGeladeneDaten(`${seite}|${suche}|${abteilungId ?? ''}|${status}`, lader, zeigeFehler, FEHLER);
    const gesamt = geladen.daten?.gesamt ?? 0;
    const letzte = seitenAnzahl(gesamt, MITARBEITER_JE_SEITE) - 1;
    const fertig = !!geladen.daten && !geladen.laedt && !geladen.veraltet;
    const gibtSeiteNichtMehr = fertig && seite > letzte;
    const gefiltert = istGefiltert(stand);
    const nichtAktive = useNurNichtAktive(fertig && !gefiltert && gesamt === 0);

    const setzeSeite = useCallback((neu: number) => {
        setParams(alt => uebersichtParameter(alt, { ...leseUebersichtAdresse(alt), seite: neu }));
    }, [setParams]);

    const setzeSuche = useCallback((text: string) => {
        setParams(alt => uebersichtParameter(alt, { ...leseUebersichtAdresse(alt), seite: 0, suche: text }), { replace: true });
    }, [setParams]);

    const setzeFilter = useCallback((teil: Partial<UebersichtFilter>) => {
        setParams(alt => uebersichtParameter(alt, { ...leseUebersichtAdresse(alt), ...teil, seite: 0 }));
    }, [setParams]);

    const filterZuruecksetzen = useCallback(() => {
        setParams(alt => uebersichtParameter(alt, STANDARD_STAND));
    }, [setParams]);

    useEffect(() => {
        if (gibtSeiteNichtMehr) setParams(alt => uebersichtParameter(alt, { ...leseUebersichtAdresse(alt), seite: letzte }), { replace: true });
    }, [gibtSeiteNichtMehr, letzte, setParams]);

    return {
        eintraege: geladen.daten?.eintraege ?? [],
        gesamt,
        seite,
        suche,
        abteilungId,
        status,
        /** Suche, Abteilung oder Status weichen vom Standard ab. */
        filterGesetzt: gefiltert,
        /** Ohne Filter gibt es keine aktiven, aber nicht aktive Mitarbeiter (Leer-Zustand ist dann ein Filter-Leerzustand). */
        nurNichtAktive: nichtAktive.nurNichtAktive,
        /** Die Prüfung auf nicht aktive läuft noch; bis dahin Platzhalter statt Leer-Zustand zeigen. */
        prueftNichtAktive: nichtAktive.prueft,
        laedt: geladen.laedt,
        /** Die gezeigten Einträge gehören noch zur vorherigen Seite, Suche oder Filterwahl. */
        veraltet: geladen.veraltet,
        fehler: geladen.fehler,
        setzeSeite,
        setzeSuche,
        setzeFilter,
        filterZuruecksetzen,
        neuLaden: geladen.neuLaden,
    };
}

/** Die Zusatzprüfung ist nur ein Hinweis: Scheitert sie, bleibt es still beim Leer-Zustand „Noch keine Mitarbeiter“. */
const ohneMeldung = () => {};

/**
 * Nur wenn die Standardansicht („Aktiv“, ohne Suche) leer ist: gibt es überhaupt Mitarbeiter?
 * Eine kleine Abfrage mit einem Eintrag ohne Status-Filter beantwortet das.
 */
function useNurNichtAktive(pruefen: boolean): { nurNichtAktive: boolean; prueft: boolean } {
    const lader = useCallback(
        (signal: AbortSignal) => holeSeite<Mitarbeiter>(mitarbeiterSeiteUrl({ ...STANDARD_STAND, status: 'alle' }, 1), FEHLER, signal),
        [],
    );
    const geprueft = useGeladeneDaten(pruefen ? 'alle' : null, lader, ohneMeldung, FEHLER);
    return {
        nurNichtAktive: pruefen && !geprueft.fehler && (geprueft.daten?.gesamt ?? 0) > 0,
        prueft: pruefen && geprueft.laedt,
    };
}

export type MitarbeiterSeiteStand = ReturnType<typeof useMitarbeiterSeite>;
