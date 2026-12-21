import { Button } from '../../components/ui/button';
import type { ZeitkontoStatus } from '../../types/zeitkonto';
import { beschreibeArbeitszeit, tagAnzeige } from './zeitkontoRegeln';
import type { Zeitkonto } from './useZeitkonto';

const Platzhalter = () => (
    <div className="h-28 rounded-lg border border-slate-200 bg-slate-50 motion-safe:animate-pulse" aria-label="Arbeitszeit wird geladen" />
);

interface Props {
    zeitkonto: Zeitkonto;
    /** Recht „Zeiterfassung sehen“ (null = wird geprüft). */
    darfZeiterfassung: boolean | null;
    istGeschaeftsfuehrer: boolean;
}

/** „Arbeitszeit erfassen“ im Bearbeiten-Dialog einer bestehenden Person: Stand, Verlauf, Ändern und Ausschalten. */
export function ArbeitszeitStatus({ zeitkonto, darfZeiterfassung, istGeschaeftsfuehrer }: Props) {
    if (darfZeiterfassung === null) return <Platzhalter />;
    if (darfZeiterfassung === false) {
        return (
            <p className="rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-600">
                Arbeitszeit und Zeitkonto pflegt, wer die Zeiterfassung sehen darf.
            </p>
        );
    }
    if (zeitkonto.laedt) return <Platzhalter />;
    const status = zeitkonto.status;
    if (!status) return null;
    const beschaeftigt = zeitkonto.wechsel.laedt;
    return (
        <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-3">
            <div className="flex items-start justify-between gap-3">
                <div>
                    <p className="text-sm font-medium text-slate-800">Arbeitszeit erfassen</p>
                    <p className="mt-1 text-xs text-slate-500">
                        {status.hinweis || 'Die Arbeitszeit ist eingerichtet.'}
                    </p>
                </div>
                <span className={`shrink-0 rounded-md px-2 py-1 text-xs font-medium ${status.fuehrtZeitkonto ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-600'}`}>
                    {status.fuehrtZeitkonto ? 'An' : 'Aus'}
                </span>
            </div>
            {istGeschaeftsfuehrer && !status.aktuell && (
                <div className="rounded-md bg-rose-50 border border-rose-100 p-3 text-xs text-rose-800">
                    <p className="font-semibold">Hinweis für Geschäftsführer:</p>
                    <p className="mt-0.5 text-slate-600">
                        Als Geschäftsführer musst du keine Arbeitszeit einrichten. Du kannst Zeiten projektbezogen erfassen, ohne dass Soll-Stunden oder Monatsabschlüsse berechnet werden. Das Einrichten einer Arbeitszeit ist vollkommen optional.
                    </p>
                </div>
            )}
            {status.aktuell && (
                <p className="text-xs text-slate-600">
                    Aktuell seit {tagAnzeige(status.aktuell.gueltigVon)}
                    {' · '}{beschreibeArbeitszeit(status.aktuell, zeitkonto.modelle)}.
                </p>
            )}
            {status.historie.length > 0 && <Verlauf status={status} zeitkonto={zeitkonto} />}
            <div className="flex flex-wrap gap-2 border-t border-slate-100 pt-3">
                {status.fuehrtZeitkonto ? (
                    <>
                        <Button type="button" size="sm" variant="outline" onClick={zeitkonto.oeffnen} disabled={beschaeftigt} className="border-rose-300 text-rose-700 hover:bg-rose-50">
                            {status.aktuell ? 'Arbeitszeit bearbeiten' : (istGeschaeftsfuehrer ? 'Arbeitszeit optional einrichten' : 'Arbeitszeit einrichten')}
                        </Button>
                        <Button type="button" size="sm" variant="ghost" onClick={() => void zeitkonto.ausschalten()} disabled={beschaeftigt} className="text-rose-700 hover:bg-rose-50">
                            Arbeitszeit ausschalten
                        </Button>
                    </>
                ) : (
                    <Button type="button" size="sm" onClick={zeitkonto.oeffnen} disabled={beschaeftigt} className="bg-rose-600 text-white hover:bg-rose-700">
                        Arbeitszeit einschalten und einrichten
                    </Button>
                )}
            </div>
        </div>
    );
}

function Verlauf({ status, zeitkonto }: { status: ZeitkontoStatus; zeitkonto: Zeitkonto }) {
    return (
        <div className="border-t border-slate-100 pt-2">
            <p className="text-xs font-medium text-slate-600">Bisherige Arbeitszeiten</p>
            <ul className="mt-1 space-y-1 text-xs text-slate-500">
                {status.historie.slice().reverse().map(version => (
                    <li key={version.id}>
                        Ab {tagAnzeige(version.gueltigVon)}
                        {version.gueltigBis ? ` bis ${tagAnzeige(version.gueltigBis)}` : ''}
                        {' · '}{beschreibeArbeitszeit(version, zeitkonto.modelle)}
                    </li>
                ))}
            </ul>
        </div>
    );
}
