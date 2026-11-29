import type { ReactNode } from 'react';
import { ArrowLeft, ArrowRight, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { SCHRITTE, nachbarSchritt, type SchrittId } from './schritte';

/** Platzhalter, solange das Ergebnis lädt. */
export function StundensatzLaden() {
    return (
        <div aria-label="Stundensatz wird berechnet" className="space-y-4">
            <div className="h-24 rounded-lg bg-slate-100 motion-safe:animate-pulse" />
            <div className="h-64 rounded-lg bg-slate-100 motion-safe:animate-pulse" />
        </div>
    );
}

/** Fehler beim ersten Laden: Meldung und „Erneut versuchen“. */
export function StundensatzFehler({ meldung, onErneut }: { meldung: string; onErneut: () => void }) {
    return (
        <div className="rounded-lg border border-slate-200 bg-white p-6 text-sm text-slate-700">
            <p>{meldung}</p>
            <Button variant="outline" size="sm" className="mt-3" onClick={onErneut}>
                <RefreshCw aria-hidden="true" className="h-4 w-4" />
                Erneut versuchen
            </Button>
        </div>
    );
}

/**
 * „Zurück“ und „Weiter“ unter dem Schritt, unten angeheftet, damit „Weiter“
 * auch bei langen Tabellen ohne Scrollen erreichbar ist. Im letzten Schritt gibt es kein „Weiter“.
 */
export function SchrittFuss({ schritt, onWechsel, abschluss }: {
    schritt: SchrittId;
    onWechsel: (schritt: SchrittId) => void;
    /** Rechts im letzten Schritt statt „Weiter“, z. B. „Auf alle Arbeitsgänge übernehmen“. */
    abschluss?: ReactNode;
}) {
    const zurueck = nachbarSchritt(schritt, -1);
    const weiter = nachbarSchritt(schritt, 1);
    const titel = (id: SchrittId | null) => SCHRITTE.find(s => s.id === id)?.titel ?? '';
    return (
        <div className="sticky bottom-0 z-10 flex items-center justify-between gap-2 border-t border-slate-200 bg-slate-50 py-3">
            {zurueck ? (
                <Button variant="outline" onClick={() => onWechsel(zurueck)}>
                    <ArrowLeft aria-hidden="true" className="h-4 w-4" />
                    Zurück
                </Button>
            ) : <span />}
            {!weiter && abschluss}
            {weiter && (
                <Button onClick={() => onWechsel(weiter)}>
                    Weiter: {titel(weiter)}
                    <ArrowRight aria-hidden="true" className="h-4 w-4" />
                </Button>
            )}
        </div>
    );
}
