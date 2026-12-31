import { useCallback, useEffect, useId, useMemo, useState, type ReactNode } from 'react';
import { createPortal } from 'react-dom';
import {
    DndContext,
    DragOverlay,
    PointerSensor,
    pointerWithin,
    useSensor,
    useSensors,
    type DragEndEvent,
    type DragStartEvent,
} from '@dnd-kit/core';
import { AlertTriangle, Briefcase, CheckCircle2, GripVertical, ListChecks, RefreshCw, Sparkles } from 'lucide-react';
import { Button } from '../ui/button';
import { Select } from '../ui/select-custom';
import { useToast } from '../ui/toast';
import { cn } from '../../lib/utils';
import { KI_AUS_ERKLAERUNG, useKiFunktionAktiv } from '../../features/ki/useKiAktiv';
import {
    gezogenePositionen,
    gueltigFuerText,
    istWare,
    istZuschlag,
    zielAusAblage,
    type ZielSchluessel,
} from './positionen';
import { formatBetrag } from '../../lib/dezimalZahl';
import { NichtZugeordnetAblage } from './PositionsZielZeile';
import { PositionsZeile } from './PositionsZeile';
import { BezugDialog } from './BezugDialog';
import { MengenAufteilenInfo, TeilmengenDialog } from './TeilmengenDialog';
import { VorschauZusammenfassung } from './VorschauZusammenfassung';
import { RASTER, type ZiehDaten } from './positionsRaster';
import type { ZielFarbe } from './zielFarben';
import type { PositionsAufteilung as Aufteilung } from './usePositionsAufteilung';

/** Ein Ziel, das im Dialog schon hinzugefügt ist (Projekt oder Kostenstelle). */
export interface AufteilungsZiel {
    schluessel: ZielSchluessel;
    name: string;
    art: 'projekt' | 'kostenstelle';
    farbe: ZielFarbe;
}

interface PositionsAufteilungProps {
    aufteilung: Aufteilung;
    ziele: AufteilungsZiel[];
    /** Die Zielkarten (Ablageflächen) – baut der Dialog, weil dort Beschreibung und Streckung liegen. */
    zielKarten: ReactNode;
    /** Öffnet die Projektsuche. */
    onProjektHinzufuegen: () => void;
}

const OFFEN = '__offen__';

/**
 * Aufteilung einer Lieferanten-Rechnung oder Gutschrift nach Positionen: Jede Warenposition
 * geht ganz an ein Projekt oder eine Kostenstelle (per Ziehen auf die Zielkarte
 * oder per Auswahlliste in der Zeile) oder nach Menge an mehrere. Nebenkosten und Rabatte
 * verteilt das Backend anteilig nach Warenwert – entweder auf alle Ziele oder,
 * wenn sie zu bestimmten Positionen gehören („Gilt für“), nur auf deren Ziele.
 */
