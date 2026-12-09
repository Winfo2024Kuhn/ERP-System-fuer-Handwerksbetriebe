import { useId, useMemo, useRef, useState } from 'react';
import { BookmarkPlus, FolderCheck, Loader2, TriangleAlert } from 'lucide-react';
import { Button } from '../../ui/button';
import { Input } from '../../ui/input';
import { Label } from '../../ui/label';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../ui/dialog';
import { useToast } from '../../ui/toast';
import { apiJson, fehlerText } from '../../../lib/apiFehler';
import { htmlZuEinzeiler } from '../../../lib/htmlSanitizer';
import { cn } from '../../../lib/utils';
import { KategorieTreeNode } from '../Modals';
import { formatCurrency } from '../helpers';
import { MAX_EINHEIT_LAENGE, bereinigeEinheit, einheitPruefen } from '../../../lib/einheiten';
import type { DocBlock, LeistungApiDto } from '../types';
import { StammdatenSpeicherWahl, type StammdatenModus } from './StammdatenSpeicherWahl';
import { ORDNER_LADEFEHLER, useLeistungOrdnerWahl } from './useLeistungOrdnerWahl';

/** Gleiche Grenze wie im Backend (Spalte `bezeichnung`, 255 Zeichen). */
export const MAX_NAME_LAENGE = 255;
const ALLGEMEINER_FEHLER = 'Die Leistung konnte nicht gespeichert werden.';
const HINWEIS_UNTERSTE_EBENE = 'Bitte wählen Sie einen Ordner der untersten Ebene.';

export interface GewaehlterOrdner {
    id: number;
    /** Lesbarer Pfad, z. B. „Geländer › Edelstahl“. */
    pfad: string;
}

/** Was gespeichert wurde: die Ursprungs-Leistung geändert oder eine neue in `ordner` angelegt. */
export type LeistungGespeichert = { modus: 'aendern' } | { modus: 'neu'; ordner: GewaehlterOrdner };

export interface LeistungStammdatenDialogProps {
    /** Die geaenderte Leistungsposition aus dem Dokument. */
    block: DocBlock;
    /** Die gespeicherte Leistung, aus der die Position eingefuegt wurde. */
    ursprungsLeistung: LeistungApiDto;
    onGespeichert: (leistung: LeistungApiDto, art: LeistungGespeichert) => void;
    onClose: () => void;
}

/**
 * „In Stammdaten speichern“ für eine geänderte Leistungsposition: entweder die
 * Ursprungs-Leistung überschreiben (Ordner bleibt) oder eine zusätzliche Leistung
 * in einem Ordner der untersten Ebene anlegen. Vorbelegt ist „ändern“.
 */
