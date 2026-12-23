import { formatProzent } from '../../../lib/dezimalZahl';
import { istSteuerfrei, kurzVermerk, steuerBetrag, type Umsatzsteuer } from '../../../lib/umsatzsteuer';
import { cn } from '../../../lib/utils';
import { formatCurrency, rabattBetrag } from '../helpers';

interface FooterSummenProps {
    nettosumme: number;
    globalRabatt?: number;
    /** Nach Abzug früherer Rechnungen: „(Rest)“ dazuschreiben. */
    istRestbetrag?: boolean;
    steuer: Umsatzsteuer | null;
    steuerFehler: boolean;
}

/**
 * Die Beträge rechts unten im Dokumenteditor. Mit Umsatzsteuer: Netto, MwSt und
 * Brutto. Ohne: nur „Gesamt“. Steht die Umsatzsteuer nicht fest, gibt es keine Beträge.
 */
export function FooterSummen({ nettosumme, globalRabatt, istRestbetrag, steuer, steuerFehler }: FooterSummenProps) {
    if (!steuer) {
        return (
            <span className={cn('font-medium', steuerFehler ? 'text-red-600' : 'text-slate-500')}>
                {steuerFehler ? 'Summe fehlt: Umsatzsteuer nicht geladen' : 'Summe wird geladen …'}
            </span>
        );
    }

    const hatRabatt = (globalRabatt ?? 0) > 0;
    // Zentrale Rundung wie im PDF und beim Speichern.
    const nachRabatt = nettosumme - rabattBetrag(nettosumme, globalRabatt);
    const rest = istRestbetrag ? ' (Rest)' : '';

    if (istSteuerfrei(steuer)) {
        const vermerk = kurzVermerk(steuer.steuerart);
        return (
            <>
                {hatRabatt && (
                    <>
                        <Wert name={`Summe${rest}`} betrag={nettosumme} />
                        <RabattProzent wert={globalRabatt} />
                        <Trenner />
                    </>
                )}
                <Endbetrag name={`Gesamt${rest}`} betrag={nachRabatt} />
                {vermerk && <span className="text-slate-500">{vermerk}</span>}
            </>
        );
    }

    const mwst = steuerBetrag(nachRabatt, steuer.satz);
    const satz = formatProzent(steuer.satz * 100);
    return (
        <>
            <Wert name={`Netto${rest}`} betrag={nettosumme} />
            {hatRabatt && (
                <div className="flex items-center gap-1.5">
                    <RabattProzent wert={globalRabatt} />
                    <span className="text-slate-300">→</span>
                    <span className="font-medium text-slate-600">{formatCurrency(nachRabatt)} €</span>
                </div>
            )}
            {/* Mit Rabatt stehen vier Beträge da; auf schmalen Bildschirmen weicht die MwSt und steht dann nur am Brutto. */}
            <Wert name={`MwSt ${satz}`} betrag={mwst} className="text-slate-500" rahmen={hatRabatt ? 'max-[1359px]:hidden' : undefined} />
            <Trenner />
            <Endbetrag name="Brutto" betrag={nachRabatt + mwst} titel={hatRabatt ? `enthält ${formatCurrency(mwst)}\u00a0€ MwSt (${satz})` : undefined} />
        </>
    );
}

function Wert({ name, betrag, className = 'font-medium text-slate-600', rahmen }: { name: string; betrag: number; className?: string; rahmen?: string }) {
    return (
        <div className={cn('flex items-center gap-1.5', rahmen)}>
            <span className="text-slate-400">{name}:</span>
            <span className={className}>{formatCurrency(betrag)} €</span>
        </div>
    );
}

function Endbetrag({ name, betrag, titel }: { name: string; betrag: number; titel?: string }) {
    return (
        <div className="flex items-center gap-1.5" title={titel}>
            <span className="font-bold text-slate-700">{name}:</span>
            <span className="font-bold text-rose-600">{formatCurrency(betrag)} €</span>
        </div>
    );
}

const RabattProzent = ({ wert }: { wert?: number }) => <span className="text-rose-500 text-[10px] font-semibold">−{wert}%</span>;
const Trenner = () => <div className="h-3 w-px bg-slate-200" />;
