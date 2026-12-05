import { useId, useRef } from 'react';
import { FileText, Loader2, Upload, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { DecimalInput } from '../../components/ui/decimal-input';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { useAktiveMitarbeiter } from './aktiveMitarbeiter';
import { jahrOptionenNachtrag, monatOptionenNachtrag, type MonatJahr } from './lohnNachtragen';
import { useLohnNachtragen, type LohnNachtragen } from './useLohnNachtragen';

interface Props {
    /** Fester Mitarbeiter; ohne Angabe wählt man aus den aktiven Mitarbeitern. */
    mitarbeiter?: { id: number; name: string };
    /** Vorbelegung von Monat und Jahr. */
    vorgabe: MonatJahr;
    /** Monat und Jahr fest (aus der Liste der fehlenden Abrechnungen geöffnet). */
    zeitraumFest?: boolean;
    /** Nur das vorgegebene Jahr, Monat frei. */
    jahrFest?: boolean;
    heute?: Date;
    onGespeichert: () => void;
    onSchliessen: () => void;
}

const SPEICHERN_GESPERRT = 'Bitte Mitarbeiter, Monat und Bruttolohn eintragen.';

/** „Lohnabrechnung nachtragen“: Bruttolohn von Hand, PDF optional. Genutzt am Mitarbeiter und in der Erfolgsanalyse. */
export function LohnabrechnungNachtragenDialog({ mitarbeiter, vorgabe, zeitraumFest, jahrFest, heute = new Date(), onGespeichert, onSchliessen }: Props) {
    const id = useId();
    const n = useLohnNachtragen({ mitarbeiter, vorgabe, heute, onGespeichert, onSchliessen });

    return (
        <Dialog open onOpenChange={offen => { if (!offen && !n.sendet) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-lg">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`}>Lohnabrechnung nachtragen</DialogTitle>
                    <DialogDescription>Den Bruttolohn von der Lohnabrechnung abschreiben. Die PDF können Sie dazulegen.</DialogDescription>
                </DialogHeader>
                <div className="space-y-4">
                    <div>
                        <Label htmlFor={`${id}-mitarbeiter`}>Mitarbeiter</Label>
                        {mitarbeiter
                            ? <Select id={`${id}-mitarbeiter`} aria-label="Mitarbeiter" disabled value={String(mitarbeiter.id)}
                                options={[{ value: String(mitarbeiter.id), label: mitarbeiter.name }]} onChange={() => {}} />
                            : <MitarbeiterAuswahl id={`${id}-mitarbeiter`} wert={n.felder.mitarbeiterId} onWahl={n.waehleMitarbeiter} />}
                    </div>
                    <div className="grid grid-cols-2 gap-3">
                        <div>
                            <Label htmlFor={`${id}-monat`}>Monat</Label>
                            <Select id={`${id}-monat`} aria-label="Monat" placeholder="Monat wählen" disabled={zeitraumFest}
                                options={monatOptionenNachtrag(Number(n.felder.jahr), heute)} value={n.felder.monat} onChange={n.waehleMonat} />
                        </div>
                        <div>
                            <Label htmlFor={`${id}-jahr`}>Jahr</Label>
                            <Select id={`${id}-jahr`} aria-label="Jahr" disabled={zeitraumFest || jahrFest}
                                options={jahrOptionenNachtrag(heute)} value={n.felder.jahr} onChange={n.waehleJahr} />
                        </div>
                    </div>
                    <div>
                        <div className="flex items-center gap-1">
                            <Label htmlFor={`${id}-brutto`} className="mb-0">Bruttolohn in €</Label>
                            <HintergrundInfo
                                titel="Bruttolohn"
                                hintergrund="Der Bruttolohn steht auf der Lohnabrechnung als Gesamtbrutto. Arbeitgeberanteil zur Sozialversicherung und Berufsgenossenschaft rechnet das Programm nach den hinterlegten Sätzen selbst dazu."
                                wirkung="Der Lohn zählt ab sofort in der Erfolgsanalyse und im Stundensatz-Rechner mit."
                            />
                        </div>
                        <DecimalInput id={`${id}-brutto`} value={n.felder.bruttolohn} onChange={n.setzeBruttolohn}
                            placeholder="z. B. 2.879,80" error={n.bruttoFehler ?? undefined} className="mt-1.5" />
                    </div>
                    <PdfFeld nachtrag={n} />
                </div>
                <DialogFooter className="gap-2">
                    <Button variant="outline" onClick={onSchliessen} disabled={n.sendet}>Abbrechen</Button>
                    <Button onClick={n.speichern} disabled={!n.vollstaendig || n.sendet} title={n.vollstaendig ? undefined : SPEICHERN_GESPERRT}>
                        {n.sendet && <Loader2 aria-hidden className="h-4 w-4 motion-safe:animate-spin" />}
                        Lohnabrechnung speichern
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}

function MitarbeiterAuswahl({ id, wert, onWahl }: { id: string; wert: string; onWahl: (id: string, name: string) => void }) {
    const { mitarbeiter, laedt } = useAktiveMitarbeiter();
    return (
        <Select id={id} aria-label="Mitarbeiter" disabled={laedt} value={wert}
            placeholder={laedt ? 'Mitarbeiter werden geladen …' : 'Mitarbeiter wählen'}
            options={mitarbeiter.map(m => ({ value: String(m.id), label: m.name }))}
            onChange={neu => onWahl(neu, mitarbeiter.find(m => String(m.id) === neu)?.name ?? '')} />
    );
}

function PdfFeld({ nachtrag: n }: { nachtrag: LohnNachtragen }) {
    const eingabe = useRef<HTMLInputElement>(null);
    return (
        <div>
            <p className="mb-1.5 text-sm text-slate-800">PDF der Abrechnung <span className="text-slate-500">(freiwillig)</span></p>
            <input ref={eingabe} type="file" accept="application/pdf,.pdf" className="sr-only" tabIndex={-1}
                aria-label="PDF der Lohnabrechnung auswählen"
                onChange={e => { n.waehleDatei(e.target.files?.[0] ?? null); e.target.value = ''; }} />
            {n.datei ? (
                <div className="flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-800">
                    <FileText aria-hidden className="h-4 w-4 shrink-0 text-slate-500" />
                    <span className="min-w-0 flex-1 break-all">{n.datei.name}</span>
                    <Button variant="ghost" size="sm" aria-label="PDF entfernen" title="PDF entfernen" disabled={n.sendet} onClick={() => n.waehleDatei(null)}>
                        <X aria-hidden className="h-4 w-4" />
                    </Button>
                </div>
            ) : (
                <Button variant="outline" size="sm" disabled={n.sendet} onClick={() => eingabe.current?.click()}>
                    <Upload aria-hidden className="h-4 w-4" />
                    PDF auswählen
                </Button>
            )}
            {n.dateiFehler && <p role="alert" className="mt-1 text-sm text-rose-700">{n.dateiFehler}</p>}
        </div>
    );
}
