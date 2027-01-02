/* eslint-disable react-refresh/only-export-components */
import React, { createContext, useContext, useState, useCallback, useRef, useId } from 'react';
import { AlertTriangle, Trash2, HelpCircle } from 'lucide-react';

// --- Types ---
type ConfirmVariant = 'danger' | 'warning' | 'info' | 'fehlschlag';

export interface ConfirmOptions {
    title?: string;
    message: string;
    confirmLabel?: string;
    cancelLabel?: string;
    variant?: ConfirmVariant;
    /** Welcher Knopf beim Öffnen den Fokus hat. „abbrechen“ für Rückfragen, bei denen Enter nichts überschreiben soll. */
    standardFokus?: 'bestaetigen' | 'abbrechen';
    /** Warndreieck statt Papierkorb: für `danger`-Rückfragen, bei denen nichts gelöscht wird. */
    loeschtNichts?: boolean;
}

interface ConfirmDialogState extends ConfirmOptions {
    open: boolean;
}

interface ConfirmContextValue {
    confirm: (options: ConfirmOptions) => Promise<boolean>;
}

// --- Context ---
const ConfirmContext = createContext<ConfirmContextValue | null>(null);

// --- Hook ---
export function useConfirm() {
    const ctx = useContext(ConfirmContext);
    if (!ctx) throw new Error('useConfirm must be used within a ConfirmProvider');
    return ctx.confirm;
}

// --- Styling maps ---
const GEFAHR_OHNE_LOESCHEN = (
    <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-red-100">
        <AlertTriangle className="h-6 w-6 text-red-600" />
    </div>
);

const iconMap: Record<ConfirmVariant, React.ReactNode> = {
    danger: (
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-red-100">
            <Trash2 className="h-6 w-6 text-red-600" />
        </div>
    ),
    warning: (
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-amber-100">
            <AlertTriangle className="h-6 w-6 text-amber-600" />
        </div>
    ),
    info: (
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-sky-100">
            <HelpCircle className="h-6 w-6 text-sky-600" />
        </div>
    ),
    // Task 8c: fuer Bestaetigungen, die einen bereits eingetretenen Fehlschlag
    // melden (z.B. "Ihre Aenderungen wurden nicht uebernommen") statt eine
    // harmlose Frage zu stellen -- 'info' liefert dafuer zwar den geforderten
    // rose-Knopf, aber ein freundliches blaues Fragezeichen (HelpCircle in
    // sky-100/sky-600), was fuer einen Fehlschlag die falsche Semantik ist
    // (Design-Review Abschnitt 7-2/8-1). Icon amber wie ueberall sonst im
    // Design-System (siehe warning-Variante und Modals.tsx
    // "Ungespeicherte Aenderungen"), Knopf rose wie 'info' -- genau der
    // amber-Icon+rose-Knopf-Verbund, den der Review vorgeschlagen hat.
    fehlschlag: (
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-amber-100">
            <AlertTriangle className="h-6 w-6 text-amber-600" />
        </div>
    ),
};

const confirmBtnMap: Record<ConfirmVariant, string> = {
    danger: 'bg-red-600 hover:bg-red-700 focus:ring-red-500 text-white',
    warning: 'bg-amber-500 hover:bg-amber-600 focus:ring-amber-400 text-white',
    info: 'bg-rose-600 hover:bg-rose-700 focus:ring-rose-500 text-white',
    fehlschlag: 'bg-rose-600 hover:bg-rose-700 focus:ring-rose-500 text-white',
};

