import { useState, type ReactNode } from 'react';
import { Button } from '../../components/ui/button';
import { StatusChip } from '../../components/ui/status-chip';
import { PositionenWaehlenDialog } from './PositionenWaehlenDialog';
import { useZeilenZuordnung } from './useZeilenZuordnung';
import { angabenText, KEIN_MATERIAL, positionText, rechnungFehlt, zuordnungText } from './zeugnisTexte';
import type { PositionRef, Zeile } from './zeugnisTypen';

interface Props {
    zeile: Zeile;
    darfBearbeiten: boolean;
    onGeaendert: (zeile: Zeile) => void;
    /** Knöpfe zum Material selbst, rechts neben dem Namen. */
    aktionen?: ReactNode;
    /** Zeile wartet im Projekt: sagen, was noch fehlt, auch ohne Vorschlag. */
    wartet?: boolean;
}

/** Ein Erzeugnis im Zeugnis mit seiner Zuordnung zu Positionen von Lieferschein und Rechnung. */
export function ZeugnisZeile({ zeile, darfBearbeiten, onGeaendert, aktionen, wartet = false }: Props) {
    const { zuordnung } = zeile;
    const { laeuft, keinePosition, speichere, speichereVorschlaege, lehneVorschlaegeAb, entferne, automatisch } = useZeilenZuordnung(zeile, onGeaendert);
    const [auswahlOffen, setAuswahlOffen] = useState(false);
    const zugeordnet = zuordnung.stand === 'ZUGEORDNET';
    const vorschlag = zuordnung.stand === 'VORSCHLAG';
    const offen = zuordnung.stand === 'OFFEN';
    const nurLieferschein = wartet && rechnungFehlt(zeile);
    const schonZugeordnet = (vorschlag || nurLieferschein) && zuordnung.positionen.length > 0;

    return (
        <div role="group" aria-label={zeile.bezeichnung} className="space-y-2 text-sm">
            <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                    {/* Im Dokument steht der Name eines Platzhalters schon über der Karte. */}
                    {(!zeile.platzhalter || wartet) && <p className="break-words font-medium text-slate-900">{zeile.bezeichnung}</p>}
                    <p className="break-words text-slate-600">{zeile.platzhalter ? KEIN_MATERIAL : angabenText(zeile)}</p>
                </div>
                {aktionen}
            </div>

            {vorschlag && <StatusChip art="neutral">Vorschlag</StatusChip>}
            {nurLieferschein && <p className="text-slate-600">Auf der Rechnung fehlt noch die passende Position</p>}
            {!vorschlag && !nurLieferschein && (!zeile.platzhalter || wartet || !offen) && <p className="text-slate-600">{zuordnungText(zuordnung)}</p>}

            {zugeordnet && !nurLieferschein && (
                <PositionsListe positionen={zuordnung.positionen} />
            )}
            {schonZugeordnet && (
                <div>
                    <p className="text-slate-600">Schon zugeordnet</p>
                    <PositionsListe positionen={zuordnung.positionen} name="Schon zugeordnet" />
                </div>
            )}
            {vorschlag && (
                <Vorschlaege
                    // Neue Vorschläge vom Server: die alte Auswahl gilt nicht mehr.
                    key={zuordnung.vorschlaege.map(p => p.positionId).join()}
                    vorschlaege={zuordnung.vorschlaege} darfBearbeiten={darfBearbeiten} laeuft={laeuft}
                    bleibt={zuordnung.positionen.length > 0}
                    onSpeichern={ids => void speichereVorschlaege(ids)} onKeine={() => void lehneVorschlaegeAb()}
                />
            )}

            {darfBearbeiten && (
                <div className="-ml-3 flex flex-wrap gap-1">
                    <Button type="button" variant="ghost" size="sm" onClick={() => setAuswahlOffen(true)} disabled={laeuft}>
                        {zugeordnet && !nurLieferschein ? 'Position wechseln' : vorschlag ? 'Andere Position auswählen' : 'Position auswählen'}
                    </Button>
                    {zugeordnet && <Button type="button" variant="ghost" size="sm" onClick={() => void entferne()} disabled={laeuft}>Entfernen</Button>}
                    {wartet && offen && <Button type="button" variant="ghost" size="sm" onClick={() => void keinePosition()} disabled={laeuft}>Gehört zu keiner Position</Button>}
                    {zuordnung.herkunft === 'HAND' && <Button type="button" variant="ghost" size="sm" onClick={() => void automatisch()} disabled={laeuft}>Automatisch zuordnen</Button>}
                </div>
            )}

            {auswahlOffen && (
                <PositionenWaehlenDialog
                    zeile={zeile} speichert={laeuft} onSchliessen={() => setAuswahlOffen(false)}
                    onSpeichern={async ids => { if (await speichere(ids)) setAuswahlOffen(false); }}
                />
            )}
        </div>
    );
}

function PositionsListe({ positionen, name }: { positionen: PositionRef[]; name?: string }) {
    return (
        <ul aria-label={name} className="space-y-0.5 text-slate-800">
            {positionen.map(p => <li key={p.positionId} className="break-words">{positionText(p)}</li>)}
        </ul>
    );
}

interface VorschlaegeProps {
    vorschlaege: PositionRef[];
    darfBearbeiten: boolean;
    laeuft: boolean;
    /** Die Zeile hat schon sichere Positionen, „Keine davon“ lässt sie stehen. */
    bleibt: boolean;
    onSpeichern: (positionIds: number[]) => void;
    onKeine: () => void;
}

/** Mögliche Positionen zum Anhaken. Gibt es nur eine, ist sie schon gewählt. */
function Vorschlaege({ vorschlaege, darfBearbeiten, laeuft, bleibt, onSpeichern, onKeine }: VorschlaegeProps) {
    const [gewaehlt, setGewaehlt] = useState<number[]>(() => (vorschlaege.length === 1 ? [vorschlaege[0].positionId] : []));
    const grund = gewaehlt.length === 0 ? 'Hak erst die passende Position an.' : null;
    return (
        <div className="space-y-2">
            <ul className="space-y-1">
                {vorschlaege.map(p => (
                    <li key={p.positionId}>
                        <label className="flex items-start gap-2 text-slate-800">
                            <input
                                type="checkbox" checked={gewaehlt.includes(p.positionId)} disabled={!darfBearbeiten || laeuft} aria-label={positionText(p)}
                                onChange={e => setGewaehlt(alt => (e.target.checked ? [...alt, p.positionId] : alt.filter(id => id !== p.positionId)))}
                                className="mt-0.5 h-4 w-4 shrink-0 accent-rose-600"
                            />
                            <span className="min-w-0 break-words">
                                {positionText(p)}
                                <span className="block text-xs text-slate-500">{angabenText(p)}</span>
                            </span>
                        </label>
                    </li>
                ))}
            </ul>
            {darfBearbeiten && (
                <div className="flex flex-wrap gap-2">
                    <Button type="button" variant="outline" size="sm" onClick={() => onSpeichern(gewaehlt)} disabled={!!grund || laeuft} title={grund ?? undefined}>Zuordnung speichern</Button>
                    <Button type="button" variant="ghost" size="sm" onClick={onKeine} disabled={laeuft} title={bleibt ? 'Was schon zugeordnet ist, bleibt' : 'Die Zeile gehört zu keiner Position'}>Keine davon</Button>
                </div>
            )}
        </div>
    );
}
