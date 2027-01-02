import { Route } from 'react-router-dom';
import { RequireAdmin } from '../auth/RouteGuards';
import { Seite } from '../components/layout/Seite';
import type { Erweiterung } from './typen';

/**
 * Routen aller Erweiterungs-Seiten, im selben Rahmen wie die Core-Seiten. `caseSensitive`, weil der
 * Bereichsschutz Adressen genau vergleicht und eine andere Schreibweise sonst an ihm vorbeiführte.
 */
export function erweiterungsRouten(erweiterungen: Erweiterung[]) {
    return erweiterungen.flatMap(({ seiten }) => seiten.map(({ pfad, seite: Inhalt, nurAdmin }) => {
        const inhalt = <Seite><Inhalt /></Seite>;
        return <Route key={pfad} path={pfad} caseSensitive element={nurAdmin ? <RequireAdmin>{inhalt}</RequireAdmin> : inhalt} />;
    }));
}
