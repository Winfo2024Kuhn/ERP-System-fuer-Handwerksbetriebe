import * as React from "react"
import { createPortal } from "react-dom"
import { X } from "lucide-react"

import { cn } from "../../lib/utils"
// Ebenen-Erkennung teilen sich Dialog und Vorschauen (ImageViewer, DocumentPreviewModal).
import { DIALOG_Z_BASIS, FOKUS_SELEKTOR, meldungsBereiche, obersteModaleEbene, sichtbar } from "../../lib/modalEbene"
import { DialogDepth } from "./dialogTiefe"

/** Owned picker portals are linked to their trigger by aria-controls. */
function focusRoots(panel: HTMLElement): HTMLElement[] {
    const roots = [panel];
    for (const trigger of panel.querySelectorAll<HTMLElement>('[aria-controls]')) {
        for (const id of (trigger.getAttribute('aria-controls') ?? '').split(/\s+/)) {
            const popup = document.getElementById(id);
            if (popup && !roots.includes(popup)) roots.push(popup);
        }
    }
    return [...roots, ...meldungsBereiche()];
}
function focusable(panel: HTMLElement): HTMLElement[] {
    const candidates = [panel, ...meldungsBereiche()].flatMap(root => [
        ...(root !== panel ? [root] : []), ...root.querySelectorAll<HTMLElement>(FOKUS_SELEKTOR),
    ]);
    return Array.from(new Set(candidates))
        .filter(element => element.tabIndex >= 0 && !element.matches(':disabled') && sichtbar(element));
}

const Dialog = React.forwardRef<
    HTMLDivElement,
    React.HTMLAttributes<HTMLDivElement> & {
        open?: boolean;
        onOpenChange?: (open: boolean) => void;
        /** `rechts`: volle Höhe am rechten Rand (Seitenpanel, siehe `seiten-panel.tsx`); Klick daneben schließt. */
        ausrichtung?: 'mitte' | 'rechts';
        /**
         * Klick neben das Fenster schließt. Standard: nur beim Seitenpanel. In der Mitte nur für
         * reine Rückfragen ohne Eingaben, bei denen „daneben“ dasselbe heißt wie „Abbrechen“.
         */
        aussenklickSchliesst?: boolean;
    }
>(({ className, open, onOpenChange, ausrichtung = 'mitte', aussenklickSchliesst = ausrichtung === 'rechts', children, ...props }, ref) => {
    const rechts = ausrichtung === 'rechts';
    const depth = React.useContext(DialogDepth);
    const panelRef = React.useRef<HTMLDivElement | null>(null);
    const openerRef = React.useRef<HTMLElement | null>(null);
    const onChangeRef = React.useRef(onOpenChange);
    React.useLayoutEffect(() => { onChangeRef.current = onOpenChange; }, [onOpenChange]);
    // Capture during commit, before a child's autoFocus layout work runs.
    React.useInsertionEffect(() => {
        if (open) openerRef.current = document.activeElement as HTMLElement | null;
    }, [open]);

    React.useLayoutEffect(() => {
        const panel = panelRef.current;
        if (!open || !panel) return;
        const opener = openerRef.current;
        let lastFocus: HTMLElement | null = null;
        let lastDialogFocus: HTMLElement | null = null;
        const belongs = (element: Node | null) => !!element && focusRoots(panel).some(root => root.contains(element));
        const focusInside = () => {
            const target = lastFocus?.isConnected && belongs(lastFocus) && sichtbar(lastFocus)
                ? lastFocus : lastDialogFocus?.isConnected && sichtbar(lastDialogFocus) ? lastDialogFocus : focusable(panel)[0] ?? panel;
            target.focus();
        };
        const onFocus = (event: FocusEvent) => {
            if (obersteModaleEbene() !== panel) return;
            if (belongs(event.target as Node)) {
                lastFocus = event.target as HTMLElement;
                if (!meldungsBereiche().some(root => root.contains(lastFocus))) lastDialogFocus = lastFocus;
            } else focusInside();
        };
        const onKey = (event: KeyboardEvent) => {
            if (event.defaultPrevented || obersteModaleEbene() !== panel) return;
            if (event.key === 'Escape') {
                event.preventDefault(); event.stopPropagation();
                if (meldungsBereiche().some(root => root.contains(event.target as Node))) {
                    // Escape in a notification returns to the unfinished form;
                    // it must never close that form as a side effect.
                    const target = lastDialogFocus?.isConnected && sichtbar(lastDialogFocus) ? lastDialogFocus : focusable(panel)[0] ?? panel;
                    target.focus();
                } else onChangeRef.current?.(false);
            } else if (event.key === 'Tab') {
                // DatePicker manages its own portal navigation and returns to its trigger.
                if (focusRoots(panel).slice(1).some(root => !root.hasAttribute('data-pc-toasts') && root.contains(event.target as Node))) return;
                const elements = focusable(panel);
                const first = elements[0] ?? panel;
                const last = elements.at(-1) ?? panel;
                const lastPanel = elements.filter(element => panel.contains(element)).at(-1);
                const firstNotice = elements.find(element => !panel.contains(element));
                // Notification DOM precedes the portal. Bridge that boundary
                // explicitly; ordinary navigation inside each region stays native.
                if (firstNotice && ((!event.shiftKey && document.activeElement === lastPanel)
                    || (event.shiftKey && document.activeElement === firstNotice))) {
                    event.preventDefault(); (event.shiftKey ? lastPanel ?? panel : firstNotice).focus(); return;
                }
                if (!belongs(document.activeElement) || document.activeElement === panel
                    || (event.shiftKey && document.activeElement === first)
                    || (!event.shiftKey && document.activeElement === last)) {
                    event.preventDefault(); (event.shiftKey ? last : first).focus();
                }
            }
        };
        document.addEventListener('focusin', onFocus);
        document.addEventListener('keydown', onKey);
        if (obersteModaleEbene() === panel) {
            if (belongs(document.activeElement)) { lastFocus = document.activeElement as HTMLElement; lastDialogFocus = lastFocus; }
            else focusInside();
        }
        return () => {
            document.removeEventListener('focusin', onFocus);
            document.removeEventListener('keydown', onKey);
            // Wait until React has removed portals; never steal focus from a newer modal.
            queueMicrotask(() => {
                const top = obersteModaleEbene(panel);
                if (opener?.isConnected && (!top || focusRoots(top).some(root => root.contains(opener)))) opener.focus();
            });
        };
    }, [open]);
    if (!open) return null;

    return createPortal(
        <>
            {/* Backdrop */}
            <div
                className={cn("fixed inset-0 z-50", rechts ? "bg-slate-900/20" : "bg-black/50 backdrop-blur-sm")}
                style={{ zIndex: DIALOG_Z_BASIS + depth }}
                // Kein Klick hier: Der Container darüber liegt auf der ganzen Fläche.
            />
            {/* Dialog Container */}
            <div
                className={cn("fixed inset-0 z-50 flex", rechts ? "justify-end" : "items-center justify-center p-4")}
                style={{ zIndex: DIALOG_Z_BASIS + depth }}
                data-testid={rechts ? "seiten-panel-daneben" : undefined}
                onClick={aussenklickSchliesst ? (event) => { if (event.target === event.currentTarget) onOpenChange?.(false) } : undefined}
            >
                <div
                    ref={element => {
                        panelRef.current = element;
                        if (typeof ref === 'function') ref(element);
                        else if (ref) ref.current = element;
                    }}
                    tabIndex={-1}
                    role="dialog"
                    aria-modal="true"
                    data-ausrichtung={ausrichtung}
                    className={cn(
                        "relative z-50 bg-white shadow-2xl border-slate-200 flex flex-col",
                        rechts
                            ? "h-full w-full max-w-md rounded-l-2xl border-l"
                            : "p-6 rounded-2xl border max-h-[calc(100vh-2rem)]",
                        className
                    )}
                    {...props}
                >
                    <DialogDepth.Provider value={depth + 1}>{children}</DialogDepth.Provider>
                    <button
                        type="button"
                        title="Schließen"
                        className="absolute right-4 top-4 p-1.5 rounded-full bg-slate-100 opacity-70 transition-[color,background-color,opacity] hover:opacity-100 hover:bg-rose-100 hover:text-rose-600 focus:outline-none focus:ring-2 focus:ring-rose-500 max-sm:right-1 max-sm:top-1 max-sm:p-3.5"
                        onClick={() => onOpenChange?.(false)}
                    >
                        <X aria-hidden="true" className="h-4 w-4" />
                        <span className="sr-only">Fenster schließen</span>
                    </button>
                </div>
            </div>
        </>,
        document.body
    )
})
Dialog.displayName = "Dialog"