export function PositionsAufteilung({ aufteilung, ziele, zielKarten, onProjektHinzufuegen }: PositionsAufteilungProps) {
    const toast = useToast();
    // Positionen liest nur die KI aus. Ohne KI-Schlüssel bleibt der Knopf sichtbar, aber gesperrt (mit Grund).
    const kiAktiv = useKiFunktionAktiv('DOKUMENT_ANALYSE');
    const kiAusId = useId();
    const { uebersicht, positionen, zuweisungen, aufteilungen, weiseZu, teileAuf, weiseOffeneZu, anzahlOffen, anzahlWare, bezuege, setzeBezug } = aufteilung;
    const [ausgewaehlt, setAusgewaehlt] = useState<Set<number>>(() => new Set());
    const [nurOffene, setNurOffene] = useState(false);
    const [gezogen, setGezogen] = useState<ZiehDaten | null>(null);
    /** Zuschlag, dessen „Gilt für“ gerade geändert wird. */
    const [bezugFuer, setBezugFuer] = useState<number | null>(null);
    const bezugZuschlag = bezugFuer != null ? positionen.find(p => p.id === bezugFuer && istZuschlag(p)) : undefined;

    /** Position, die gerade nach Menge aufgeteilt wird. */
    const [teilenFuer, setTeilenFuer] = useState<number | null>(null);
    const zuTeilen = teilenFuer != null ? positionen.find(p => p.id === teilenFuer) : undefined;

    // Fehler der Live-Vorschau einmal melden, nicht bei jedem neuen Versuch erneut.
    const { vorschauFehler } = aufteilung;
    useEffect(() => {
        if (vorschauFehler) toast.error(vorschauFehler);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [vorschauFehler]);

    const sensoren = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 4 } }));

    const farbeJeZiel = useMemo(() => new Map(ziele.map(z => [z.schluessel, z])), [ziele]);
    const zielOptionen = useMemo(() => ziele.map(z => ({
        value: z.schluessel,
        label: z.name,
        gruppe: z.art === 'projekt' ? 'Projekte' : 'Kostenstellen',
    })), [ziele]);
    const zeilenOptionen = useMemo(() => [{ value: OFFEN, label: 'Nicht zugeordnet' }, ...zielOptionen], [zielOptionen]);

    const sichtbar = useMemo(
        () => (nurOffene ? positionen.filter(p => !istWare(p) || (!zuweisungen[p.id] && !aufteilungen[p.id])) : positionen),
        [nurOffene, positionen, zuweisungen, aufteilungen],
    );
    const sichtbareWare = useMemo(() => sichtbar.filter(istWare).map(p => p.id), [sichtbar]);
    const alleSichtbarenGewaehlt = sichtbareWare.length > 0 && sichtbareWare.every(id => ausgewaehlt.has(id));
    const anzahlMarkiert = useMemo(
        () => positionen.filter(p => istWare(p) && ausgewaehlt.has(p.id)).length,
        [positionen, ausgewaehlt],
    );
    const gezogeneIds = useMemo(
        () => new Set(gezogen ? gezogenePositionen(gezogen.positionId, ausgewaehlt, positionen) : []),
        [gezogen, ausgewaehlt, positionen],
    );

    const waehleZiel = useCallback((positionId: number, ziel: string) => {
        weiseZu([positionId], ziel === OFFEN ? '' : ziel);
    }, [weiseZu]);

    const schalteAuswahl = useCallback((positionId: number, an: boolean) => {
        setAusgewaehlt(alt => {
            const neu = new Set(alt);
            if (an) neu.add(positionId);
            else neu.delete(positionId);
            return neu;
        });
    }, []);

    const schalteAlle = (an: boolean) => {
        setAusgewaehlt(alt => {
            const neu = new Set(alt);
            for (const id of sichtbareWare) {
                if (an) neu.add(id);
                else neu.delete(id);
            }
            return neu;
        });
    };

    const bezugAendern = useCallback((positionId: number) => setBezugFuer(positionId), []);

    const ausgewaehlteZuordnen = (ziel: string) => {
        if (!ziel || ausgewaehlt.size === 0) return;
        weiseZu([...ausgewaehlt], ziel);
        setAusgewaehlt(new Set());
    };

    const ziehenBeginnt = (event: DragStartEvent) => {
        const daten = event.active.data.current as ZiehDaten | undefined;
        if (daten) setGezogen(daten);
    };

    const ablegen = (event: DragEndEvent) => {
        setGezogen(null);
        const daten = event.active.data.current as ZiehDaten | undefined;
        const ziel = zielAusAblage(event.over?.id);
        if (!daten || ziel === null) return;
        const ids = gezogenePositionen(daten.positionId, ausgewaehlt, positionen);
        if (ids.length === 0) return;
        weiseZu(ids, ziel);
        if (ausgewaehlt.has(daten.positionId)) setAusgewaehlt(new Set());
    };

    const auslesen = async () => {
        try {
            const ergebnis = await aufteilung.auslesen(ziele.length === 1 ? ziele[0].schluessel : undefined);
            if (ergebnis && ergebnis.positionen.length === 0) {
                toast.error('Auf dem Dokument wurden keine Positionen gefunden.');
            }
        } catch (err) {
            toast.error(err instanceof Error ? err.message : 'Die Positionen konnten nicht ausgelesen werden.');
        }
    };

    if (!uebersicht) return null;

    const keineZiele = ziele.length === 0;
    const zielGesperrtGrund = keineZiele ? 'Wähl oben zuerst ein Projekt oder eine Kostenstelle aus.' : undefined;

    const zieleBereich = (
        <div className="space-y-2">
            <div className="flex items-baseline justify-between gap-2">
                <h4 className="text-sm font-semibold text-slate-700">Projekte und Kostenstellen</h4>
                {!keineZiele && positionen.length > 0 && (
                    <p className="text-xs text-slate-500">Positionen am Griff hierher ziehen oder rechts in der Zeile auswählen</p>
                )}
            </div>
            {keineZiele ? (
                <div className="rounded-lg border-2 border-dashed border-rose-200 bg-rose-50/50 px-4 py-4 text-center">
                    <p className="text-sm font-medium text-slate-700">Zuerst die Projekte auswählen, die zu diesem Beleg gehören.</p>
                    <p className="mt-0.5 text-xs text-slate-500">Danach ziehst du die Positionen auf das passende Projekt.</p>
                    <Button variant="outline" size="sm" className="mt-3" onClick={onProjektHinzufuegen}>
                        <Briefcase className="h-4 w-4" aria-hidden="true" />
                        Projekte auswählen
                    </Button>
                </div>
            ) : (
                <div className="max-h-[35vh] space-y-2 overflow-y-auto">
                    {zielKarten}
                    {positionen.length > 0 && <NichtZugeordnetAblage anzahlOffen={anzahlOffen} />}
                </div>
            )}
        </div>
    );

    const belegart = uebersicht.dokumentTyp === 'GUTSCHRIFT' ? 'Gutschrift' : 'Rechnung';
    const abweichungsHinweis = uebersicht.abweichungAuffaellig && positionen.length > 0 && (
        <div role="note" className="flex gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-800">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <p>
                Die Positionen ergeben {formatBetrag(uebersicht.summePositionen)} €, die {belegart} {formatBetrag(uebersicht.betragNetto)} € netto.
                Die Differenz wird anteilig verteilt.
            </p>
        </div>
    );

    if (positionen.length === 0) {
        return (
            <DndContext sensors={sensoren}>
                <div className="space-y-4">
                    <div className="rounded-xl border border-slate-200 bg-white p-3 shadow-sm">{zieleBereich}</div>
                    <section aria-label="Aufteilung nach Positionen" className="rounded-xl border-2 border-dashed border-slate-200 px-6 py-8 text-center">
                        {aufteilung.auslesenLaeuft ? (
                            <div role="status" className="space-y-2">
                                <RefreshCw className="mx-auto mb-1 h-7 w-7 text-rose-600 motion-safe:animate-spin" aria-hidden="true" />
                                <p className="font-medium text-slate-700">Die KI liest die Positionen …</p>
                                <p className="text-sm text-slate-500">Das kann bis zu einer Minute dauern.</p>
                            </div>
                        ) : (
                            <>
                                <ListChecks className="mx-auto mb-3 h-8 w-8 text-slate-400" aria-hidden="true" />
                                <p className="font-medium text-slate-700">Für diese {belegart} sind noch keine Positionen ausgelesen.</p>
                                {kiAktiv ? (
                                    <p className="mt-1 text-sm text-slate-500">
                                        Die KI liest Artikel, Mengen und Preise aus dem Dokument. Danach ordnest du jede Position einem Projekt zu.
                                    </p>
                                ) : (
                                    <>
                                        <p className="mt-1 text-sm text-slate-500">
                                            Ohne KI liest das Programm keine Positionen aus. Teil
                                            die {belegart} stattdessen „Prozentual“ oder „Absolut“ auf.
                                        </p>
                                        <p id={kiAusId} className="mx-auto mt-2 max-w-md text-xs text-slate-500">{KI_AUS_ERKLAERUNG}</p>
                                    </>
                                )}
                                {aufteilung.auslesenFehler && (
                                    <p role="alert" className="mx-auto mt-3 max-w-md rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-sm text-rose-700">
                                        {aufteilung.auslesenFehler}
                                    </p>
                                )}
                                {kiAktiv ? (
                                    <Button variant="outline" size="sm" className="mt-4" onClick={auslesen}>
                                        <Sparkles className="h-4 w-4" aria-hidden="true" />
                                        {aufteilung.auslesenFehler ? 'Nochmal versuchen' : 'Positionen auslesen'}
                                    </Button>
                                ) : (
                                    // Gesperrte Knöpfe bekommen nicht in jedem Browser ein Hover –
                                    // deshalb hängt der Tooltip an der Hülle (wie im AiButton).
                                    <span className="mt-4 inline-flex cursor-not-allowed" title={KI_AUS_ERKLAERUNG}>
                                        <Button
                                            variant="outline"
                                            size="sm"
                                            disabled
                                            aria-describedby={kiAusId}
                                            className="pointer-events-none border-slate-200 text-slate-500"
                                        >
                                            <Sparkles className="h-4 w-4" aria-hidden="true" />
                                            Positionen auslesen
                                        </Button>
                                    </span>
                                )}
                            </>
                        )}
                    </section>
                </div>
            </DndContext>
        );
    }

    const gezogenePosition = gezogen ? positionen.find(p => p.id === gezogen.positionId) : undefined;

    return (
        <DndContext
            sensors={sensoren}
            collisionDetection={pointerWithin}
            autoScroll={false}
            onDragStart={ziehenBeginnt}
            onDragEnd={ablegen}
            onDragCancel={() => setGezogen(null)}
        >
            <section aria-label="Aufteilung nach Positionen" className="space-y-3">
                {abweichungsHinweis}

                <div className="rounded-xl border border-slate-200 bg-white shadow-sm">
                    {/* Ziele, Werkzeugleiste und Spaltenkopf bleiben beim Scrollen stehen – so sind
                        Ablageflächen und Positionen beim Ziehen gleichzeitig im Blick.
                        -top-6 gleicht das p-6 der Dialogspalte aus. */}
                    <div className="sticky -top-6 z-10 rounded-t-xl border-b border-slate-200 bg-white">
                        <div className="px-3 pt-3">{zieleBereich}</div>

                        <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 px-3 pt-3">
                            <div className="flex items-center gap-2">
                                <h4 className="text-sm font-semibold text-slate-700">Positionen</h4>
                                {anzahlOffen > 0 ? (
                                    <span className="rounded-full bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-800">
                                        Noch {anzahlOffen} {anzahlOffen === 1 ? 'Position' : 'Positionen'} nicht zugeordnet
                                    </span>
                                ) : (
                                    <span className="inline-flex items-center gap-1 rounded-full bg-green-100 px-2 py-0.5 text-xs font-medium text-green-800">
                                        <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
                                        Alle {anzahlWare} zugeordnet
                                    </span>
                                )}
                            </div>
                            <label className="flex cursor-pointer items-center gap-2 text-sm text-slate-600">
                                <input type="checkbox" className="h-4 w-4" checked={nurOffene} onChange={e => setNurOffene(e.target.checked)} />
                                Nur offene zeigen
                            </label>
                        </div>

                        {!keineZiele && (
                            <div className="grid grid-cols-2 gap-2 px-3 pt-2">
                                <div title={ausgewaehlt.size === 0 ? 'Erst Positionen über die Kästchen links markieren.' : undefined}>
                                    <Select
                                        options={zielOptionen}
                                        value=""
                                        onChange={ausgewaehlteZuordnen}
                                        disabled={ausgewaehlt.size === 0}
                                        placeholder={anzahlMarkiert > 0 ? `${anzahlMarkiert} markierte zuordnen zu …` : 'Ausgewählte zuordnen zu …'}
                                        aria-label="Ausgewählte zuordnen zu"
                                    />
                                </div>
                                <div title={anzahlOffen === 0 ? 'Alle Positionen sind schon zugeordnet.' : undefined}>
                                    <Select
                                        options={zielOptionen}
                                        value=""
                                        onChange={weiseOffeneZu}
                                        disabled={anzahlOffen === 0}
                                        placeholder="Alle übrigen zu …"
                                        aria-label="Alle übrigen zu"
                                    />
                                </div>
                            </div>
                        )}

                        <div className={cn(RASTER, 'mt-2 px-3 py-2 text-xs font-medium uppercase tracking-wide text-slate-500')}>
                            <span />
                            <span>
                                <input
                                    type="checkbox"
                                    className="h-4 w-4"
                                    aria-label="Alle Warenpositionen markieren"
                                    checked={alleSichtbarenGewaehlt}
                                    disabled={sichtbareWare.length === 0 || keineZiele}
                                    onChange={e => schalteAlle(e.target.checked)}
                                />
                            </span>
                            <span>Nr.</span>
                            <span>Bezeichnung</span>
                            <span className="text-right">Menge</span>
                            <span className="text-right">Einzelpreis</span>
                            <span className="text-right">Gesamt</span>
                            <span className="flex items-center gap-1">
                                Projekt / Kostenstelle
                                <MengenAufteilenInfo className="normal-case" />
                            </span>
                        </div>
                    </div>

                    <div role="list" aria-label={`Positionen der ${belegart}`}>
                        {sichtbar.length === 0 ? (
                            <p className="px-3 py-6 text-center text-sm text-slate-500">Alle Positionen sind zugeordnet.</p>
                        ) : sichtbar.map(position => {
                            const ziel = zuweisungen[position.id] ?? '';
                            const markiert = ausgewaehlt.has(position.id);
                            return (
                                <PositionsZeile
                                    key={position.id}
                                    position={position}
                                    ziel={ziel}
                                    farbe={farbeJeZiel.get(ziel)?.farbe}
                                    zielName={farbeJeZiel.get(ziel)?.name}
                                    ausgewaehlt={markiert}
                                    anzahlBeimZiehen={markiert ? anzahlMarkiert : 1}
                                    wirdGezogen={gezogeneIds.has(position.id)}
                                    optionen={zeilenOptionen}
                                    gesperrtGrund={zielGesperrtGrund}
                                    gueltigFuer={istZuschlag(position) ? gueltigFuerText(bezuege[position.id], positionen) : undefined}
                                    onZiel={waehleZiel}
                                    onAuswahl={schalteAuswahl}
                                    onBezugAendern={bezugAendern}
                                    teile={aufteilungen[position.id]}
                                    zielNamen={farbeJeZiel}
                                    onAufteilen={setTeilenFuer}
                                />
                            );
                        })}
                    </div>
                </div>

                <VorschauZusammenfassung aufteilung={aufteilung} />
            </section>

            {bezugZuschlag && (
                <BezugDialog
                    zuschlag={bezugZuschlag}
                    positionen={positionen}
                    bezug={bezuege[bezugZuschlag.id] ?? []}
                    onAbbrechen={() => setBezugFuer(null)}
                    onUebernehmen={ids => {
                        setzeBezug(bezugZuschlag.id, ids);
                        setBezugFuer(null);
                    }}
                />
            )}

            {zuTeilen && (
                <TeilmengenDialog
                    position={zuTeilen}
                    zielOptionen={zielOptionen}
                    teile={aufteilungen[zuTeilen.id] ?? null}
                    erstesZiel={zuweisungen[zuTeilen.id] ?? ''}
                    onAbbrechen={() => setTeilenFuer(null)}
                    onUebernehmen={teile => { teileAuf(zuTeilen.id, teile); setTeilenFuer(null); }}
                    onEntfernen={() => { weiseZu([zuTeilen.id], ''); setTeilenFuer(null); }}
                />
            )}

            {createPortal(
                <DragOverlay dropAnimation={null} zIndex={70}>
                    {gezogen && (
                        <div className="inline-flex max-w-xs items-center gap-2 rounded-lg border border-rose-300 bg-white px-3 py-2 text-sm font-medium text-slate-800 shadow-lg">
                            <GripVertical className="h-4 w-4 shrink-0 text-rose-500" aria-hidden="true" />
                            <span className="truncate">
                                {gezogen.anzahl > 1 ? `${gezogen.anzahl} Positionen` : (gezogenePosition?.bezeichnung || `Position ${gezogenePosition?.positionNr ?? ''}`)}
                            </span>
                        </div>
                    )}
                </DragOverlay>,
                document.body,
            )}
        </DndContext>
    );
}
