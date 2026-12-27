import { Eye, Loader2, LockKeyhole, LockOpen } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { monatsName } from '../../lib/datum';

interface Props {
    monat: number;
    jahr: number;
    mitarbeiterName: string;
    istAdmin: boolean;
    /** Darf der Benutzer den Monat wieder öffnen? `null` = wird noch geprüft. */
    abschlussRecht: boolean | null;
    laeuft: boolean;
    onAbbrechen: () => void;
    onAnsehen: () => void;
    onZuruecksetzen: () => void;
}

function erklaerung(abschlussRecht: boolean | null, istAdmin: boolean): string {
    if (abschlussRecht === null) return 'Die bestehenden Buchungen kannst du im Nur-Lese-Modus ansehen.';
    if (abschlussRecht) return 'Um Buchungen zu bearbeiten, setz bitte den Monatsabschluss zurück. Alternativ kannst du die bestehenden Buchungen im Nur-Lese-Modus ansehen.';
    const grund = istAdmin ? 'Zum Zurücksetzen muss dein Benutzer mit einem aktiven Mitarbeiter verknüpft sein.' : 'Zurücksetzen können ihn nur Administratoren.';
    return `${grund} Die bestehenden Buchungen kannst du im Nur-Lese-Modus ansehen.`;
}

/** Hinweis beim Öffnen eines Tages in einem abgeschlossenen Monat: ansehen oder wieder öffnen. */
export function MonatFestgeschriebenDialog(props: Props) {
    const { monat, jahr, mitarbeiterName, istAdmin, abschlussRecht, laeuft, onAbbrechen, onAnsehen, onZuruecksetzen } = props;
    return (
        <div className="fixed inset-0 bg-black/60 backdrop-blur-sm z-50 flex items-center justify-center p-4">
            <div role="dialog" aria-modal="true" aria-label="Monatsabschluss ist festgeschrieben" className="bg-white rounded-xl shadow-2xl w-full max-w-lg overflow-hidden border border-slate-200 animate-in fade-in zoom-in-95 duration-150">
                <div className="p-6">
                    <div className="flex items-start gap-4">
                        <div className="p-3 bg-amber-100 text-amber-700 rounded-xl flex-shrink-0">
                            <LockKeyhole className="w-6 h-6" />
                        </div>
                        <div className="flex-1">
                            <h3 className="text-lg font-bold text-slate-900">Monatsabschluss ist festgeschrieben</h3>
                            <p className="text-sm text-slate-600 mt-2">
                                Der Monat <span className="font-semibold text-slate-800">{monatsName(monat)} {jahr}</span> ist für {mitarbeiterName} bereits abgeschlossen und festgeschrieben. In abgeschlossenen Monaten können keine Zeiten geändert oder neu erfasst werden.
                            </p>
                            <p className="text-xs text-slate-500 mt-2">{erklaerung(abschlussRecht, istAdmin)}</p>
                        </div>
                    </div>
                </div>
                <div className="bg-slate-50 px-6 py-4 border-t border-slate-200 flex flex-wrap items-center justify-end gap-2">
                    <Button variant="outline" onClick={onAbbrechen} disabled={laeuft}>
                        Abbrechen
                    </Button>
                    <Button variant="outline" className="border-slate-300 text-slate-700 hover:bg-slate-100" onClick={onAnsehen} disabled={laeuft}>
                        <Eye className="w-4 h-4 mr-1.5" />
                        Nur ansehen
                    </Button>
                    {abschlussRecht === true && (
                        <Button className="bg-rose-600 hover:bg-rose-700 text-white" onClick={onZuruecksetzen} disabled={laeuft}>
                            {laeuft
                                ? <><Loader2 className="w-4 h-4 mr-1.5 animate-spin" />Wird zurückgesetzt…</>
                                : <><LockOpen className="w-4 h-4 mr-1.5" />Monatsabschluss zurücksetzen</>}
                        </Button>
                    )}
                </div>
            </div>
        </div>
    );
}
