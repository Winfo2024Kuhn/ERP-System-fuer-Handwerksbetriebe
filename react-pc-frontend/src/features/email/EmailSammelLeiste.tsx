import { CheckSquare, FolderInput, FolderPlus, RotateCcw, ShieldAlert, Trash2, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import type { FolderType } from './emailCenterModel';
import { VERSCHIEBE_ZIELE, type VerschiebeZiel } from './emailOrdner';
import { EINORDNUNG, einordnungsKnoepfe, type EinordnungsArt } from './spamAktionen';

export interface EmailSammelLeisteProps {
    /** Wie viele Zeilen markiert sind. */
    anzahl: number;
    /** Geöffneter Ordner; bestimmt Verschiebe-Ziele und Einordnungs-Knöpfe. */
    ordner: FolderType;
    /** Markierte Zeilen, die im Papierkorb liegen. */
    wiederherstellbar: number;
    /** Markierte Zeilen, die noch nicht im Papierkorb liegen. */
    loeschbar: number;
    /** Markierte Zeilen, die in den Spam dürfen (nicht zugeordnet). */
    spamFaehig: number;
    onZuordnen: () => void;
    onWiederherstellen: () => void;
    onVerschieben: (ziel: VerschiebeZiel) => void;
    onEinordnen: (art: EinordnungsArt) => void;
    onSperren: () => void;
    onLoeschen: () => void;
    onAuswahlAufheben: () => void;
}

const HAUPTKNOPF = 'w-full gap-2 justify-start h-11';
const NEBENKNOPF = 'w-full gap-2 justify-start h-11 border-slate-200 text-slate-700 hover:bg-rose-50 hover:text-rose-700 hover:border-rose-300';

/**
 * Rechte Spalte bei Mehrfachauswahl. Die Spam- und Newsletter-Knöpfe kommen aus `einordnungsKnoepfe`, damit sie
 * gleich heißen und gleich sortiert sind wie im Kopf einer einzelnen Mail. Im Papierkorb wird nichts gelöscht:
 * „Wiederherstellen“ ist dort der Hauptknopf, in Spam und Newsletter „Kein Spam“ bzw. „Kein Newsletter“.
 */
export function EmailSammelLeiste({ anzahl, ordner, wiederherstellbar, loeschbar, spamFaehig, onZuordnen, onWiederherstellen,
    onVerschieben, onEinordnen, onSperren, onLoeschen, onAuswahlAufheben }: EmailSammelLeisteProps) {
    const gesendet = ordner === 'sent';
    return (
        <div className="flex-1 flex flex-col items-center justify-center gap-6 p-8">
            <div className="w-20 h-20 rounded-2xl bg-rose-50 flex items-center justify-center">
                <CheckSquare className="w-10 h-10 text-rose-400" aria-hidden />
            </div>
            <div className="text-center">
                <p className="text-2xl font-bold text-slate-900">{anzahl} E-Mails ausgewählt</p>
                <p className="text-sm text-slate-500 mt-1">Wähle eine Aktion für die ausgewählten E-Mails.</p>
            </div>

            <div className="flex flex-col gap-2 w-full max-w-xs">
                {wiederherstellbar > 0 && (
                    <Button onClick={onWiederherstellen} className={HAUPTKNOPF}>
                        <RotateCcw className="w-4 h-4" />
                        {`Wiederherstellen (${wiederherstellbar})`}
                    </Button>
                )}

                {!gesendet && (
                    <Button variant="outline" onClick={onZuordnen} className={NEBENKNOPF}>
                        <FolderPlus className="w-4 h-4" />
                        {`Zuordnen (${anzahl})`}
                    </Button>
                )}

                {!gesendet && (
                    <div className="rounded-lg border border-slate-200 bg-slate-50/60 p-2 space-y-1">
                        <div className="flex items-center gap-1.5 px-1.5 pb-1 text-xs font-semibold text-slate-500">
                            <FolderInput className="w-3 h-3" aria-hidden />
                            Verschieben nach
                        </div>
                        <div className="grid grid-cols-2 gap-1">
                            {VERSCHIEBE_ZIELE.filter(ziel => ziel.id !== ordner).map(ziel => (
                                <button key={ziel.id} type="button" onClick={() => onVerschieben(ziel.id)}
                                    className="flex items-center gap-1.5 px-2 py-2 rounded-md text-xs font-medium text-slate-700 hover:bg-rose-50 hover:text-rose-700 border border-transparent hover:border-rose-200 transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                                    <ziel.icon className="w-3.5 h-3.5" aria-hidden />
                                    <span className="truncate">{ziel.label}</span>
                                </button>
                            ))}
                        </div>
                    </div>
                )}

                {einordnungsKnoepfe(ordner, spamFaehig > 0).map(art => {
                    const { label, icon: Icon } = EINORDNUNG[art];
                    // Zurück in den Posteingang ist in Spam und Newsletter die Handlung, die dran ist.
                    const haupt = art === 'keinSpam' || art === 'keinNewsletter';
                    return (
                        <Button key={art} variant={haupt ? 'default' : 'outline'} onClick={() => onEinordnen(art)}
                            className={haupt ? HAUPTKNOPF : NEBENKNOPF}>
                            <Icon className="w-4 h-4" />
                            {`${label} (${art === 'spam' ? spamFaehig : anzahl})`}
                        </Button>
                    );
                })}

                {!gesendet && (
                    <Button variant="outline" onClick={onSperren} className={NEBENKNOPF}>
                        <ShieldAlert className="w-4 h-4" />
                        {`Absender sperren (${anzahl})`}
                    </Button>
                )}

                {loeschbar > 0 && <>
                    <div className="h-px bg-slate-200 my-1" />
                    <Button variant="outline" onClick={onLoeschen} title="Taste Entf"
                        className="w-full gap-2 justify-start h-11 border-red-200 text-red-600 hover:bg-red-50 hover:text-red-700 hover:border-red-300">
                        <Trash2 className="w-4 h-4" />
                        {`In Papierkorb (${loeschbar})`}
                    </Button>
                </>}
            </div>

            <Button variant="ghost" size="sm" onClick={onAuswahlAufheben} className="text-slate-500 hover:text-slate-700 mt-2">
                <X className="w-4 h-4 mr-1" />
                Auswahl aufheben
            </Button>
        </div>
    );
}
