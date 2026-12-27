import { useEffect, useId, useState } from 'react';
import { AlertCircle, Loader2, Plus, RefreshCw, Users } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import { useLieferantEmailDomains } from '../lieferanten/useLieferantEmailDomains';
import { AnsprechpartnerDialog } from './AnsprechpartnerDialog';
import { AnsprechpartnerKarte } from './AnsprechpartnerKarte';
import { useAnsprechpartner } from './useAnsprechpartner';
import type { AnsprechpartnerBereich } from './ansprechpartnerBereich';
import type { Ansprechpartner } from './ansprechpartnerEntwurf';

interface Props {
    /** Texte und Unterschiede: `LIEFERANT_BEREICH` oder `KUNDE_BEREICH`. */
    bereich: AnsprechpartnerBereich;
    /** Kennung des Lieferanten bzw. Kunden. */
    besitzerId: number;
    /** Meldet die aktuelle Zahl, damit der Reiter-Zähler nach Anlegen/Löschen stimmt. */
    onAnzahl?: (anzahl: number) => void;
    /** Die Hauptperson hat gewechselt, wurde geändert oder gelöscht: Name und Anrede neu laden. */
    onHauptGeaendert?: () => void;
    /** Endung der Haupt-E-Mail; gilt, bis die bekannten Endungen geladen sind. */
    hauptDomain?: string;
}

interface DialogStand {
    offen: boolean;
    ansprechpartner: Ansprechpartner | null;
    /** Neuer Schlüssel = frischer Formularstand im Dialog. */
    runde: number;
}

/** Reiter „Ansprechpartner“ von Lieferant und Kunde. Lädt erst beim Öffnen. */
export function AnsprechpartnerTab({ bereich, besitzerId, onAnzahl, onHauptGeaendert, hauptDomain = '' }: Props) {
    const titelId = useId();
    const daten = useAnsprechpartner(bereich, besitzerId, onHauptGeaendert);
    const { liste } = daten;
    const [dialog, setDialog] = useState<DialogStand>({ offen: false, ansprechpartner: null, runde: 0 });
    const oeffne = (ansprechpartner: Ansprechpartner | null) =>
        setDialog(vorher => ({ offen: true, ansprechpartner, runde: vorher.runde + 1 }));
    // Je Öffnen des Dialogs einmal laden: ein neuer Ansprechpartner kann eine neue Endung mitgebracht haben.
    const emailDomains = useLieferantEmailDomains(besitzerId, hauptDomain, bereich.lerntEmailEndungen && dialog.offen ? dialog.runde : null);

    const anzahl = liste?.length;
    useEffect(() => {
        if (anzahl !== undefined) onAnzahl?.(anzahl);
    }, [anzahl, onAnzahl]);

    const hatEintraege = Boolean(liste && liste.length > 0);
    return (
        <section aria-labelledby={titelId} className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-1">
                    <h2 id={titelId} className="text-lg font-semibold text-slate-900">Ansprechpartner</h2>
                    <HintergrundInfo titel="Ansprechpartner" {...bereich.info} />
                </div>
                {hatEintraege && <HinzufuegenKnopf onClick={() => oeffne(null)} />}
            </div>

            {daten.fehler ? (
                <LadeFehler onNeuLaden={daten.neuLaden} />
            ) : liste === undefined ? (
                <div className="flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-10 text-sm text-slate-500">
                    <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin text-rose-600" />
                    Ansprechpartner werden geladen…
                </div>
            ) : liste.length === 0 ? (
                <div className="flex flex-col items-center gap-3 rounded-xl border-2 border-dashed border-slate-200 px-4 py-10 text-center">
                    <Users aria-hidden="true" className="h-8 w-8 text-slate-300" />
                    <p className="text-sm text-slate-600">Noch keine Ansprechpartner.</p>
                    <HinzufuegenKnopf onClick={() => oeffne(null)} />
                </div>
            ) : (
                <ul className="grid grid-cols-1 gap-3 xl:grid-cols-2">
                    {liste.map(ap => (
                        <AnsprechpartnerKarte
                            key={ap.id}
                            ansprechpartner={ap}
                            laeuft={daten.laufend?.id === ap.id ? daten.laufend.art : null}
                            gesperrt={daten.laufend !== null}
                            onBearbeiten={() => oeffne(ap)}
                            onLoeschen={() => void daten.loeschen(ap)}
                            onAlsHaupt={bereich.mitHaupt ? () => void daten.alsHauptFestlegen(ap) : undefined}
                        />
                    ))}
                </ul>
            )}

            {dialog.offen && (
                <AnsprechpartnerDialog
                    key={dialog.runde}
                    offen
                    ansprechpartner={dialog.ansprechpartner}
                    emailDomains={emailDomains}
                    emailHinweis={bereich.emailHinweis}
                    speichert={daten.speichert}
                    onSpeichern={entwurf => daten.speichern(entwurf, dialog.ansprechpartner?.id ?? null)}
                    onSchliessen={() => setDialog(vorher => ({ ...vorher, offen: false }))}
                />
            )}
        </section>
    );
}

function HinzufuegenKnopf({ onClick }: { onClick: () => void }) {
    return (
        <Button size="sm" onClick={onClick}>
            <Plus aria-hidden="true" className="w-4 h-4 mr-2" />
            Ansprechpartner hinzufügen
        </Button>
    );
}

function LadeFehler({ onNeuLaden }: { onNeuLaden: () => void }) {
    return (
        <div role="alert" className="flex flex-wrap items-center gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-4 text-sm text-red-800">
            <AlertCircle aria-hidden="true" className="h-5 w-5 shrink-0" />
            <span className="flex-1">Ansprechpartner konnten nicht geladen werden.</span>
            <Button variant="outline" size="sm" onClick={onNeuLaden}>
                <RefreshCw aria-hidden="true" className="w-4 h-4 mr-2" />
                Erneut laden
            </Button>
        </div>
    );
}
