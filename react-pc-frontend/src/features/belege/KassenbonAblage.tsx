import { Receipt } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { KeinRechtKarte } from '../../components/ui/kein-recht-karte';
import { SuchFeld } from '../../components/ui/such-feld';
import type { Beleg } from '../../types';
import { BELEG_SUCHE_MAX } from './belegeApi';
import { BelegListe } from './BelegListe';
import type { useBelegListe } from './useBelegListe';

interface Props {
    liste: ReturnType<typeof useBelegListe>;
    suche: string;
    onSuche: (text: string) => void;
    onOeffne: (beleg: Beleg) => void;
    onNeuLaden: () => void;
}

/** Reiter „Kassenbons“: geprüfte Bons, die nicht bar bezahlt sind, mit Suche. */
export function KassenbonAblage({ liste, suche, onSuche, onOeffne, onNeuLaden }: Props) {
    if (liste.keinRecht) return <KeinRechtKarte wofuer="Belege" />;
    return (
        <div className="space-y-4">
            <SuchFeld wert={suche} onSuche={onSuche} beschriftung="Kassenbons durchsuchen" platzhalter="Name, Nummer" maxLaenge={BELEG_SUCHE_MAX} className="max-w-md" />
            <BelegListe titel="Kassenbons" {...liste} onMehrLaden={liste.mehrLaden} onNeuLaden={onNeuLaden} onOeffne={onOeffne} leer={
                <Card className="p-12 text-center">
                    <Receipt className="mx-auto mb-3 h-10 w-10 text-slate-400" aria-hidden="true" />
                    <p className="break-words font-medium text-slate-900">{suche.trim() ? `Kein Beleg zu „${suche.trim()}“ gefunden.` : 'Noch keine Kassenbons'}</p>
                    {suche.trim() ? <Button type="button" variant="outline" size="sm" className="mt-3" onClick={() => onSuche('')}>Suche leeren</Button>
                        : <p className="mt-1 text-sm text-slate-600">Hier liegen geprüfte Bons, die mit Karte bezahlt sind, zum Beispiel vom Tanken.</p>}
                </Card>
            } />
        </div>
    );
}
