import { InfoButton } from '../../components/ui/info-button';

const ORTE: [was: string, wo: string, beispiel: string][] = [
    ['Bar bezahlt', 'Kasse', 'Bon vom Baumarkt, Kunde zahlt bar'],
    ['Rechnung, noch offen', 'Rechnungen und Offene Posten', 'egal ob per E-Mail oder gescannt'],
    ['Rechnung, schon bezahlt', 'Rechnungen', 'zum Beispiel per Lastschrift'],
    ['Rechnung, bar bezahlt', 'Kasse und Rechnungen', ''],
    ['Kassenbon mit EC-Karte', 'Belege, Kassenbons', 'zum Beispiel Tanken'],
];

/** „Was steht wo?“, derselbe Text neben den Überschriften „Kasse“ und „Belege“. */
export function WasStehtWoInfo() {
    return (
        <InfoButton titel="Was steht wo?">
            <dl className="space-y-2">
                {ORTE.map(([was, wo, beispiel]) => (
                    <div key={was}>
                        <dt className="font-medium text-slate-900">{was}</dt>
                        <dd>{wo}{beispiel && <span className="text-slate-600"> ({beispiel})</span>}</dd>
                    </div>
                ))}
            </dl>
            <p className="mt-3 border-t border-slate-200 pt-3">Alles Gescannte wartet zuerst auf deine Prüfung. Danach legt das Programm es selbst an die richtige Stelle.</p>
        </InfoButton>
    );
}
