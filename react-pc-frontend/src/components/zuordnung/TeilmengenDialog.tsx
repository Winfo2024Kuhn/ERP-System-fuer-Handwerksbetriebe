import { useId, useState } from 'react';
import { Check, Plus, Trash2 } from 'lucide-react';
import { Button } from '../ui/button';
import { DecimalInput } from '../ui/decimal-input';
import { Dialog, DialogContent, DialogDescription, DialogEbene, DialogFooter, DialogHeader, DialogTitle } from '../ui/dialog';
import { HintergrundInfo } from '../ui/info-button';
import { Select } from '../ui/select-custom';
import { useVerwerfenFrage } from '../../hooks/useVerwerfenFrage';
import { formatDecimalInput } from '../../lib/numberInput';
import { formatMenge, type DokumentPosition, type ZielSchluessel } from './positionen';
import { aufteilungSperrgrund, mengeInTausendsteln, restText, tausendstelAlsZahl, type TeilMenge, type TeilMengeEntwurf } from './teilmengen';

/** Der Zuordnungsdialog liegt mit z-50 fest über der Seite, dieser Dialog muss darüber liegen. */
const UEBER_ZUORDNUNG_Z_INDEX = 50;

export function MengenAufteilenInfo({ className }: { className?: string }) {
    return (
        <HintergrundInfo
            className={className}
            titel="Auf mehrere aufteilen"
            hintergrund="Der Preis der Position wird nach Menge auf die Ziele verteilt."
            wirkung="Jedes Projekt bekommt nur die Kosten für seine Menge, zusammen ergibt es genau den Rechnungsbetrag. Das Zeugnis erscheint bei allen beteiligten Projekten."
        />
    );
}

/** Eigene Nummer je Zeile, damit beim Entfernen Eingaben und Fokus bei ihrer Zeile bleiben. */
type DialogZeile = TeilMengeEntwurf & { nr: number };

const LEER: TeilMengeEntwurf = { ziel: '', menge: '' };
const alsText = (zeilen: DialogZeile[]) => JSON.stringify(zeilen.map(({ ziel, menge }) => [ziel, menge]));

interface TeilmengenDialogProps {
    position: DokumentPosition;
    zielOptionen: { value: ZielSchluessel; label: string; gruppe?: string }[];
    /** Bisherige Aufteilung; `null` = noch keine. */
    teile: TeilMenge[] | null;
    /** Bisheriges Ziel der ganzen Position, steht in der ersten Zeile schon drin. */
    erstesZiel: ZielSchluessel;
    onUebernehmen: (teile: TeilMenge[]) => void;
    /** Hebt die Aufteilung auf, die Position ist wieder offen. */
    onEntfernen: () => void;
    onAbbrechen: () => void;
}

