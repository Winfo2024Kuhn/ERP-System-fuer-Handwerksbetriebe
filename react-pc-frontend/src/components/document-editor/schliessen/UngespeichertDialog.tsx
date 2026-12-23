import { useId } from 'react';
import { AlertTriangle } from 'lucide-react';
import { Button } from '../../ui/button';

interface UngespeichertDialogProps {
    /** false: Das Dokument wird gerade nur gelesen, Speichern geht nicht. */
    speicherbar: boolean;
    onCancel: () => void;
    onDiscard: () => void;
    onSaveAndClose: () => void;
}

/** Rückfrage beim Schließen mit offenen Änderungen. Festgeschriebene Dokumente zeigen sie nie. */
export function UngespeichertDialog({ speicherbar, onCancel, onDiscard, onSaveAndClose }: UngespeichertDialogProps) {
    const titelId = useId();
    const textId = useId();
    return (
        <div className="fixed inset-0 z-[70] bg-black/40 backdrop-blur-sm flex items-center justify-center p-4">
            <div role="dialog" aria-modal="true" aria-labelledby={titelId} aria-describedby={textId}
                className="bg-white rounded-2xl p-6 max-w-md shadow-2xl border border-slate-100">
                <div className="flex items-center gap-3 mb-4">
                    <div className="p-2.5 bg-amber-50 rounded-xl flex-shrink-0">
                        <AlertTriangle className="w-5 h-5 text-amber-500" aria-hidden="true" />
                    </div>
                    <div>
                        <h3 id={titelId} className="text-base font-bold text-slate-900">Ungespeicherte Änderungen</h3>
                        <p className="text-xs text-slate-500 mt-0.5">
                            Das Dokument enthält noch nicht gespeicherte Änderungen.
                        </p>
                    </div>
                </div>
                <p id={textId} className="text-sm text-slate-600 mb-6 leading-relaxed">
                    {speicherbar
                        ? 'Möchtest du die Änderungen speichern, bevor du den Editor verlässt?'
                        : 'Speichern geht nicht, weil du das Dokument gerade nicht bearbeitest. Geh zurück und klick oben auf „Bearbeiten“, sobald es frei ist. Schließt du jetzt, sind die Änderungen weg.'}
                </p>
                <div className="flex gap-2.5">
                    <Button variant="outline" onClick={onCancel} className="flex-1 border-slate-200 text-slate-600">
                        {speicherbar ? 'Abbrechen' : 'Zurück zum Dokument'}
                    </Button>
                    <Button variant="outline" onClick={onDiscard} className="flex-1 text-rose-600 border-rose-200 hover:bg-rose-50">
                        {speicherbar ? 'Nicht speichern' : 'Änderungen verwerfen'}
                    </Button>
                    {speicherbar && (
                        <Button onClick={onSaveAndClose} className="flex-1 bg-rose-600 hover:bg-rose-700 text-white shadow-sm">
                            Speichern & Schließen
                        </Button>
                    )}
                </div>
            </div>
        </div>
    );
}
