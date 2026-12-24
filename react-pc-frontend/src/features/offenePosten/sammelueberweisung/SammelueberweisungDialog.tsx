import { useId, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, FileDown, Loader2, RefreshCw } from 'lucide-react';
import { useOptionalAuth } from '../../../auth/AuthContext';
import { Button } from '../../../components/ui/button';
import { DatePicker } from '../../../components/ui/datepicker';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { WarnHinweis } from '../../../components/pdfDialog/WarnHinweis';
import { Schrittleiste } from '../../../components/ui/schrittleiste';
import { heuteIso } from '../../../lib/datum';
import { formatIban } from '../../../lib/iban';
import { anzahlUndSumme, ausfuehrungsGrenzen, fehlendeHinweis, type SammelVorschau } from './sammelRechnung';
import { SammelErgebnis } from './SammelErgebnis';
import { SammelPostenTabelle } from './SammelPostenTabelle';
import { UeberweisungInfo } from './UeberweisungInfo';
import { useSammelueberweisung } from './useSammelueberweisung';
import { firmaPfad } from '../../firma/firmaThemen';

const SCHRITTE = [
    { id: 'pruefen', titel: 'Beträge prüfen und Datei laden' },
    { id: 'bezahlt', titel: 'Als bezahlt markieren' },
] as const;

/** Wo in der Firma das Fehlende steht: Ist die IBAN da und nur der Name leer, sonst bei der Bankverbindung. */
const auftraggeberLuecke = ({ auftraggeberIban, auftraggeberName }: SammelVorschau): string =>
    firmaPfad('firma', auftraggeberIban && !auftraggeberName ? 'anschrift' : 'bank');

interface Props {
    ids: readonly number[];
    /** Darf Rechnungen genehmigen: nur dann ist mehr als der Rechnungsbetrag erlaubt (mit Warnung). */
    canApprove: boolean;
    onSchliessen: () => void;
    /** Nach „Als bezahlt markieren“: Liste neu laden, Auswahl leeren. */
    onBezahltMarkiert: () => void;
}

