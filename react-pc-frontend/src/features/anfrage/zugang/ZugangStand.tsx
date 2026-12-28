import { useState } from 'react';
import { AlertTriangle, CircleCheck, Clock, Loader2, RefreshCw, UserPlus } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { StatusChip } from '../../../components/ui/status-chip';
import { formatDatum, formatUhrzeit } from '../../../lib/datum';
import { FreigebenKnopf } from './FreigebenKnopf';
import type { ZugangSteuerung } from './useAnfrageZugang';
import { ZugangInfo } from './ZugangAktion';
import type { ZugangAdresse } from './zugangApi';
import { hatFreienZugang, sperrgrund } from './zugangRegeln';

/** Zeile unten im Kopf der Anfrage: freie Zugänge mit Datum, oder der Grund, warum gerade nichts geht. */
export function ZugangStand({ steuerung, grundId }: { steuerung: ZugangSteuerung; grundId: string }) {
    const { zugang, beschaeftigt, erneutVersuchen } = steuerung;
    const grund = sperrgrund(zugang);
    const weitere = zugang.zugaenge.filter(z => !z.frei).map(z => z.email);

    return (
        <div className="space-y-2">
            {grund && (
                <div className="flex flex-wrap items-center gap-3">
                    <p id={grundId} className="flex min-w-0 items-center gap-2 text-sm text-slate-700">
                        <AlertTriangle aria-hidden="true" className="h-4 w-4 shrink-0 text-amber-600" /> {grund}
                    </p>
                    {zugang.stoerung && (
                        <Button variant="outline" size="sm" disabled={beschaeftigt} aria-busy={beschaeftigt} onClick={() => void erneutVersuchen()}>
                            {beschaeftigt
                                ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />
                                : <RefreshCw aria-hidden="true" className="h-4 w-4" />}
                            Erneut versuchen
                        </Button>
                    )}
                </div>
            )}
            {zugang.zugaenge.filter(z => z.frei).map((adresse, index) => (
                <div key={adresse.email} className="flex flex-wrap items-center gap-x-3 gap-y-2">
                    <FreierZugang steuerung={steuerung} adresse={adresse} />
                    {index === 0 && <ZugangInfo bezeichnung={zugang.bezeichnung} />}
                </div>
            ))}
            {hatFreienZugang(zugang) && !grund && weitere.length > 0 && (
                <FreigebenKnopf steuerung={steuerung} adressen={weitere} symbol={UserPlus} beschriftung="Weitere Adresse freigeben" variant="ghost" size="sm" className="-ml-3" />
            )}
        </div>
    );
}

function FreierZugang({ steuerung, adresse: { email, gueltigBis, mailGeplantUm } }: { steuerung: ZugangSteuerung; adresse: ZugangAdresse }) {
    const confirm = useConfirm();
    const [entzieht, setEntzieht] = useState(false);
    const { zugang: { bezeichnung }, beschaeftigt, entziehen } = steuerung;
    const datum = formatDatum(gueltigBis);
    const mailUhrzeit = formatUhrzeit(mailGeplantUm);

    const nachfragen = async () => {
        const ja = await confirm({
            title: `${bezeichnung} entziehen?`,
            message: `${email} kann sich danach nicht mehr neu anmelden. ${mailUhrzeit ? 'Die wartende Mail wird nicht mehr verschickt. ' : ''}Du kannst den Zugang später wieder freigeben.`,
            confirmLabel: `${bezeichnung} entziehen`,
            variant: 'danger',
            standardFokus: 'abbrechen',
        });
        if (!ja) return;
        setEntzieht(true);
        await entziehen(email);
        setEntzieht(false);
    };

    return (
        <>
            <StatusChip art="gut" symbol={CircleCheck}>{`${bezeichnung} frei${datum ? ` bis ${datum}` : ''}`}</StatusChip>
            <span className="min-w-0 text-sm text-slate-700 [overflow-wrap:anywhere]">{email}</span>
            {mailUhrzeit && (
                <span className="inline-flex items-center gap-1.5 text-sm text-slate-600">
                    <Clock aria-hidden="true" className="h-4 w-4 shrink-0" /> Mail geht um {mailUhrzeit} Uhr raus
                </span>
            )}
            <span className="inline-flex items-center gap-2">
                <FreigebenKnopf steuerung={steuerung} adressen={[email]} verlaengern symbol={RefreshCw} beschriftung="Verlängern" size="sm" aria-label={`Verlängern für ${email}`} />
                <Button
                    variant="outline" size="sm" disabled={beschaeftigt} aria-busy={entzieht} onClick={() => void nachfragen()} aria-label={`Entziehen für ${email}`}
                    className="text-red-600 hover:bg-red-50 hover:text-red-700 border-red-200"
                >
                    {entzieht && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />}
                    Entziehen
                </Button>
            </span>
        </>
    );
}