/** Verteilt eine Rechnungsposition nach Menge auf mehrere Projekte und Kostenstellen. Gespeichert wird erst im Zuordnungsdialog. */
export function TeilmengenDialog({ position, zielOptionen, teile, erstesZiel, onUebernehmen, onEntfernen, onAbbrechen }: TeilmengenDialogProps) {
    const id = useId();
    const frage = useVerwerfenFrage();
    const [anfang] = useState<DialogZeile[]>(() => (teile?.map(t => ({ ziel: t.ziel, menge: formatDecimalInput(t.menge) }))
        ?? [{ ...LEER, ziel: erstesZiel }, LEER]).map((z, nr) => ({ ...z, nr })));
    const [zeilen, setZeilen] = useState(anfang);
    const menge = Math.abs(position.menge ?? 0);
    const einheit = position.mengeneinheit;
    const grund = aufteilungSperrgrund(menge, einheit, zeilen);
    const gewaehlt = new Set(zeilen.map(z => z.ziel));

    const aendere = (nr: number, felder: Partial<TeilMengeEntwurf>) => setZeilen(alt => alt.map(z => (z.nr === nr ? { ...z, ...felder } : z)));
    const schliesse = async () => {
        if (alsText(zeilen) === alsText(anfang) || await frage()) onAbbrechen();
    };
    const uebernehmen = () => {
        if (!grund) onUebernehmen(zeilen.map(z => ({ ziel: z.ziel, menge: tausendstelAlsZahl(mengeInTausendsteln(z.menge) ?? 0) })));
    };

    return (
        <DialogEbene ueberZIndex={UEBER_ZUORDNUNG_Z_INDEX}>
            <Dialog open onOpenChange={offen => { if (!offen) void schliesse(); }} className="w-full max-w-2xl" aria-labelledby={`${id}-titel`}>
                <DialogContent>
                    <DialogHeader className="pr-8">
                        <div className="flex items-center gap-1.5">
                            <DialogTitle id={`${id}-titel`} className="text-slate-900">Auf mehrere aufteilen</DialogTitle>
                            <MengenAufteilenInfo />
                        </div>
                        <DialogDescription>
                            {position.bezeichnung || `Position ${position.positionNr}`} · {formatMenge(menge)}{einheit ? ` ${einheit}` : ''}
                        </DialogDescription>
                    </DialogHeader>

                    {/* -m-1 p-1: Fokus-Ringe am Scrollrand nicht abschneiden */}
                    <ul className="-m-1 min-h-0 space-y-2 overflow-y-auto p-1">
                        {zeilen.map((zeile, index) => (
                            <li key={zeile.nr} className="grid grid-cols-[minmax(0,1fr)_7rem_3rem_2.25rem] items-center gap-2">
                                <Select
                                    options={zielOptionen.filter(o => o.value === zeile.ziel || !gewaehlt.has(o.value))}
                                    value={zeile.ziel}
                                    onChange={ziel => aendere(zeile.nr, { ziel })}
                                    placeholder="Projekt oder Kostenstelle …"
                                    aria-label={`Ziel ${index + 1}`}
                                />
                                <DecimalInput
                                    value={zeile.menge}
                                    onChange={wert => aendere(zeile.nr, { menge: wert })}
                                    aria-label={`Menge für Ziel ${index + 1}`}
                                    placeholder="z. B. 2,5"
                                    className="text-right tabular-nums"
                                />
                                <span className="text-sm text-slate-600">{einheit}</span>
                                <span title={zeilen.length <= 2 ? 'Zum Aufteilen braucht es mindestens zwei Ziele.' : 'Ziel entfernen'}>
                                    <button
                                        type="button"
                                        onClick={() => setZeilen(alt => alt.filter(z => z.nr !== zeile.nr))}
                                        disabled={zeilen.length <= 2}
                                        aria-label={`Ziel ${index + 1} entfernen`}
                                        className="rounded-lg p-2 text-slate-500 transition-colors hover:bg-rose-50 hover:text-rose-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:opacity-40"
                                    >
                                        <Trash2 className="h-4 w-4" aria-hidden="true" />
                                    </button>
                                </span>
                            </li>
                        ))}
                    </ul>

                    <div className="flex items-center justify-between gap-3">
                        <Button
                            type="button" variant="outline" size="sm"
                            onClick={() => setZeilen(alt => [...alt, { ...LEER, nr: Math.max(...alt.map(z => z.nr)) + 1 }])}
                            disabled={zeilen.length >= zielOptionen.length}
                            title={zeilen.length >= zielOptionen.length ? 'Alle Projekte und Kostenstellen dieser Rechnung sind schon dabei.' : undefined}
                        >
                            <Plus className="h-4 w-4" aria-hidden="true" />
                            Ziel hinzufügen
                        </Button>
                        <p aria-live="polite" className="text-sm font-medium tabular-nums text-slate-700">{restText(menge, einheit, zeilen.map(z => z.menge))}</p>
                    </div>
                    {/* Feste Höhe, damit der Dialog beim Tippen nicht springt */}
                    <p id={`${id}-grund`} className="min-h-5 text-sm text-slate-600">{grund}</p>

                    <DialogFooter className="gap-2">
                        {teile && <Button type="button" variant="ghost" onClick={onEntfernen} className="sm:mr-auto">Aufteilung entfernen</Button>}
                        <Button type="button" variant="outline" onClick={() => void schliesse()}>Abbrechen</Button>
                        <Button type="button" onClick={uebernehmen} disabled={!!grund} title={grund ?? undefined} aria-describedby={grund ? `${id}-grund` : undefined}>
                            <Check className="h-4 w-4" aria-hidden="true" />
                            Übernehmen
                        </Button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>
        </DialogEbene>
    );
}
