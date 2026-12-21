import { useId, useState } from 'react';
import { FileWarning, Plus } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { formatEur } from '../../lib/dezimalZahl';
import { BwaKopf } from './BwaKopf';
import { BwaZeileDialog } from './BwaZeileDialog';
import { BwaZeilenTabelle } from './BwaZeilenTabelle';
import { bwaLoeschenText, bwaTitel } from './bwaFormat';
import { useBwaDetail } from './useBwaDetail';
import type { BwaPosition } from './bwaTypen';

interface BwaZeilenDialogProps {
    /** Offen, solange eine Id gesetzt ist. */
    bwaId: number | null;
    /** `geaendert` = es wurde etwas gespeichert, der Aufrufer sollte neu laden. */
    onSchliessen: (geaendert: boolean) => void;
}

/** Zeilen einer BWA ansehen und ändern (Firma → Steuerberater und Stundensatz-Rechner). */
export function BwaZeilenDialog({ bwaId, onSchliessen }: BwaZeilenDialogProps) {
    const id = useId();
    const detail = useBwaDetail(bwaId);
    const bestaetige = useConfirm();
    // undefined = Formular zu, null = neue Zeile.
    const [formular, setFormular] = useState<BwaPosition | null | undefined>(undefined);
    const { bwa, speichert } = detail;

    const schliessen = () => { if (!speichert) onSchliessen(detail.istGeaendert()); };
    const loeschen = async (p: BwaPosition) => {
        const name = [p.kontonummer, p.bezeichnung].filter(Boolean).join(' ');
        const ok = await bestaetige({
            title: 'Zeile löschen',
            message: `„${name}“ wird gelöscht.${p.quelle !== 'HAND' ? ' Beim nächsten „Neu lesen“ kommt sie wieder.' : ''}`,
            confirmLabel: 'Zeile löschen',
            variant: 'danger',
        });
        if (ok) await detail.loescheZeile(p);
    };
    const loescheBwa = async () => {
        if (!bwa) return;
        const ok = await bestaetige({
            title: 'BWA löschen?',
            message: bwaLoeschenText(bwa),
            confirmLabel: 'BWA löschen',
            variant: 'danger',
        });
        if (ok && await detail.loescheGanz()) onSchliessen(true);
    };

    return (
        <Dialog open={bwaId !== null} onOpenChange={offen => { if (!offen) schliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-6xl">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`}>{bwa ? bwaTitel(bwa) : 'BWA'}</DialogTitle>
                </DialogHeader>
                {!bwa ? (
                    detail.fehler
                        ? <p className="text-sm text-slate-700">{detail.fehler}</p>
                        : <div aria-label="BWA wird geladen" className="h-48 rounded-lg bg-slate-100 motion-safe:animate-pulse" />
                ) : (
                    <div className="flex min-h-0 flex-1 flex-col gap-4 overflow-y-auto pr-1">
                        <BwaKopf bwa={bwa} speichert={speichert} onAendern={teil => void detail.aendereKopf(teil)} onNeuLesen={() => void detail.neuLesen()} onLoeschen={() => void loescheBwa()} />
                        <div className="flex flex-wrap items-center justify-between gap-2">
                            <p className="text-sm text-slate-600">
                                <span className="tabular-nums">{bwa.anzahlZeilen}</span> Kostenzeilen · Summe <span className="font-semibold tabular-nums text-slate-900">{formatEur(bwa.summeKosten)}</span>
                            </p>
                            <Button variant="outline" size="sm" onClick={() => setFormular(null)} disabled={speichert}>
                                <Plus aria-hidden="true" className="h-4 w-4" />
                                Zeile hinzufügen
                            </Button>
                        </div>
                        {bwa.positionen.length === 0 ? (
                            <LeerZustand nichtGelesen={bwa.leseStatus === 'NICHT_GELESEN'} />
                        ) : (
                            <BwaZeilenTabelle
                                positionen={bwa.positionen}
                                speichert={speichert}
                                onGruppe={(p, kostengruppe) => void detail.speichereZeile(p.id, {
                                    kontonummer: p.kontonummer, bezeichnung: p.bezeichnung, betragMonat: p.betragMonat,
                                    betragKumuliert: p.betragKumuliert, kostengruppe,
                                })}
                                onAendern={p => setFormular(p)}
                                onLoeschen={p => void loeschen(p)}
                            />
                        )}
                    </div>
                )}
                <DialogFooter>
                    <Button onClick={schliessen} disabled={speichert}>Schließen</Button>
                </DialogFooter>
            </DialogContent>
            {formular !== undefined && (
                <BwaZeileDialog
                    position={formular}
                    onSpeichern={anfrage => detail.speichereZeile(formular?.id ?? null, anfrage)}
                    onSchliessen={() => setFormular(undefined)}
                />
            )}
        </Dialog>
    );
}

function LeerZustand({ nichtGelesen }: { nichtGelesen: boolean }) {
    return (
        <div className="flex items-center gap-3 rounded-lg border border-dashed border-slate-300 bg-slate-50 p-6 text-sm text-slate-700">
            <FileWarning aria-hidden="true" className="h-5 w-5 shrink-0 text-slate-500" />
            {nichtGelesen
                ? 'Diese Datei konnte nicht gelesen werden. Bitte die Kostenzeilen von Hand eintragen.'
                : 'Noch keine Kostenzeilen. Mit „Zeile hinzufügen“ trägst du die Konten aus der BWA ein.'}
        </div>
    );
}
