import { useId, useRef, useState } from 'react';
import { ExternalLink, Eye, Loader2, Mail, Paperclip, Send } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { AiButton } from '../../../components/ui/ai-button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Dialog, DialogTitle } from '../../../components/ui/dialog';
import { baueKiBezug } from '../../email/ki/kiBezug';
import { TEXT_VERBESSERN_BESTELLUNG_INFO } from '../../email/ki/kiInfoTexte';
import { RueckgaengigKnopf } from '../../email/ki/RueckgaengigKnopf';
import { KI_SCHREIBT_NOCH } from '../../email/compose/emailComposeAnzeige';
import { useKiText } from '../../email/ki/useKiText';
import { MailNachrichtFeld } from '../../email/editor/MailNachrichtFeld';
import { BestellAnhaengeBereich } from './BestellAnhaengeBereich';
import { BestellAnhangVorschau } from './BestellAnhangVorschau';
import { BestellungEmailFelder } from './BestellungEmailFelder';
import { useBestellungAnhaenge } from './useBestellungAnhaenge';
import { useBestellungEmailFormular } from './useBestellungEmailFormular';
import { useBestellungVersand } from './useBestellungVersand';

interface BestellungEmailModalProps {
    isOpen: boolean;
    onClose: () => void;
    lieferantId: number;
    lieferantName: string;
    onSuccess: () => void;
}

/**
 * Fenster „Bestellung an <Lieferant> senden“: Bestell-PDF hängt automatisch an,
 * dazu Empfänger, Nachricht mit KI-Hilfe und zusätzliche Anhänge.
 * Noch nicht freigegeben (`BESTELLANFRAGE_PER_EMAIL_AKTIV` in `lib/freigaben.ts`).
 */
