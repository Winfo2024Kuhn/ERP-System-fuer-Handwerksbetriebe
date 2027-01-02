import { AlertCircle, CheckCircle, Eye, RefreshCw, X } from "lucide-react";
import { Button } from "./ui/button";
import { cn } from "../lib/utils";
import type { LieferantDokument } from "../types";
import { ZeugnisAnsicht } from "../features/zeugnisse/ZeugnisAnsicht";
import { useDokumentSperre } from "../features/lieferanten/dokument/useDokumentSperre";
import { DokumentSperrLeiste } from "../features/lieferanten/dokument/DokumentSperrLeiste";
import { useDokumentVorschau } from "../features/lieferanten/dokument/useDokumentVorschau";
import { DokumentVorschau } from "../features/lieferanten/dokument/DokumentVorschau";
import { useDokumentFormular } from "../features/lieferanten/dokument/useDokumentFormular";
import { useDokumentZuordnung } from "../features/lieferanten/dokument/useDokumentZuordnung";
import { useDokumentSpeichern, type GespeichertInfo } from "../features/lieferanten/dokument/useDokumentSpeichern";
import { berechne } from "../features/lieferanten/dokument/dokumentFormular";
import { DokumentDateiKopf } from "../features/lieferanten/dokument/DokumentDateiKopf";
import { GrunddatenAbschnitt } from "../features/lieferanten/dokument/GrunddatenAbschnitt";
import { BetragAbschnitt } from "../features/lieferanten/dokument/BetragAbschnitt";
import { ZahlungAbschnitt } from "../features/lieferanten/dokument/ZahlungAbschnitt";
import { BezahltAbschnitt } from "../features/lieferanten/dokument/BezahltAbschnitt";
import { ZuordnungAbschnitt } from "../features/lieferanten/dokument/ZuordnungAbschnitt";

interface LieferantDokumentModalProps {
    isOpen: boolean;
    onClose: () => void;
    dokument: LieferantDokument | null;
    lieferantId: number | string;
    /** Nach dem Speichern; bei geänderter Zuordnung lädt der Aufrufer seine Liste neu. */
    onSave?: (updated: LieferantDokument, info: GespeichertInfo) => void;
    /**
     * Öffnet das große Zuordnungsfenster mit der Aufteilung nach Positionen.
     * Ohne diese Prop gibt es den Knopf im Abschnitt „Zuordnung“ nicht.
     */
    onNachPositionen?: (dokument: LieferantDokument) => void;
    /** Hochzählen, wenn die Aufteilung außerhalb gespeichert wurde: Der Abschnitt „Zuordnung“ lädt neu, auch bei gleichen Beträgen. */
    zuordnungStand?: number;
    /** Über einen Link geöffnet (Glocke): gleich zum Hinweis „Neu aufteilen“ rollen, wenn es ihn gibt. */
    verlinkt?: boolean;
}

/**
 * Dialog „Dokument bearbeiten“ eines Lieferanten-Belegs: links das PDF, rechts jede
 * Angabe genau einmal (Teile in `features/lieferanten/dokument/`). Ein „Speichern“
 * sichert Angaben und Zuordnung.
 */
