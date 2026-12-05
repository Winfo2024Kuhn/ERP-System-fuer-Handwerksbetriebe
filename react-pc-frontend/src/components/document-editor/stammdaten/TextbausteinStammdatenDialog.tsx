import { useEffect, useId, useMemo, useState } from 'react';
import { Loader2, TriangleAlert } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '../../ui/dialog';
import { useToast } from '../../ui/toast';
import { useConfirm } from '../../ui/confirm-dialog';
import { TextbausteinBearbeitenDialog } from '../../textbaustein/TextbausteinBearbeitenDialog';
import { speichereTextbaustein } from '../../textbaustein/textbausteinApi';
import { useTextbausteinKataloge } from '../../textbaustein/useTextbausteinKataloge';
import type { TextbausteinDto, TextbausteinSpeichernDaten } from '../../textbaustein/typen';
import type { TextbausteinApiDto } from '../types';
import { StammdatenSpeicherWahl, type StammdatenModus } from './StammdatenSpeicherWahl';
import { entwurfFuerStammdaten, fehlendePlatzhalter } from './textbausteinStammdaten';

const TITEL = 'In Stammdaten speichern';
const KEIN_URSPRUNG = 'Dieser Text stammt aus keinem gespeicherten Textbaustein.';

interface TextbausteinStammdatenDialogProps {
    /** Text aus dem Dokument (Zahlungsziel als `{{ZAHLUNGSZIEL}}`). */
    html: string;
    /** Gespeicherter Textbaustein, aus dem der Text stammt – sonst nur „neu“. */
    original?: TextbausteinApiDto;
    /** Dokumentart des offenen Dokuments, z. B. „Angebot“ (Vorschlag bei „neu“). */
    dokumentart: string;
    onGespeichert: (gespeichert: TextbausteinDto, modus: StammdatenModus) => void;
    onSchliessen: () => void;
}

/**
 * Textbaustein aus dem Dokument in die Stammdaten übernehmen: der bekannte
 * Bearbeiten-Dialog (Name, Text mit Platzhaltern, „Verwendet in“) mit der Wahl
 * „ändern / neu“ darüber. Der Text im Dokument selbst bleibt unverändert.
 */
export function TextbausteinStammdatenDialog({ html, original, dokumentart, onGespeichert, onSchliessen }: TextbausteinStammdatenDialogProps) {
    const toast = useToast();
    const confirm = useConfirm();
    const kataloge = useTextbausteinKataloge();
    const fehlend = useMemo(
        () => fehlendePlatzhalter(original?.html, html, kataloge.platzhalter),
        [original?.html, html, kataloge.platzhalter],
    );
    // Vorschlag: „ändern“, außer im Text stehen echte Werte statt der Platzhalter –
    // die sollen nicht unbemerkt in alle künftigen Dokumente wandern.
    const [gewaehlt, setModus] = useState<StammdatenModus | null>(null);
    const modus: StammdatenModus = gewaehlt ?? (original && fehlend.length === 0 ? 'aendern' : 'neu');
    const entwurf = useMemo(
        () => entwurfFuerStammdaten(modus, { html, original, dokumentart }),
        [modus, html, original, dokumentart],
    );

    // Ohne Katalog wären alle Chips „unbekannt“; den Grund meldet der Hook als Toast.
    useEffect(() => {
        if (kataloge.status === 'fehler') onSchliessen();
    }, [kataloge.status, onSchliessen]);

    if (kataloge.status !== 'fertig') return <LadeDialog onSchliessen={onSchliessen} />;

    const speichern = async (id: number | null, daten: TextbausteinSpeichernDaten) => {
        const gespeichert = await speichereTextbaustein(id, daten);
        toast.success(`Textbaustein „${gespeichert.name}“ in den Stammdaten gespeichert. Der Text in diesem Dokument bleibt, wie er ist.`);
        onGespeichert(gespeichert, modus);
        return gespeichert;
    };

    return (
        <TextbausteinBearbeitenDialog
            entwurf={entwurf}
            katalog={kataloge.platzhalter}
            gruppen={kataloge.gruppen}
            onSpeichern={speichern}
            onSchliessen={onSchliessen}
            titel={TITEL}
            kopfZusatz={(gesperrt) => (
                <StammdatenSpeicherWahl
                    art="textbaustein"
                    modus={modus}
                    onModus={setModus}
                    aendernGesperrt={original ? null : KEIN_URSPRUNG}
                    gesperrt={gesperrt}
                />
            )}
            hinweis={fehlend.length > 0 ? <PlatzhalterHinweis namen={fehlend} /> : undefined}
            vorDemSpeichern={modus === 'aendern' && fehlend.length > 0
                ? () => confirm({
                    title: 'Gespeicherten Textbaustein überschreiben?',
                    message: `Im Text stehen jetzt echte Werte statt der Platzhalter ${fehlend.join(', ')}. Diese Werte erscheinen dann in allen künftigen Dokumenten. Trotzdem überschreiben?`,
                    confirmLabel: 'Trotzdem überschreiben',
                    variant: 'warning',
                    standardFokus: 'abbrechen',
                })
                : undefined}
        />
    );
}

function PlatzhalterHinweis({ namen }: { namen: string[] }) {
    return (
        <p className="mb-2 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-800">
            <TriangleAlert className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
                Im gespeicherten Textbaustein standen Platzhalter: {namen.join(', ')}. Bitte prüfen, ob jetzt echte Werte
                im Text stehen, und sie bei Bedarf über die Platzhalter rechts wieder einsetzen.
            </span>
        </p>
    );
}

function LadeDialog({ onSchliessen }: { onSchliessen: () => void }) {
    const titelId = useId();
    return (
        <Dialog open onOpenChange={(offen) => { if (!offen) onSchliessen(); }} aria-labelledby={titelId} className="w-full max-w-sm">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={titelId} className="text-base text-slate-900">{TITEL}</DialogTitle>
                    <DialogDescription className="flex items-center gap-2">
                        <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> Platzhalter werden geladen…
                    </DialogDescription>
                </DialogHeader>
            </DialogContent>
        </Dialog>
    );
}
