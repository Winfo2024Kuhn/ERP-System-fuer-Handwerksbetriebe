import { ArrowRight, CircleCheck } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { KeinRechtKarte } from '../../components/ui/kein-recht-karte';
import type { Beleg } from '../../types';
import type { EingangAnzahl } from './belegeApi';
import { BelegListe } from './BelegListe';
import type { useBelegListe } from './useBelegListe';

type Liste = ReturnType<typeof useBelegListe>;

interface Props {
    anzahl: EingangAnzahl | null;
    rechnungen: Liste;
    bons: Liste;
    onStart: () => void;
    onOeffne: (beleg: Beleg) => void;
    onZurKasse: () => void;
    onNeuLaden: () => void;
}

/** Reiter „Noch zu prüfen“: ein Knopf startet den Stapel, darunter, was darin liegt. */
export function NochZuPruefen({ anzahl, rechnungen, bons, onStart, onOeffne, onZurKasse, onNeuLaden }: Props) {
    if (rechnungen.keinRecht || bons.keinRecht) return <KeinRechtKarte wofuer="Belege" />;
    const listen = [rechnungen, bons];
    const offen = Math.max((anzahl?.rechnungen ?? 0) + (anzahl?.bons ?? 0), rechnungen.gesamt + bons.gesamt);
    const fertig = offen === 0 && listen.every((l) => !l.laedt && !l.fehler);
    const bar = anzahl?.bar ?? 0;
    const zurKasse = bar > 0 && (
        <Button type="button" variant="outline" size="sm" className="max-sm:min-h-11" onClick={onZurKasse}>{bar === 1 ? '1 Bar-Bon in der Kasse prüfen' : `${bar} Bar-Bons in der Kasse prüfen`}</Button>
    );
    if (fertig) {
        return (
            <Card className="flex flex-col items-center gap-2 p-12 text-center">
                <CircleCheck className="h-10 w-10 text-emerald-600" aria-hidden="true" />
                <h2 className="text-lg font-semibold text-slate-900">Alles geprüft</h2>
                <p className="mb-2 text-sm text-slate-600">Neue Belege vom Handy erscheinen hier von selbst.</p>
                {zurKasse}
            </Card>
        );
    }
    return (
        <div className="space-y-5">
            {offen > 0 && (
                <Card className="flex flex-wrap items-center justify-between gap-4 p-4">
                    <div className="min-w-0 flex-1 basis-64">
                        <h2 className="text-lg font-semibold text-slate-900">{offen === 1 ? '1 Beleg wartet auf die Prüfung' : `${offen} Belege warten auf die Prüfung`}</h2>
                        <p className="text-sm text-slate-600">Schau, ob alles stimmt. Danach legt das Programm jeden Beleg an seinen Platz.</p>
                    </div>
                    {zurKasse}
                    <Button type="button" className="max-sm:min-h-11 max-sm:w-full" onClick={onStart}>Der Reihe nach prüfen<ArrowRight className="h-4 w-4" aria-hidden="true" /></Button>
                </Card>
            )}
            <BelegListe titel="Rechnungen von Lieferanten" titelZeigen {...rechnungen} leer={null} onMehrLaden={rechnungen.mehrLaden} onNeuLaden={onNeuLaden} onOeffne={onOeffne} />
            <BelegListe titel="Kassenbons und Quittungen" titelZeigen {...bons} leer={null} onMehrLaden={bons.mehrLaden} onNeuLaden={onNeuLaden} onOeffne={onOeffne} />
        </div>
    );
}