export default function LieferantDokumentModal({ isOpen, onClose, dokument, lieferantId, onSave, onNachPositionen, zuordnungStand = 0, verlinkt }: LieferantDokumentModalProps) {
    const sperre = useDokumentSperre(isOpen && dokument ? dokument.id : null);
    const { formGesperrt } = sperre;
    const vorschau = useDokumentVorschau(isOpen, dokument?.id, lieferantId);
    const { formular, setFormular, fehler, setFehler } = useDokumentFormular(isOpen, dokument);

    const istRechnung = formular.typ === "RECHNUNG" || formular.typ === "GUTSCHRIFT";
    const istZeugnis = formular.typ === "WERKSTOFFZEUGNIS";
    const sicht = { betraege: formular.typ !== "LIEFERSCHEIN" && !istZeugnis, zahlung: istRechnung };
    const netto = berechne(formular).netto ?? dokument?.geschaeftsdaten?.betragNetto ?? 0;

    const zuordnungAktiv = isOpen && dokument != null && dokument.typ !== "WERKSTOFFZEUGNIS";
    const zuordnung = useDokumentZuordnung({
        dokumentId: dokument?.id ?? 0,
        netto,
        gutschrift: formular.typ === "GUTSCHRIFT",
        aktiv: zuordnungAktiv,
        // Neue Zuordnung von außen (großes Zuordnungsfenster): neu laden.
        neuLadenSchluessel: `${zuordnungStand}|${JSON.stringify(dokument?.projektAnteile ?? [])}`,
    });

    // Schließen gibt die Sperre AKTIV frei; der Dialog bleibt beim Aufrufer eingebunden.
    const schliessen = () => {
        void sperre.lock.freigeben();
        onClose();
    };
    const { speichern, laeuft, fehlerText } = useDokumentSpeichern({
        dokument, formular, sicht, zuordnung: zuordnungAktiv ? zuordnung : null, setFehler, onGespeichert: onSave, schliessen,
    });

    if (!isOpen || !dokument) return null;
    const abschnittProps = { formular, setFormular, gesperrt: formGesperrt, fehler };

    return (
        <>
            <div className="fixed inset-0 z-50 bg-black/60 backdrop-blur-sm" onClick={schliessen} />
            <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
                <div
                    role="dialog"
                    aria-modal="true"
                    aria-labelledby="lieferant-dokument-modal-titel"
                    className={cn(
                        "relative flex flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-2xl",
                        vorschau.showPdf ? "h-[90vh] w-[95vw] max-w-[1600px]" : "max-h-[90vh] w-full max-w-xl"
                    )}
                    onClick={(e) => e.stopPropagation()}
                >
                    <button
                        className="absolute right-4 top-4 z-10 rounded-full border border-slate-200 bg-white/90 p-2 opacity-80 shadow-sm transition-colors hover:border-rose-200 hover:bg-rose-50 hover:text-rose-600 hover:opacity-100"
                        onClick={schliessen}
                        aria-label="Schließen"
                    >
                        <X className="h-4 w-4" />
                    </button>

                    <div className="flex shrink-0 items-center justify-between border-b border-slate-200 bg-white px-6 py-4">
                        <div className="flex items-center gap-4">
                            <h2 id="lieferant-dokument-modal-titel" className="text-lg font-semibold text-slate-900">Dokument bearbeiten</h2>
                            {vorschau.showPdf && <span className="text-sm text-slate-500">PDF-Vorschau</span>}
                        </div>
                        <button
                            onClick={() => vorschau.setShowPdf(!vorschau.showPdf)}
                            className={cn(
                                "mr-10 flex items-center gap-2 rounded-full px-4 py-2 text-sm font-medium transition-colors",
                                vorschau.showPdf ? "bg-rose-100 text-rose-700 hover:bg-rose-200" : "bg-slate-100 text-slate-600 hover:bg-slate-200"
                            )}
                        >
                            <Eye className="h-4 w-4" />
                            {vorschau.showPdf ? "Vorschau aktiv" : "Vorschau anzeigen"}
                        </button>
                    </div>

                    <DokumentSperrLeiste sperre={sperre} />

                    <div className="flex min-h-0 flex-1 overflow-hidden">
                        {vorschau.showPdf && <DokumentVorschau pdfBlobUrl={vorschau.pdfBlobUrl} pdfFehler={vorschau.pdfFehler} dokument={dokument} />}

                        <div className={cn("flex flex-col bg-white", vorschau.showPdf ? "w-[440px] shrink-0 border-l border-slate-200" : "min-h-0 flex-1")}>
                            <div className="flex-1 space-y-5 divide-y divide-slate-100 overflow-y-auto p-6 [&>*+*]:pt-5">
                                <div className="space-y-4">
                                    <DokumentDateiKopf dokument={dokument} />
                                    <GrunddatenAbschnitt {...abschnittProps} />
                                </div>
                                {sicht.betraege && <BetragAbschnitt {...abschnittProps} />}
                                {sicht.zahlung && <ZahlungAbschnitt {...abschnittProps} />}
                                {sicht.zahlung && (
                                    <BezahltAbschnitt
                                        {...abschnittProps}
                                        automatischErkannt={dokument.geschaeftsdaten?.bereitsGezahlt === true}
                                        gespeicherteZahlungsart={dokument.geschaeftsdaten?.zahlungsart}
                                    />
                                )}
                                {dokument.typ === "WERKSTOFFZEUGNIS" && <ZeugnisAnsicht dokumentId={dokument.id} gesperrt={formGesperrt} />}
                                {zuordnungAktiv && (
                                    <ZuordnungAbschnitt
                                        zuordnung={zuordnung}
                                        gesperrt={formGesperrt}
                                        onNachPositionen={onNachPositionen ? () => onNachPositionen(dokument) : undefined}
                                        zumHinweis={verlinkt}
                                    />
                                )}
                                {dokument.verknuepfteDokumente.length > 0 && (
                                    <div className="text-sm">
                                        <p className="mb-1 font-medium text-slate-700">Verknüpft mit:</p>
                                        <div className="flex flex-wrap gap-2">
                                            {dokument.verknuepfteDokumente.map(v => (
                                                <span key={v.id} className="rounded bg-slate-100 px-2 py-0.5 text-slate-700">{v.dokumentNummer || `#${v.id}`}</span>
                                            ))}
                                        </div>
                                    </div>
                                )}
                            </div>

                            {fehlerText && (
                                <div className="mx-6 mb-4 flex items-center gap-2 rounded-lg border border-red-100 bg-red-50 p-3 text-sm text-red-600">
                                    <AlertCircle className="h-4 w-4 shrink-0" />
                                    <span>{fehlerText}</span>
                                </div>
                            )}

                            <div className="flex shrink-0 justify-end gap-3 border-t border-slate-200 bg-slate-50 px-6 py-4">
                                <Button variant="outline" onClick={schliessen} disabled={laeuft}>Abbrechen</Button>
                                <Button onClick={() => void speichern()} disabled={laeuft || formGesperrt}
                                    title={formGesperrt ? sperre.gesperrtTooltip : undefined}>
                                    {laeuft
                                        ? <><RefreshCw className="mr-2 h-4 w-4 motion-safe:animate-spin" />Speichere …</>
                                        : <><CheckCircle className="mr-2 h-4 w-4" />Speichern</>}
                                </Button>
                            </div>
                        </div>
                    </div>
                </div>
            </div>
        </>
    );
}
