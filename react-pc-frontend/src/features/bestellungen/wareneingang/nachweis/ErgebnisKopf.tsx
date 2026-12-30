import { AlertTriangle } from 'lucide-react';
import { Link } from 'react-router-dom';
import { Button } from '../../../../components/ui/button';
import { formatDatumUhrzeit } from '../../../../lib/datum';
import { cn } from '../../../../lib/utils';
import { ergebnisSatz, rechnungsFolge, warteGruende } from '../ergebnis';
import { lieferungPfad } from '../lieferungPfad';
import { OHNE_STAND, STAENDE } from '../stand';
import { MangelKlaerenInfo } from '../wareneingangInfos';
import type { Nachweis } from '../wareneingangTypen';

const FLAECHE = {
    schlecht: { rahmen: 'border-red-200 bg-red-50', symbol: 'text-red-600' },
    achtung: { rahmen: 'border-amber-200 bg-amber-50', symbol: 'text-amber-600' },
    gut: { rahmen: 'border-emerald-200 bg-emerald-50', symbol: 'text-emerald-600' },
    neutral: { rahmen: 'border-slate-200 bg-slate-50', symbol: 'text-slate-500' },
};

/** Beantwortet auf einen Blick: Was ist herausgekommen, was ist mit der Rechnung, was ist zu tun. */
export function ErgebnisKopf({ nachweis, onKlaeren }: { nachweis: Nachweis; onKlaeren: () => void }) {
    const { lieferung, kontrolle, dokumente, darfBearbeiten } = nachweis;
    const klaerung = kontrolle?.klaerung;
    const { jetzt } = rechnungsFolge(dokumente);
    const offen = lieferung.stand === 'REKLAMATION_OFFEN';
    // Hier passt alles, aber die Rechnung wartet: Das ist die Nachricht, nicht das gute Ergebnis
    const wartet = !offen && jetzt !== null;
    const { art, symbol: Symbol } = wartet ? { art: 'achtung' as const, symbol: AlertTriangle } : lieferung.stand ? STAENDE[lieferung.stand] : OHNE_STAND;
    const ergebnis = ergebnisSatz(nachweis);
    return (
        <section aria-label="Ergebnis" className={cn('flex flex-wrap items-center justify-between gap-4 rounded-lg border px-5 py-4', FLAECHE[art].rahmen)}>
            <div className="flex min-w-0 flex-1 basis-96 items-start gap-3">
                <Symbol aria-hidden="true" className={cn('mt-0.5 h-6 w-6 shrink-0', FLAECHE[art].symbol)} />
                <div className="min-w-0 space-y-1 text-sm text-slate-700 [overflow-wrap:anywhere]">
                    <p className="text-lg font-semibold leading-7 text-slate-900">{wartet ? jetzt : ergebnis}</p>
                    {offen && jetzt && <p className="font-medium text-slate-900">{jetzt}</p>}
                    {warteGruende(nachweis).map(({ text, andereLieferung, ausweg }) => (
                        <div key={`${andereLieferung}-${text}`}>
                            <p className="font-medium text-slate-900">{text}</p>
                            {ausweg && <p>{ausweg}</p>}
                            {andereLieferung !== null && (
                                <Link to={lieferungPfad(andereLieferung)} className="inline-block rounded py-1 font-medium text-rose-700 underline underline-offset-2 hover:text-rose-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                                    Andere Lieferung ansehen
                                </Link>
                            )}
                        </div>
                    ))}
                    {wartet && <p>{ergebnis}</p>}
                    {kontrolle
                        ? <p>{`Kontrolliert von ${kontrolle.von} am ${formatDatumUhrzeit(kontrolle.am)}`}</p>
                        : <p>{lieferung.stand ? 'Die Werkstatt prüft diese Lieferung am Handy unter „Ware angekommen“.' : 'Die Kontrolle am Handy ist ausgeschaltet.'}</p>}
                    {klaerung && <p>{`Geklärt von ${klaerung.von} am ${formatDatumUhrzeit(klaerung.am)}${klaerung.bemerkung ? `: ${klaerung.bemerkung}` : ''}`}</p>}
                    {kontrolle && !darfBearbeiten && (
                        <p>Dein Benutzer ist keinem Mitarbeiter zugeordnet. Deshalb kannst du hier nichts klären oder berichtigen. Die Zuordnung macht ein Admin oben rechts unter „Benutzer verwalten“.</p>
                    )}
                </div>
            </div>
            {offen && darfBearbeiten && (
                <div className="flex shrink-0 items-center gap-1">
                    <Button type="button" onClick={onKlaeren}>Mangel klären</Button>
                    <MangelKlaerenInfo />
                </div>
            )}
        </section>
    );
}