export function LeistungStammdatenDialog({ block, ursprungsLeistung, onGespeichert, onClose }: LeistungStammdatenDialogProps) {
    const toast = useToast();
    const titelId = useId();
    const nameId = useId();

    const [modus, setModus] = useState<StammdatenModus>('aendern');
    const [name, setName] = useState(block.title ?? '');
    const [speichert, setSpeichert] = useState(false);
    const [fehler, setFehler] = useState<string | null>(null);
    // Doppelklick-Schutz unabhaengig vom naechsten Render.
    const laeuftRef = useRef(false);

    const istNeu = modus === 'neu';
    const ordner = useLeistungOrdnerWahl(ursprungsLeistung.folderId ?? block.kategorieId ?? null, istNeu);
    const ordnerOk = !istNeu || ordner.ordnerOk;
    const nameBereinigt = name.trim();
    const nameOk = nameBereinigt.length > 0 && nameBereinigt.length <= MAX_NAME_LAENGE;
    // Die Einheit der Position geht unverändert mit. Ist sie für die Leistung zu lang,
    // wird nicht still gekürzt („Quadratmeter Wandfl“), sondern der Grund genannt.
    const einheit = bereinigeEinheit(block.unit) || 'Stk';
    const einheitHinweis = einheitPruefen(einheit)
        ? `Die Einheit „${einheit}“ ist länger als ${MAX_EINHEIT_LAENGE} Zeichen. Bitte kürzen Sie sie in der Position.`
        : null;
    const kannSpeichern = nameOk && ordnerOk && !einheitHinweis && !speichert;
    const sperrGrund = !nameOk
        ? 'Bitte geben Sie der Leistung einen Namen.'
        : einheitHinweis ?? (!ordnerOk ? HINWEIS_UNTERSTE_EBENE : undefined);

    const textVorschau = useMemo(() => htmlZuEinzeiler(block.description), [block.description]);

    const speichern = async () => {
        if (!kannSpeichern || laeuftRef.current) return;
        const zielOrdner = istNeu ? ordner.gewaehlteId : ursprungsLeistung.folderId ?? null;
        if (istNeu && zielOrdner == null) return;
        laeuftRef.current = true;
        setSpeichert(true);
        setFehler(null);
        try {
            const url = istNeu ? '/api/leistungen' : `/api/leistungen/${encodeURIComponent(String(ursprungsLeistung.id))}`;
            const gespeichert = await apiJson<LeistungApiDto>(url, {
                method: istNeu ? 'POST' : 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    name: nameBereinigt,
                    description: htmlZuEinzeiler(block.description) ? block.description ?? null : null,
                    price: typeof block.price === 'number' && Number.isFinite(block.price) ? block.price : null,
                    unit: einheit,
                    folderId: zielOrdner,
                }),
            }, ALLGEMEINER_FEHLER);
            onGespeichert(gespeichert, istNeu && zielOrdner != null
                ? { modus: 'neu', ordner: { id: zielOrdner, pfad: ordner.pfadVon(zielOrdner) } }
                : { modus: 'aendern' });
        } catch (err) {
            const meldung = fehlerText(err, ALLGEMEINER_FEHLER);
            setFehler(meldung);
            toast.error(meldung);
        } finally {
            laeuftRef.current = false;
            setSpeichert(false);
        }
    };

    return (
        <Dialog
            open
            onOpenChange={(offen) => { if (!offen && !laeuftRef.current) onClose(); }}
            className="w-full max-w-2xl"
            aria-labelledby={titelId}
        >
            <DialogContent>
                <DialogHeader className="pr-8">
                    <div className="flex items-center gap-2.5">
                        <div className="p-2 bg-rose-50 rounded-xl flex-shrink-0">
                            <BookmarkPlus className="w-4 h-4 text-rose-600" aria-hidden="true" />
                        </div>
                        <DialogTitle id={titelId} className="text-base font-bold text-slate-900">
                            In Stammdaten speichern
                        </DialogTitle>
                    </div>
                    <DialogDescription>
                        Die Position weicht von der gespeicherten Leistung „{ursprungsLeistung.name}“ ab.
                    </DialogDescription>
                </DialogHeader>

                <div className="flex flex-col gap-4 min-h-0 overflow-y-auto -m-1 p-1">
                    <StammdatenSpeicherWahl
                        art="leistung"
                        modus={modus}
                        onModus={(neu) => { setModus(neu); setFehler(null); }}
                        gesperrt={speichert}
                    />

                    <div>
                        <Label htmlFor={nameId} className="font-medium">
                            Name der Leistung <span className="text-rose-600" aria-hidden="true">*</span>
                        </Label>
                        <Input
                            id={nameId}
                            value={name}
                            onChange={(e) => { setName(e.target.value); setFehler(null); }}
                            onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); void speichern(); } }}
                            maxLength={MAX_NAME_LAENGE}
                            required
                            aria-invalid={!nameOk}
                            placeholder="z. B. Geländer montieren"
                            autoFocus
                            className="rounded-lg"
                        />
                        {!nameBereinigt && (
                            <p className="mt-1 text-xs text-amber-700">Bitte geben Sie der Leistung einen Namen.</p>
                        )}
                    </div>

                    <div className="rounded-lg border border-slate-100 bg-slate-50 px-3 py-2 text-xs text-slate-600 space-y-0.5">
                        <p>
                            <span className="font-semibold text-slate-500">Preis: </span>
                            <span className="tabular-nums text-slate-800">{formatCurrency(block.price ?? 0)} €</span>
                            <span> je {einheit}</span>
                        </p>
                        <p className="truncate" title={textVorschau || undefined} data-kuerzung-erlaubt="true">
                            <span className="font-semibold text-slate-500">Text: </span>
                            {textVorschau || <span className="italic text-slate-400">kein Text</span>}
                        </p>
                    </div>

                    {einheitHinweis && (
                        <p className="flex items-start gap-1.5 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800">
                            <TriangleAlert className="w-3.5 h-3.5 mt-0.5 flex-shrink-0" aria-hidden="true" />
                            {einheitHinweis}
                        </p>
                    )}

                    {istNeu ? (
                        <div className="min-h-0">
                            <p className="text-sm font-medium text-slate-800 mb-1.5">Ordner</p>
                            <div
                                className="max-h-72 overflow-y-auto rounded-xl border border-slate-200 bg-white p-2 space-y-1"
                                aria-label="Ordner wählen"
                                role="group"
                            >
                                {ordner.ladeWurzeln ? (
                                    <div className="flex items-center gap-2 px-2 py-3 text-xs text-slate-500">
                                        <Loader2 className="w-3.5 h-3.5 motion-safe:animate-spin" aria-hidden="true" /> Ordner werden geladen…
                                    </div>
                                ) : ordner.ladeFehler ? (
                                    <p className="flex items-center gap-1.5 px-2 py-3 text-xs text-red-700">
                                        <TriangleAlert className="w-3.5 h-3.5 flex-shrink-0" aria-hidden="true" /> {ORDNER_LADEFEHLER}
                                    </p>
                                ) : ordner.wurzeln.length === 0 ? (
                                    <p className="px-2 py-3 text-xs text-slate-500">Keine Ordner vorhanden.</p>
                                ) : ordner.wurzeln.map(wurzel => (
                                    <KategorieTreeNode
                                        key={wurzel.id}
                                        node={wurzel}
                                        selectedId={ordner.gewaehlteId}
                                        onSelect={(id) => { ordner.waehle(id); setFehler(null); }}
                                        onChildrenLoaded={ordner.merkeKnoten}
                                        aufgeklappteIds={ordner.aufgeklappteIds}
                                        nurBlaetterWaehlbar
                                    />
                                ))}
                            </div>
                        </div>
                    ) : (
                        <p className="flex items-center gap-1.5 text-xs text-slate-600">
                            <FolderCheck className="w-3.5 h-3.5 text-slate-500 flex-shrink-0" aria-hidden="true" />
                            <span>Bleibt im Ordner: <span className="font-semibold text-slate-900">{ursprungsLeistung.kategoriePfad || 'ohne Ordner'}</span></span>
                        </p>
                    )}

                    {fehler && (
                        <p role="alert" className="flex items-start gap-1.5 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700">
                            <TriangleAlert className="w-3.5 h-3.5 mt-0.5 flex-shrink-0" aria-hidden="true" />
                            {fehler}
                        </p>
                    )}
                </div>

                <DialogFooter className="items-center gap-2 sm:space-x-0 border-t border-slate-100 pt-4">
                    {istNeu && (
                        <p
                            className={cn('flex items-center gap-1.5 text-xs min-w-0 sm:mr-auto', ordner.ordnerOk ? 'text-slate-600' : 'text-amber-700')}
                            data-testid="speicherziel"
                        >
                            {ordner.ordnerOk && ordner.gewaehlteId != null ? (
                                <>
                                    <FolderCheck className="w-3.5 h-3.5 text-rose-600 flex-shrink-0" aria-hidden="true" />
                                    <span className="truncate" title={ordner.pfadVon(ordner.gewaehlteId)} data-kuerzung-erlaubt="true">
                                        Wird gespeichert in: <span className="font-semibold text-slate-900">{ordner.pfadVon(ordner.gewaehlteId)}</span>
                                    </span>
                                </>
                            ) : HINWEIS_UNTERSTE_EBENE}
                        </p>
                    )}
                    <Button type="button" variant="outline" size="sm" onClick={onClose} disabled={speichert}>
                        Abbrechen
                    </Button>
                    <span title={sperrGrund}>
                        <Button type="button" size="sm" onClick={() => void speichern()} disabled={!kannSpeichern}>
                            {speichert
                                ? <Loader2 className="w-4 h-4 motion-safe:animate-spin" aria-hidden="true" />
                                : <BookmarkPlus className="w-4 h-4" aria-hidden="true" />}
                            {speichert ? 'Wird gespeichert…' : 'Speichern'}
                        </Button>
                    </span>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