const DialogContent = React.forwardRef<
    HTMLDivElement,
    React.HTMLAttributes<HTMLDivElement>
>(({ className, ...props }, ref) => (
    <div ref={ref} className={cn("flex flex-col gap-4 w-full flex-1 min-h-0", className)} {...props} />
))
DialogContent.displayName = "DialogContent"

const DialogHeader = ({
    className,
    ...props
}: React.HTMLAttributes<HTMLDivElement>) => (
    <div
        className={cn(
            "flex flex-col space-y-1.5 text-center sm:text-left flex-shrink-0",
            className
        )}
        {...props}
    />
)
DialogHeader.displayName = "DialogHeader"

const DialogFooter = ({
    className,
    ...props
}: React.HTMLAttributes<HTMLDivElement>) => (
    <div
        className={cn(
            "flex flex-col-reverse sm:flex-row sm:justify-end sm:space-x-2 flex-shrink-0",
            className
        )}
        {...props}
    />
)
DialogFooter.displayName = "DialogFooter"

const DialogTitle = React.forwardRef<
    HTMLParagraphElement,
    React.HTMLAttributes<HTMLHeadingElement>
>(({ className, ...props }, ref) => (
    <h3
        ref={ref}
        className={cn(
            "text-lg font-semibold leading-none tracking-tight",
            className
        )}
        {...props}
    />
))
DialogTitle.displayName = "DialogTitle"

const DialogDescription = React.forwardRef<
    HTMLParagraphElement,
    React.HTMLAttributes<HTMLParagraphElement>
>(({ className, ...props }, ref) => (
    <p
        ref={ref}
        className={cn("text-sm text-slate-500", className)}
        {...props}
    />
))
DialogDescription.displayName = "DialogDescription"

/**
 * Für Dialoge, die aus einer eigenen, höheren Ebene heraus geöffnet werden
 * (z. B. dem Anruf-Fenster mit z-index 70): Jeder Dialog darin liegt über
 * `ueberZIndex`, statt dahinter zu verschwinden.
 */
const DialogEbene = ({ ueberZIndex, children }: { ueberZIndex: number; children: React.ReactNode }) => {
    const depth = React.useContext(DialogDepth);
    return <DialogDepth.Provider value={Math.max(depth, ueberZIndex - DIALOG_Z_BASIS + 1)}>{children}</DialogDepth.Provider>;
}
DialogEbene.displayName = "DialogEbene"

export {
    Dialog,
    DialogEbene,
    DialogContent,
    DialogHeader,
    DialogFooter,
    DialogTitle,
    DialogDescription,
}