export function BestellungEmailModal({ isOpen, onClose, lieferantId, lieferantName, onSuccess }: BestellungEmailModalProps) {
    const editorRef = useRef<HTMLDivElement>(null);
    const titelId = useId();
    const hinweisId = useId();
    const pdfPreviewUrl = `/api/bestellungen/lieferant/${lieferantId}/pdf`;

    const formular = useBestellungEmailFormular({ isOpen, lieferantId, lieferantName, editorRef });
    const anhaenge = useBestellungAnhaenge();
    const ki = useKiText({
        editorRef, body: formular.body, signatur: formular.signature, onGeaendert: formular.setBody,
        bezug: baueKiBezug({
            lieferantId,
            adressen: [formular.showCustomRecipient ? formular.customRecipient : formular.recipient, formular.cc, formular.ccManual],
        }),
    });
    const versand = useBestellungVersand({
        lieferantId, lieferantName, pdfUrl: pdfPreviewUrl, editorRef, formular,
        anhaenge: anhaenge.dateien, onSuccess, onClose,
    });

    // Formular zurücksetzen, sobald der Dialog (für einen anderen Lieferanten)
    // aufgeht. `null` als Startwert, damit das auch beim ersten Rendern greift.
    const [vorher, setVorher] = useState<{ isOpen: boolean; lieferantId: number; lieferantName: string } | null>(null);
    if (vorher === null || vorher.isOpen !== isOpen || vorher.lieferantId !== lieferantId || vorher.lieferantName !== lieferantName) {
        setVorher({ isOpen, lieferantId, lieferantName });
        if (isOpen) {
            formular.zuruecksetzen(lieferantName);
            versand.zuruecksetzen();
            ki.zuruecksetzen();
            anhaenge.zuruecksetzen();
        }
    }

    if (!isOpen) return null;

    const { sending } = versand;
    const ohneEmpfaenger = !formular.recipient && !formular.customRecipient;
    const sendenHinweis = sending ? null : ki.laeuft ? KI_SCHREIBT_NOCH : ohneEmpfaenger ? 'Bitte Empfänger angeben.' : null;

    return (
        <Dialog
            open
            onOpenChange={offen => { if (!offen && !sending) onClose(); }}
            aria-labelledby={titelId}
            className="w-full max-w-5xl h-[90vh] p-0 overflow-hidden"
        >
            <div className="flex items-center justify-between gap-4 pl-6 pr-16 py-4 border-b border-slate-200 bg-rose-50 shrink-0">
                <div className="flex items-center gap-3 min-w-0">
                    <Mail className="w-5 h-5 text-rose-600 shrink-0" aria-hidden="true" />
                    <DialogTitle id={titelId} className="text-slate-900 leading-normal">
                        Bestellung an {lieferantName} senden
                    </DialogTitle>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                    {sendenHinweis && (
                        <span id={hinweisId} className="text-sm text-slate-600">{sendenHinweis}</span>
                    )}
                    <Button variant="ghost" onClick={onClose} disabled={sending}>
                        Abbrechen
                    </Button>
                    <Button
                        onClick={versand.senden}
                        disabled={sending || ohneEmpfaenger || ki.laeuft}
                        aria-describedby={sendenHinweis ? hinweisId : undefined}
                        className="bg-rose-600 text-white hover:bg-rose-700"
                    >
                        {sending ? (
                            <Loader2 className="w-4 h-4 mr-2 motion-safe:animate-spin" />
                        ) : (
                            <Send className="w-4 h-4 mr-2" />
                        )}
                        {sending ? 'Senden…' : 'E-Mail senden'}
                    </Button>
                </div>
            </div>

            <div className="flex-1 overflow-auto p-6 space-y-4">
                {/* Bestellungs-PDF automatisch angehängt */}
                <div className="p-3 bg-rose-50 border border-rose-200 rounded-lg">
                    <p className="text-sm text-rose-700 font-medium mb-2">
                        <Paperclip className="w-4 h-4 inline-block mr-1" />
                        Automatisch angehängt: Bestellungs-PDF
                    </p>
                    <a
                        href={pdfPreviewUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex items-center gap-2 text-rose-600 hover:underline text-sm"
                    >
                        <Eye className="w-4 h-4" />
                        PDF-Vorschau öffnen
                        <ExternalLink className="w-3 h-3" />
                    </a>
                </div>

                <BestellungEmailFelder formular={formular} />

                <div>
                    <div className="flex items-center justify-between mb-1">
                        <div className="flex items-center gap-1">
                            <label className="block text-sm font-medium text-slate-700">Nachricht</label>
                            <RueckgaengigKnopf onKlick={ki.rueckgaengig} disabled={ki.laeuft} />
                        </div>
                        <div className="flex items-center gap-0.5">
                            <AiButton
                                funktion="EMAIL_TEXT"
                                onClick={() => void ki.formuliere()}
                                isLoading={ki.laeuft}
                                label="Text verbessern"
                            />
                            <HintergrundInfo titel="Text verbessern" {...TEXT_VERBESSERN_BESTELLUNG_INFO} />
                        </div>
                    </div>
                    {/* Im Dialog liegen Link-Dialog, Menüs und Link-Leiste von selbst eine Ebene höher. */}
                    <div inert={ki.laeuft} aria-busy={ki.laeuft} className={ki.laeuft ? 'opacity-60' : undefined}>
                        <MailNachrichtFeld
                            editorRef={editorRef}
                            ariaLabel="Nachricht"
                            className="min-h-[250px] prose prose-sm max-w-none"
                            onInput={() => formular.setBody(editorRef.current?.innerHTML || '')}
                            onDateien={anhaenge.anhaengen}
                        />
                    </div>
                </div>

                <BestellAnhaengeBereich anhaenge={anhaenge} />
            </div>

            {/* Im Dialog, damit die Vorschau eine Ebene darüber liegt. */}
            <BestellAnhangVorschau file={anhaenge.vorschau} onClose={anhaenge.schliesseVorschau} />
        </Dialog>
    );
}
