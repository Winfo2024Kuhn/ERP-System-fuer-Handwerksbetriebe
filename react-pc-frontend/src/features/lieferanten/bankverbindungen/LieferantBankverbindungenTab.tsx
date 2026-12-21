import { useEffect, useId, useState } from 'react';
import { AlertCircle, Landmark, Loader2, Plus, RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { BankverbindungDialog } from './BankverbindungDialog';
import { BankverbindungKarte } from './BankverbindungKarte';
import { useLieferantBankverbindungen } from './useLieferantBankverbindungen';
import type { LieferantBankverbindung } from './bankverbindung';

interface Props {
    lieferantId: number;
    /** Meldet die Zahl der aktiven Verbindungen für den Reiter-Zähler. */
    onAnzahl?: (anzahl: number) => void;
}

interface DialogStand {
    offen: boolean;
    bankverbindung: LieferantBankverbindung | null;
    runde: number;
}

/** Reiter „Bankdaten“ (Bankverbindungen) der Lieferanten-Detailansicht. Lädt erst beim Öffnen. */
export function LieferantBankverbindungenTab({ lieferantId, onAnzahl }: Props) {
    const titelId = useId();
    const daten = useLieferantBankverbindungen(lieferantId);
    const { liste } = daten;
    const [dialog, setDialog] = useState<DialogStand>({ offen: false, bankverbindung: null, runde: 0 });
    const oeffne = (bankverbindung: LieferantBankverbindung | null) =>
        setDialog(vorher => ({ offen: true, bankverbindung, runde: vorher.runde + 1 }));

    const aktive = liste?.filter(b => b.aktiv).length;
    useEffect(() => {
        if (aktive !== undefined) onAnzahl?.(aktive);
    }, [aktive, onAnzahl]);

    const offen = liste?.filter(b => b.aktiv && !b.bestaetigt).length ?? 0;
    const hatEintraege = Boolean(liste && liste.length > 0);
    return (
        <section aria-labelledby={titelId} className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-1">
                    <h2 id={titelId} className="text-lg font-semibold text-slate-900">Bankverbindungen</h2>
                    <HintergrundInfo
                        titel="Bankverbindungen"
                        hintergrund="Beim Einlesen jeder Rechnung vergleicht das Programm die IBAN auf der Rechnung mit den hier gespeicherten. Taucht eine neue auf, wird sie als „nicht bestätigt“ eingetragen und die Rechnung bekommt den Hinweis „Bitte prüfen“."
                        wirkung="In die Überweisungsdatei kommen nur bestätigte Bankverbindungen. So landet eine gefälschte Rechnung mit fremder IBAN nicht unbemerkt in der Überweisung. Bestätige eine neue IBAN erst, wenn du beim Lieferanten unter der bekannten Nummer angerufen hast. Bestätigen dürfen alle, die Rechnungen genehmigen dürfen."
                    />
                </div>
                {hatEintraege && <HinzufuegenKnopf onClick={() => oeffne(null)} />}
            </div>

            {offen > 0 && (
                <p role="status" className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-2.5 text-sm text-amber-900">
                    {offen === 1 ? '1 Bankverbindung ist noch nicht bestätigt.' : `${offen} Bankverbindungen sind noch nicht bestätigt.`}
                    {' '}Rechnungen dorthin kommen erst nach dem Bestätigen in die Überweisung.
                </p>
            )}

            {daten.fehler && liste === undefined ? (
                <div role="alert" className="flex flex-wrap items-center gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-4 text-sm text-red-800">
                    <AlertCircle aria-hidden className="h-5 w-5 shrink-0" />
                    <span className="flex-1">Bankverbindungen konnten nicht geladen werden.</span>
                    <Button variant="outline" size="sm" onClick={daten.neuLaden}>
                        <RefreshCw aria-hidden className="mr-2 h-4 w-4" />
                        Erneut laden
                    </Button>
                </div>
            ) : liste === undefined ? (
                <div className="flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-10 text-sm text-slate-500">
                    <Loader2 aria-hidden className="h-4 w-4 motion-safe:animate-spin text-rose-600" />
                    Bankverbindungen werden geladen …
                </div>
            ) : liste.length === 0 ? (
                <div className="flex flex-col items-center gap-3 rounded-xl border-2 border-dashed border-slate-200 px-4 py-10 text-center">
                    <Landmark aria-hidden className="h-8 w-8 text-slate-300" />
                    <p className="text-sm text-slate-600">Noch keine Bankverbindung. Sie kommt beim Einlesen einer Rechnung von selbst dazu.</p>
                    <HinzufuegenKnopf onClick={() => oeffne(null)} />
                </div>
            ) : (
                <ul className="grid grid-cols-1 gap-3 xl:grid-cols-2">
                    {liste.map(b => (
                        <BankverbindungKarte
                            key={b.id}
                            bankverbindung={b}
                            darfBestaetigen={daten.darfBestaetigen}
                            inArbeit={daten.inArbeitId === b.id}
                            gesperrt={daten.inArbeitId !== null || daten.speichert}
                            onBestaetigen={() => void daten.bestaetigen(b)}
                            onBearbeiten={() => oeffne(b)}
                            onAktiv={aktiv => void daten.aktivSetzen(b, aktiv)}
                        />
                    ))}
                </ul>
            )}

            {dialog.offen && (
                <BankverbindungDialog
                    key={dialog.runde}
                    bankverbindung={dialog.bankverbindung}
                    darfBestaetigen={daten.darfBestaetigen}
                    speichert={daten.speichert}
                    onSpeichern={entwurf => daten.speichern(entwurf, dialog.bankverbindung?.id ?? null)}
                    onSchliessen={() => setDialog(vorher => ({ ...vorher, offen: false }))}
                />
            )}
        </section>
    );
}

function HinzufuegenKnopf({ onClick }: { onClick: () => void }) {
    return (
        <Button size="sm" onClick={onClick}>
            <Plus aria-hidden className="mr-2 h-4 w-4" />
            Bankverbindung hinzufügen
        </Button>
    );
}
