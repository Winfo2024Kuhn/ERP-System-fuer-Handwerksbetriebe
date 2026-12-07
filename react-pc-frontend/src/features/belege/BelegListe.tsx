import { AlertCircle, Receipt, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import type { Beleg } from '../../types';
import type { BelegAnsicht } from './belegeApi';
import { BelegZeile } from './BelegZeile';

export interface BelegListeProps {
    ansicht: BelegAnsicht;
    /** Geltende Suche – für den Leer-Text „nichts gefunden“. */
    suche: string;
    eintraege: Beleg[];
    gesamt: number;
    laedt: boolean;
    laedtMehr: boolean;
    fehler: string | null;
    keinRecht: boolean;
    onMehrLaden: () => void;
    onNeuLaden: () => void;
    onOeffne: (beleg: Beleg) => void;
}

const HINWEIS_HOCHLADEN = 'Belege werden über die Handy-App gescannt oder hier hochgeladen.';

function LeerZustand({ ansicht, suche }: { ansicht: BelegAnsicht; suche: string }) {
    const begriff = suche.trim();
    const titel = begriff ? `Keine Belege zu „${begriff}“ gefunden.`
        : ansicht === 'eingang' ? 'Keine offenen Belege zur Prüfung' : 'Noch keine Belege';
    return (
        <Card className="p-12 text-center text-slate-500">
            <Receipt className="w-12 h-12 mx-auto mb-3 text-slate-300" aria-hidden="true" />
            <p className="font-medium text-slate-700">{titel}</p>
            <p className="text-sm mt-1">{begriff ? 'Suchbegriff ändern oder leeren.' : HINWEIS_HOCHLADEN}</p>
        </Card>
    );
}

function KeinRecht() {
    return (
        <Card className="p-12 text-center border-amber-200 bg-amber-50">
            <AlertCircle className="w-12 h-12 mx-auto mb-3 text-amber-500" aria-hidden="true" />
            <p className="font-medium text-amber-900">Keine Berechtigung für Belege</p>
            <p className="text-sm mt-2 text-amber-800 max-w-md mx-auto">
                Ihr Benutzer darf Belege nicht sehen. Ein Administrator kann Ihre Abteilung unter
                {' '}<strong>Einstellungen → Abteilungen & Rechte</strong> für Belege freischalten.
                Prüfen Sie auch, ob Ihr Login mit einem Mitarbeiter verknüpft ist (gleiche E-Mail).
            </p>
        </Card>
    );
}

/**
 * Belegliste mit ihren Zuständen: Platzhalter beim ersten Laden, fehlendes Recht, Ladefehler
 * mit „Erneut laden“, leer (unterscheidet „nichts gefunden“ von „noch keine Belege“) und die
 * Zeilen mit „Mehr laden“. Daten und Nachladen kommen von `useBelegListe`.
 */
export function BelegListe(props: BelegListeProps) {
    const { ansicht, suche, eintraege, gesamt, laedt, laedtMehr, fehler, keinRecht, onMehrLaden, onNeuLaden, onOeffne } = props;
    if (keinRecht) return <KeinRecht />;
    if (fehler && eintraege.length === 0) {
        return (
            <Card role="alert" className="p-12 text-center border-red-200 bg-red-50">
                <AlertCircle className="w-12 h-12 mx-auto mb-3 text-red-600" aria-hidden="true" />
                <p className="font-medium text-red-900">{fehler}</p>
                <Button variant="outline" size="sm" className="mt-4" onClick={onNeuLaden}>
                    <RefreshCw className="w-4 h-4" aria-hidden="true" />
                    Erneut laden
                </Button>
            </Card>
        );
    }
    if (laedt && eintraege.length === 0) {
        return (
            <div role="status" aria-label="Belege werden geladen" className="space-y-2">
                {Array.from({ length: 4 }, (_, i) => (
                    <div key={i} className="flex items-center gap-4 rounded-xl border border-slate-200 bg-white p-4">
                        <div className="h-12 w-12 rounded-lg bg-slate-100 motion-safe:animate-pulse" />
                        <div className="flex-1 space-y-2">
                            <div className="h-4 w-1/3 rounded bg-slate-200 motion-safe:animate-pulse" />
                            <div className="h-3 w-1/2 rounded bg-slate-100 motion-safe:animate-pulse" />
                        </div>
                    </div>
                ))}
            </div>
        );
    }
    if (eintraege.length === 0) return <LeerZustand ansicht={ansicht} suche={suche} />;
    return (
        <div className="space-y-3">
            <ul className="space-y-2" aria-label="Belege" aria-busy={laedt}>
                {eintraege.map((beleg) => (
                    <li key={beleg.id}><BelegZeile beleg={beleg} onClick={() => onOeffne(beleg)} /></li>
                ))}
            </ul>
            <MehrLadenLeiste angezeigt={eintraege.length} gesamt={gesamt} laedtMehr={laedtMehr} onMehrLaden={onMehrLaden} />
        </div>
    );
}
