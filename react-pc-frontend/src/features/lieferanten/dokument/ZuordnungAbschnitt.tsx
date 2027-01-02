import { useState } from 'react';
import { Briefcase, Building2, ListChecks, RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { ProjektSearchModal } from '../../../components/ProjektSearchModal';
import { KostenstelleSelectModal } from '../../../components/KostenstelleSelectModal';
import { formatEur } from '../../../lib/dezimalZahl';
import { NeuAufteilenHinweis } from '../../../components/zuordnung/NeuAufteilenHinweis';
import { zielAnzeige } from '../../../components/zuordnung/zuordnungAnteile';
import type { DokumentZuordnung } from './useDokumentZuordnung';
import { ZuordnungEintragZeile } from './ZuordnungEintragZeile';

interface Props {
    zuordnung: DokumentZuordnung;
    gesperrt: boolean;
    /** Öffnet das große Zuordnungsfenster mit der Aufteilung nach Positionen. */
    onNachPositionen?: () => void;
    /** Aus der Glocke geöffnet: Der Abschnitt steht weit unten, also zum Hinweis „Neu aufteilen“ rollen. */
    zumHinweis?: boolean;
}

const insBild = (element: HTMLElement | null) => element?.scrollIntoView?.({ block: 'nearest' });

const INFO_HINTERGRUND = 'Der Netto-Betrag wird auf die gewählten Projekte und Kostenstellen verteilt. Bei mehreren Zielen bekommt das letzte automatisch den Rest. Bei einer Gutschrift stehen die Beträge hier ohne Minus.';
const INFO_WIRKUNG = 'Eine Rechnung erhöht die Kosten im Projekt oder bei der Kostenstelle, eine Gutschrift senkt sie. Gespeichert wird zusammen mit den übrigen Angaben über „Speichern“.';

/** Abschnitt „Zuordnung“ im Dialog „Dokument bearbeiten“: Projekte und Kostenstellen. */
export function ZuordnungAbschnitt({ zuordnung, gesperrt, onNachPositionen, zumHinweis = false }: Props) {
    const [auswahl, setAuswahl] = useState<'projekt' | 'kostenstelle' | null>(null);
    const { eintraege, modus, summe, netto, gutschrift } = zuordnung;
    const gesperrtGrund = gesperrt ? 'Erst „Bearbeiten“ klicken.' : null;
    // Der Knopf im Hinweis führt an dieselbe Stelle, dann braucht es den üblichen nicht.
    const mitPositionenKnopf = onNachPositionen && !zuordnung.neuAufteilenHinweis;

    return (
        <section className="space-y-3" aria-labelledby="zuordnung-titel">
            <div className="flex items-center gap-1.5">
                <h3 id="zuordnung-titel" className="text-sm font-semibold text-slate-900">Zuordnung</h3>
                <HintergrundInfo titel="Zuordnung" hintergrund={INFO_HINTERGRUND} wirkung={INFO_WIRKUNG} />
            </div>

            {gutschrift && <p className="text-sm text-slate-600">Die Beträge werden von den Kosten abgezogen.</p>}

            {zuordnung.status === 'laden' && (
                <div className="h-16 rounded-lg bg-slate-100 motion-safe:animate-pulse" aria-label="Zuordnung wird geladen" />
            )}
            {zuordnung.status === 'fehler' && (
                <div role="alert" className="flex items-center justify-between gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
                    Die Zuordnung konnte nicht geladen werden.
                    <Button variant="outline" size="sm" onClick={zuordnung.neuLaden}>
                        <RefreshCw className="h-4 w-4" aria-hidden="true" />
                        Erneut laden
                    </Button>
                </div>
            )}

            {zuordnung.status === 'fertig' && zuordnung.neuAufteilenHinweis && (
                <div ref={zumHinweis ? insBild : undefined}>
                    <NeuAufteilenHinweis
                        text={zuordnung.neuAufteilenHinweis}
                        aktion={onNachPositionen && (
                            <Button variant="outline" size="sm" onClick={onNachPositionen} disabled={gesperrt} title={gesperrtGrund ?? undefined}>
                                <ListChecks className="h-4 w-4" aria-hidden="true" />
                                Neu aufteilen
                            </Button>
                        )}
                    />
                </div>
            )}
            {zuordnung.status === 'fertig' && zuordnung.zeigtGebuchtes && (
                <p className="text-sm text-slate-600">Unten stehen die gebuchten Beträge. Sie ändern sich erst, wenn du neu aufteilst.</p>
            )}

            {zuordnung.status === 'fertig' && zuordnung.nachPositionen && (
                <div className="space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm">
                    <ul className="space-y-1">
                        {eintraege.map(e => (
                            <li key={`${e.projektId ?? ''}-${e.kostenstelleId ?? ''}`} className="flex justify-between gap-2">
                                <span className="truncate text-slate-800" title={zielAnzeige(e)}>{zielAnzeige(e)}</span>
                                <span className="tabular-nums text-slate-600">{formatEur(e.betrag)}</span>
                            </li>
                        ))}
                    </ul>
                    <div className="flex items-center justify-between gap-2">
                        <p className="text-slate-600">Nach Positionen aufgeteilt.</p>
                        {mitPositionenKnopf && (
                            <Button variant="outline" size="sm" className="shrink-0 whitespace-nowrap" onClick={onNachPositionen} disabled={gesperrt} title={gesperrtGrund ?? undefined}>
                                <ListChecks className="h-4 w-4" aria-hidden="true" />
                                Aufteilung bearbeiten
                            </Button>
                        )}
                    </div>
                </div>
            )}

            {zuordnung.status === 'fertig' && !zuordnung.nachPositionen && (
                <>
                    {eintraege.length >= 2 && (
                        <SegmentAuswahl
                            beschriftung="Aufteilen nach"
                            wert={modus}
                            onChange={wert => zuordnung.setModus(wert === 'absolut' ? 'absolut' : 'prozent')}
                            optionen={[
                                { wert: 'prozent', text: 'Prozent', gesperrt: gesperrtGrund },
                                { wert: 'absolut', text: 'Euro', gesperrt: gesperrtGrund },
                            ]}
                        />
                    )}
                    {zuordnung.wirdEntfernt ? (
                        <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-3 text-sm text-amber-800">
                            Die Zuordnung wird beim Speichern entfernt.
                        </p>
                    ) : eintraege.length === 0 ? (
                        <p className="rounded-lg border border-dashed border-slate-300 px-3 py-3 text-sm text-slate-600">
                            Noch nicht zugeordnet. Projekt oder Kostenstelle wählen.
                        </p>
                    ) : (
                        <ul className="space-y-2">
                            {eintraege.map((e, i) => (
                                <ZuordnungEintragZeile
                                    key={`${e.projektId ?? ''}-${e.kostenstelleId ?? ''}`}
                                    eintrag={e}
                                    berechnet={eintraege.length === 1 || i === eintraege.length - 1}
                                    modus={modus}
                                    gesperrt={gesperrt}
                                    onWert={wert => zuordnung.aendereWert(i, wert)}
                                    onNotiz={text => zuordnung.aendereNotiz(i, text)}
                                    onStreckung={jahre => zuordnung.aendereStreckung(i, jahre)}
                                    onEntfernen={() => zuordnung.entfernen(i)}
                                />
                            ))}
                        </ul>
                    )}
                    {eintraege.length > 0 && netto > 0 && !zuordnung.zeigtGebuchtes && Math.abs(summe.rest) >= 0.01 && (
                        <p className="text-sm text-amber-700">Noch {formatEur(summe.rest)} nicht zugeordnet.</p>
                    )}
                    <div className="flex flex-wrap gap-2">
                        <Button variant="outline" size="sm" onClick={() => setAuswahl('projekt')} disabled={gesperrt} title={gesperrtGrund ?? undefined}>
                            <Briefcase className="h-4 w-4" aria-hidden="true" />
                            Projekt
                        </Button>
                        <Button variant="outline" size="sm" onClick={() => setAuswahl('kostenstelle')} disabled={gesperrt} title={gesperrtGrund ?? undefined}>
                            <Building2 className="h-4 w-4" aria-hidden="true" />
                            Kostenstelle
                        </Button>
                        {zuordnung.positionenMoeglich && mitPositionenKnopf && (
                            <Button variant="ghost" size="sm" onClick={onNachPositionen} disabled={gesperrt} title={`Jede Position der ${gutschrift ? 'Gutschrift' : 'Rechnung'} einem Projekt zuordnen`}>
                                <ListChecks className="h-4 w-4" aria-hidden="true" />
                                Nach Positionen …
                            </Button>
                        )}
                    </div>
                </>
            )}

            <ProjektSearchModal
                isOpen={auswahl === 'projekt'}
                onSelect={p => { zuordnung.hinzufuegen({ projektId: p.id, projektName: p.bauvorhaben, projektAuftragsnummer: p.auftragsnummer, projektKunde: p.kunde }); setAuswahl(null); }}
                onClose={() => setAuswahl(null)}
            />
            {auswahl === 'kostenstelle' && (
                <KostenstelleSelectModal
                    onSelect={k => { zuordnung.hinzufuegen({ kostenstelleId: k.id, kostenstelleName: k.bezeichnung }); setAuswahl(null); }}
                    onClose={() => setAuswahl(null)}
                />
            )}
        </section>
    );
}
