import { AlertCircle, Plus, Users } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { filterBeschreibung } from './mitarbeiterSeite';
import type { Abteilung } from './mitarbeiterTypen';
import type { MitarbeiterSeiteStand } from './useMitarbeiterSeite';

/** Ladefehler der Übersicht; ist gefiltert (z. B. ungültige Abteilung), lässt sich der Filter direkt zurücksetzen. */
export function LadeFehler({ text, onNochmal, onFilterZuruecksetzen }: {
    text: string;
    onNochmal: () => void;
    onFilterZuruecksetzen?: () => void;
}) {
    return (
        <div role="alert" className="flex flex-col items-center gap-3 rounded-lg border border-slate-200 bg-white py-12 text-center">
            <AlertCircle aria-hidden className="h-8 w-8 text-red-600" />
            <p className="text-slate-800">{text}</p>
            <div className="flex flex-wrap justify-center gap-2">
                <Button variant="outline" size="sm" onClick={onNochmal}>Erneut versuchen</Button>
                {onFilterZuruecksetzen && (
                    <Button variant="outline" size="sm" onClick={onFilterZuruecksetzen}>Filter zurücksetzen</Button>
                )}
            </div>
        </div>
    );
}

interface LeerProps {
    liste: MitarbeiterSeiteStand;
    abteilungen: Abteilung[];
    darfAendern: boolean;
    onNeu: () => void;
}

/**
 * Leere Übersicht in drei Fällen: gefiltert ohne Treffer (Filter zurücksetzen), Standardansicht ohne aktive,
 * aber mit nicht aktiven Mitarbeitern (nicht aktive anzeigen) und noch gar keine Mitarbeiter (anlegen, nur Admins).
 */
export function Leer(props: LeerProps) {
    return (
        <div className="flex flex-col items-center gap-3 rounded-lg border border-dashed border-slate-200 bg-slate-50 py-12 text-center">
            <Users aria-hidden className="h-10 w-10 text-slate-400" />
            <LeerInhalt {...props} />
        </div>
    );
}

function LeerInhalt({ liste, abteilungen, darfAendern, onNeu }: LeerProps) {
    if (liste.filterGesetzt) {
        return (
            <>
                <p className="font-medium text-slate-800">Keine Mitarbeiter gefunden</p>
                <p className="text-sm text-slate-600">{filterBeschreibung(liste, abteilungen)}</p>
                <Button variant="outline" size="sm" onClick={liste.filterZuruecksetzen}>Filter zurücksetzen</Button>
            </>
        );
    }
    if (liste.nurNichtAktive) {
        return (
            <>
                <p className="font-medium text-slate-800">Keine aktiven Mitarbeiter</p>
                <p className="text-sm text-slate-600">Alle Mitarbeiter stehen auf „nicht aktiv“.</p>
                <Button variant="outline" size="sm" onClick={() => liste.setzeFilter({ status: 'nicht-aktiv' })}>Nicht aktive anzeigen</Button>
            </>
        );
    }
    return (
        <>
            <p className="font-medium text-slate-800">Noch keine Mitarbeiter</p>
            {darfAendern
                ? <Button variant="outline" size="sm" onClick={onNeu}><Plus aria-hidden className="h-4 w-4" />Neuer Mitarbeiter</Button>
                : <p className="text-sm text-slate-600">Neue Mitarbeiter legt ein Admin an.</p>}
        </>
    );
}
