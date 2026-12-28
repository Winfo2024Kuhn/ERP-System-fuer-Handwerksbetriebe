import { useState } from 'react';
import { Plus, StickyNote, Trash2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import type { MitarbeiterNotizenDaten } from './useMitarbeiterAkte';

const zeitpunkt = (wert: string) => {
    const d = new Date(wert);
    return `${d.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })} ${d.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' })}`;
};

interface Props {
    mitarbeiterId: number;
    daten: MitarbeiterNotizenDaten;
    /** Anlegen und löschen nur Admins; ansehen darf jeder. */
    darfAendern: boolean;
}

/** Reiter „Notizen“ am Mitarbeiter: Liste, für Admins auch Löschen und der Dialog „Neue Notiz“. */
export function NotizenReiter({ mitarbeiterId, daten, darfAendern }: Props) {
    const { notizen, entwurf, setEntwurf, anlegen, loeschen } = daten;
    const [dialogOffen, setDialogOffen] = useState(false);

    const speichern = async () => {
        if (await anlegen(mitarbeiterId)) setDialogOffen(false);
    };

    return (
        <div className="space-y-4">
            <div className="flex justify-between items-center border-b pb-4">
                <h3 className="text-lg font-semibold flex items-center gap-2">
                    <StickyNote className="w-5 h-5 text-rose-600" />
                    Notizen
                </h3>
                {darfAendern && (
                    <Button onClick={() => setDialogOffen(true)} className="bg-rose-600 text-white hover:bg-rose-700">
                        <Plus className="w-4 h-4 mr-2" /> Neue Notiz
                    </Button>
                )}
            </div>

            {notizen.length === 0 ? (
                <div className="text-center py-12 text-slate-500 bg-slate-50 rounded-lg border border-dashed border-slate-200">
                    <StickyNote className="w-12 h-12 mx-auto mb-3 text-slate-300" />
                    <p>Keine Notizen vorhanden</p>
                </div>
            ) : (
                <div className="space-y-3">
                    {notizen.map((notiz) => (
                        <div key={notiz.id} className="p-4 bg-white border border-slate-200 rounded-lg shadow-sm relative group">
                            <div className="flex justify-between items-start mb-2">
                                <p className="text-xs text-slate-500">{zeitpunkt(notiz.erstelltAm)}</p>
                                {darfAendern && (
                                    <button
                                        type="button"
                                        onClick={() => void loeschen(notiz.id, mitarbeiterId)}
                                        aria-label="Notiz löschen"
                                        title="Notiz löschen"
                                        className="text-slate-400 hover:text-rose-600 opacity-0 group-hover:opacity-100 focus-visible:opacity-100 transition-opacity"
                                    >
                                        <Trash2 className="w-4 h-4" />
                                    </button>
                                )}
                            </div>
                            <p className="text-slate-800 whitespace-pre-wrap text-sm break-words">{notiz.inhalt}</p>
                        </div>
                    ))}
                </div>
            )}

            <Dialog open={dialogOffen} onOpenChange={setDialogOffen}>
                <DialogContent>
                    <DialogHeader>
                        <DialogTitle>Neue Notiz</DialogTitle>
                    </DialogHeader>
                    <div className="py-4">
                        <textarea
                            value={entwurf}
                            onChange={e => setEntwurf(e.target.value)}
                            className="w-full h-32 p-3 border border-slate-200 rounded-md focus:ring-2 focus:ring-rose-500 focus:outline-none"
                            placeholder="Notiz eingeben..."
                        />
                    </div>
                    <DialogFooter>
                        <Button variant="outline" onClick={() => setDialogOffen(false)}>Abbrechen</Button>
                        <Button onClick={() => void speichern()} className="bg-rose-600 text-white hover:bg-rose-700">Speichern</Button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>
        </div>
    );
}
