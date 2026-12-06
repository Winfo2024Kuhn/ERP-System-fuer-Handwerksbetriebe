import { useCallback, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import { aktuellesJahr } from '../../lib/datum';
import {
    detailParameter, leseDetailFilter, leseUebersichtFilter, uebersichtParameter,
    type DetailFilter, type UebersichtFilter,
} from './adresse';

/** `ersetzen`: kein neuer Eintrag im Verlauf (beim Tippen), damit „Zurück“ nicht Buchstabe für Buchstabe geht. */
interface SetzeOptionen { ersetzen?: boolean }

/** Filter der Übersicht aus der Adresse lesen und dorthin schreiben (Standardwerte bleiben weg). */
export function useUebersichtAdresse() {
    const [params, setParams] = useSearchParams();
    const jahrHeute = aktuellesJahr();
    const filter = useMemo(() => leseUebersichtFilter(params, jahrHeute), [params, jahrHeute]);
    const setze = useCallback((teil: Partial<UebersichtFilter>, optionen: SetzeOptionen = {}) => {
        setParams(uebersichtParameter({ ...filter, ...teil }, jahrHeute), { replace: optionen.ersetzen ?? false });
    }, [filter, jahrHeute, setParams]);
    return { filter, setze, jahrHeute };
}

/** Filter der Detailseite aus der Adresse lesen und dorthin schreiben. */
export function useDetailAdresse() {
    const [params, setParams] = useSearchParams();
    const jahrHeute = aktuellesJahr();
    const filter = useMemo(() => leseDetailFilter(params, jahrHeute), [params, jahrHeute]);
    const setze = useCallback((teil: Partial<DetailFilter>, optionen: SetzeOptionen = {}) => {
        setParams(detailParameter({ ...filter, ...teil }, jahrHeute), { replace: optionen.ersetzen ?? false });
    }, [filter, jahrHeute, setParams]);
    return { filter, setze, jahrHeute };
}