/** Dialog „Sammelüberweisung“: Ausführungsdatum, Beträge je Rechnung, Datei laden, danach als bezahlt markieren. */
export function SammelueberweisungDialog({ ids, canApprove, onSchliessen, onBezahltMarkiert }: Props) {
    const id = useId();
    // Die Seite „Firma“ sehen nur Admins; für alle anderen führte der Link ins Leere.
    const istAdmin = useOptionalAuth()?.isAdmin ?? false;
    const [grenzen] = useState(() => ausfuehrungsGrenzen(new Date()));
    const sammel = useSammelueberweisung(ids, heuteIso(), canApprove, () => { onBezahltMarkiert(); onSchliessen(); });
    const { vorschau, pruefung, sperrgrund, export: fertig, arbeitet } = sammel;

    const schliessen = (auf: boolean) => { if (!auf && !arbeitet) onSchliessen(); };
    const fehlend = vorschau ? fehlendeHinweis(ids, vorschau.posten) : null;
    const gesperrtAnzahl = vorschau ? vorschau.posten.length - pruefung.anzahl : 0;

    return (
        <Dialog open onOpenChange={schliessen} aria-labelledby={`${id}-titel`} className="w-full max-w-5xl">
            <DialogContent>
                <DialogHeader className="gap-2 pr-10">
                    <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2">
                        <div className="flex items-center gap-1">
                            <DialogTitle id={`${id}-titel`}>Sammelüberweisung</DialogTitle>
                            <UeberweisungInfo />
                        </div>
                        <Schrittleiste kompakt schritte={SCHRITTE} aktiv={fertig ? 'bezahlt' : 'pruefen'} beschriftung="Schritte der Sammelüberweisung" />
                    </div>
                </DialogHeader>

                {fertig ? (
                    <SammelErgebnis stand={fertig} onNochmal={sammel.nochmalHerunterladen} />
                ) : (
                    <div className="flex min-h-0 flex-1 flex-col gap-4">
                        <div className="flex flex-wrap items-end justify-between gap-4">
                            <div className="w-56 space-y-1.5">
                                <label htmlFor={`${id}-datum`} className="block text-sm font-medium text-slate-700">Ausführungsdatum</label>
                                <DatePicker id={`${id}-datum`} aria-label="Ausführungsdatum" value={sammel.datum}
                                    onChange={wert => { if (wert) sammel.setzeDatum(wert); }} min={grenzen.min} max={grenzen.max} />
                            </div>
                            {vorschau?.auftraggeberName && !vorschau.auftraggeberFehler && (
                                <p className="text-right text-sm text-slate-500">
                                    Von: <span className="font-medium text-slate-700">{vorschau.auftraggeberName}</span>
                                    {vorschau.auftraggeberIban && <span className="ml-2 font-mono tabular-nums">{formatIban(vorschau.auftraggeberIban)}</span>}
                                </p>
                            )}
                        </div>
                        {vorschau?.auftraggeberFehler && (
                            <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
                                <AlertCircle aria-hidden className="h-5 w-5 shrink-0" />
                                <span className="flex-1">{vorschau.auftraggeberFehler} Ohne sie kann die Bank die Datei nicht annehmen.{!istAdmin && ' Ein Admin kann das unter „Firma“ eintragen.'}</span>
                                {istAdmin && <Link to={auftraggeberLuecke(vorschau)} className="font-semibold text-red-800 underline underline-offset-2 hover:text-red-900">Firmendaten öffnen</Link>}
                            </div>
                        )}
                        {fehlend && <WarnHinweis text={fehlend} ansage />}
                        {/* Sind alle Rechnungen weg, steht nur der Hinweis da, keine leere Tabelle. */}
                        {vorschau?.posten.length !== 0 && <div className="-m-1 min-h-0 flex-1 overflow-y-auto p-1">
                            <div className="overflow-hidden rounded-lg border border-slate-200">
                                {vorschau ? (
                                    <SammelPostenTabelle posten={vorschau.posten} entwuerfe={sammel.entwuerfe} fehler={pruefung.fehler}
                                        veraltet={sammel.veraltet} onBetrag={sammel.setzeBetrag} />
                                ) : sammel.fehler ? (
                                    <div className="flex flex-wrap items-center gap-3 px-4 py-6 text-sm text-red-800">
                                        <AlertCircle aria-hidden className="h-5 w-5 shrink-0" />
                                        <span className="flex-1">{sammel.fehler}</span>
                                        <Button variant="outline" size="sm" onClick={sammel.neuLaden}>
                                            <RefreshCw aria-hidden className="mr-2 h-4 w-4" />
                                            Neu laden
                                        </Button>
                                    </div>
                                ) : (
                                    <PlatzhalterZeilen anzahl={Math.min(ids.length, 5)} />
                                )}
                            </div>
                        </div>}
                    </div>
                )}

                <DialogFooter className="items-center gap-2">
                    {fertig ? (
                        <>
                            <Button variant="outline" disabled={arbeitet !== null} onClick={() => schliessen(false)}>Später</Button>
                            <Button disabled={arbeitet !== null} onClick={() => void sammel.alsBezahltMarkieren()}>
                                {arbeitet === 'bezahlt' && <Loader2 aria-hidden className="mr-2 h-4 w-4 motion-safe:animate-spin" />}
                                {arbeitet === 'bezahlt' ? 'Wird markiert …' : 'Als bezahlt markieren'}
                            </Button>
                        </>
                    ) : (
                        <>
                            <div className="mr-auto min-w-0 text-sm">
                                <p className="font-semibold text-slate-900 tabular-nums">{anzahlUndSumme(pruefung.anzahl, pruefung.summe)}</p>
                                {gesperrtAnzahl > 0 && (
                                    <p className="text-slate-500">{gesperrtAnzahl === 1 ? '1 Rechnung bleibt draußen.' : `${gesperrtAnzahl} Rechnungen bleiben draußen.`}</p>
                                )}
                                {sperrgrund && <p id={`${id}-grund`} className="text-slate-600">{sperrgrund}</p>}
                            </div>
                            <Button variant="outline" disabled={arbeitet !== null} onClick={() => schliessen(false)}>Abbrechen</Button>
                            <Button disabled={Boolean(sperrgrund) || arbeitet !== null} title={sperrgrund ?? undefined}
                                aria-describedby={sperrgrund ? `${id}-grund` : undefined} onClick={() => void sammel.herunterladen()}>
                                {arbeitet === 'datei'
                                    ? <Loader2 aria-hidden className="mr-2 h-4 w-4 motion-safe:animate-spin" />
                                    : <FileDown aria-hidden className="mr-2 h-4 w-4" />}
                                {arbeitet === 'datei' ? 'Datei wird erstellt …' : 'Datei herunterladen'}
                            </Button>
                        </>
                    )}
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}

function PlatzhalterZeilen({ anzahl }: { anzahl: number }) {
    return (
        <div aria-label="Übersicht wird geladen" role="status" className="divide-y divide-slate-100">
            {Array.from({ length: Math.max(anzahl, 1) }, (_, i) => (
                <div key={i} className="flex items-center gap-4 px-3 py-4">
                    <div className="h-4 w-40 rounded bg-slate-100 motion-safe:animate-pulse" />
                    <div className="h-4 w-52 rounded bg-slate-100 motion-safe:animate-pulse" />
                    <div className="h-4 flex-1 rounded bg-slate-100 motion-safe:animate-pulse" />
                    <div className="h-9 w-40 rounded bg-slate-100 motion-safe:animate-pulse" />
                </div>
            ))}
        </div>
    );
}