// --- Provider ---
export function ConfirmProvider({ children }: { children: React.ReactNode }) {
    const [dialog, setDialog] = useState<ConfirmDialogState>({
        open: false,
        message: '',
    });

    const resolveRef = useRef<((value: boolean) => void) | null>(null);

    const confirm = useCallback((options: ConfirmOptions): Promise<boolean> => {
        return new Promise(resolve => {
            resolveRef.current = resolve;
            setDialog({ open: true, ...options });
        });
    }, []);

    const handleConfirm = () => {
        setDialog(prev => ({ ...prev, open: false }));
        resolveRef.current?.(true);
        resolveRef.current = null;
    };

    const handleCancel = () => {
        setDialog(prev => ({ ...prev, open: false }));
        resolveRef.current?.(false);
        resolveRef.current = null;
    };

    const variant = dialog.variant || 'danger';
    // Task 8a: role="dialog" + aria-labelledby fehlten bisher komplett --
    // Screenreader sahen ueberhaupt keinen Dialog, und der globale
    // Toast-Umzug bei offenem Dialog (siehe toast.tsx, sucht per
    // document.querySelector('[role="dialog"]')) griff hier nicht: ein
    // Fehler-Toast waehrend dieser Bestaetigung offen stand, blieb faelschlich
    // unten rechts stehen. title ist optional (ConfirmOptions) -- ohne Titel
    // gibt es keine ID zum Verlinken, darum aria-label mit der Nachricht als
    // Ersatz, statt den Dialog unbenannt zu lassen.
    //
    // Task 8c Nachtrag (Code-Review): titelId war eine feste String-Literal-ID
    // ('confirm-dialog-titel') -- stehen zwei ConfirmProvider gleichzeitig im
    // DOM (z.B. zwei unabhaengige Bestaetigungen auf derselben Seite), tragen
    // beide h3-Elemente dieselbe id. Eine ID-basierte Suche/Zuordnung
    // (aria-labelledby, aber auch getElementById) trifft dann immer nur das
    // ERSTE Element im Dokument, unabhaengig davon, zu welchem Dialog es
    // eigentlich gehoert -- ein Screenreader wuerde dem zweiten Dialog den
    // Titel des ersten vorlesen. useId() liefert pro Komponenten-INSTANZ eine
    // eindeutige, stabile ID.
    const generierteId = useId();
    const titelId = `confirm-dialog-titel-${generierteId}`;

    return (
        <ConfirmContext.Provider value={{ confirm }}>
            {children}

            {dialog.open && (
                <>
                    {/* Backdrop */}
                    <div
                        className="fixed inset-0 z-[10000] bg-black/40 backdrop-blur-sm transition-opacity"
                        onClick={handleCancel}
                    />
                    {/* Dialog */}
                    {/* z-index zusätzlich inline: die Fokusführung der Dialoge (obersteModaleEbene) liest ihn per getComputedStyle. */}
                    <div className="fixed inset-0 z-[10001] flex items-center justify-center p-4" style={{ zIndex: 10001 }}>
                        <div
                            role="dialog"
                            aria-modal="true"
                            aria-labelledby={dialog.title ? titelId : undefined}
                            aria-label={dialog.title ? undefined : dialog.message}
                            className="bg-white rounded-2xl shadow-2xl border border-slate-200 w-full max-w-md p-6 animate-in fade-in zoom-in-95 duration-200"
                        >
                            <div className="flex flex-col items-center text-center gap-4">
                                {variant === 'danger' && dialog.loeschtNichts ? GEFAHR_OHNE_LOESCHEN : iconMap[variant]}

                                <div>
                                    {dialog.title && (
                                        <h3 id={titelId} className="text-lg font-semibold text-slate-900 mb-1">
                                            {dialog.title}
                                        </h3>
                                    )}
                                    <p className="text-sm text-slate-600 whitespace-pre-line">
                                        {dialog.message}
                                    </p>
                                </div>

                                {/* Beide Knöpfe gleich breit; ein längerer Text bekommt mehr Platz, statt umzubrechen.
                                    Passen sie nicht nebeneinander, stehen sie untereinander. */}
                                <div className="flex flex-wrap gap-3 w-full mt-2">
                                    <button
                                        onClick={handleCancel}
                                        autoFocus={dialog.standardFokus === 'abbrechen'}
                                        className="flex-1 min-w-fit px-4 py-2.5 text-sm font-medium rounded-xl border border-slate-200 text-slate-700 bg-white hover:bg-slate-50 transition-colors focus:outline-none focus:ring-2 focus:ring-slate-300"
                                    >
                                        {dialog.cancelLabel || 'Abbrechen'}
                                    </button>
                                    <button
                                        onClick={handleConfirm}
                                        autoFocus={dialog.standardFokus !== 'abbrechen'}
                                        className={`flex-1 min-w-fit px-4 py-2.5 text-sm font-medium rounded-xl transition-colors focus:outline-none focus:ring-2 ${confirmBtnMap[variant]}`}
                                    >
                                        {dialog.confirmLabel || 'Bestätigen'}
                                    </button>
                                </div>
                            </div>
                        </div>
                    </div>
                </>
            )}
        </ConfirmContext.Provider>
    );
}
