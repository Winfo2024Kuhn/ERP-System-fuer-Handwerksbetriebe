import { useId } from 'react';
import { AlertTriangle, Info, Loader2, RefreshCw } from 'lucide-react';
import { formatProzent } from '../../../lib/dezimalZahl';
import { istSteuerfrei, type Steuerart, type SteuerartVorschlagGrund, type Umsatzsteuer } from '../../../lib/umsatzsteuer';
import { Button } from '../../ui/button';

interface SteuerLeisteProps {
    steuer: Umsatzsteuer | null;
    /** Die Umsatzsteuer konnte nicht geladen werden. */
    fehler: string | null;
    onNeuLaden: (() => void) | null;
    /** Steuerart, auf die der Server umstellen würde, wenn das Dokument davon abweicht. */
    vorschlag: Steuerart | null;
    vorschlagGrund: SteuerartVorschlagGrund | null;
    sperrgrund: string | null;
    /** Das Umstellen läuft gerade (Ladekreis). */
    stelltUm: boolean;
    /** Speichern oder Mailvorbereitung läuft: kurz sperren, ohne Ladekreis. */
    beschaeftigt?: boolean;
    /** Das Dokument lässt sich gerade nur lesen. */
    umstellenGesperrt: boolean;
    onUmstellen: () => void;
}

/** Was unter Firma eingestellt ist, wenn das Dokument davon abweicht. */
const FIRMA_EINSTELLUNG: Record<Steuerart, string> = {
    KLEINUNTERNEHMER: 'Unter Firma ist Kleinunternehmer eingestellt.',
    REGEL: 'Unter Firma ist Kleinunternehmer nicht eingestellt.',
};

/** Welche Rechnung es im Auftrag schon gibt, wenn der Vorgang den Ausschlag gibt. */
const RECHNUNG_IM_AUFTRAG: Record<Steuerart, string> = {
    KLEINUNTERNEHMER: 'ohne Umsatzsteuer',
    REGEL: 'mit Umsatzsteuer',
};

/** Warum hier etwas umzustellen ist. Der Satz kommt vom Dokument, alte Belege haben z. B. 16 %. */
function hinweisText(steuer: Umsatzsteuer, vorschlag: Steuerart, grund: SteuerartVorschlagGrund | null): string {
    const satz = istSteuerfrei(steuer) ? null : formatProzent(steuer.satz * 100);
    switch (grund) {
        case 'VORGANG':
            return `In diesem Auftrag gibt es schon eine Rechnung ${RECHNUNG_IM_AUFTRAG[vorschlag]}. Stell dieses Dokument genauso ein.`;
        case 'ERSATZRECHNUNG':
            return `${satz
                ? `Diese Rechnung hat die ${satz} Umsatzsteuer der stornierten Rechnung übernommen.`
                : 'Diese Rechnung ist ohne Umsatzsteuer, wie die stornierte Rechnung.'} ${FIRMA_EINSTELLUNG[vorschlag]}`;
        default:
            return `Dieses Dokument rechnet noch ${satz ? `mit ${satz} Umsatzsteuer` : 'ohne Umsatzsteuer'}. ${FIRMA_EINSTELLUNG[vorschlag]}`;
    }
}

/**
 * Hinweis unter der Kopfleiste des Editors: Die Umsatzsteuer fehlt (dann gibt es weder
 * Summe noch PDF) oder das Dokument passt nicht zu Auftrag oder Firma und lässt sich umstellen.
 */
export function SteuerLeiste({ steuer, fehler, onNeuLaden, vorschlag, vorschlagGrund, sperrgrund, stelltUm, beschaeftigt = false, umstellenGesperrt, onUmstellen }: SteuerLeisteProps) {
    const grundId = useId();

    if (!steuer) {
        if (!fehler) return null;
        return (
            <div role="alert" className="flex flex-shrink-0 items-center gap-3 border-b border-red-200 bg-red-50 px-4 py-2 text-sm text-red-800">
                <AlertTriangle className="h-4 w-4 flex-shrink-0 text-red-600" aria-hidden="true" />
                <p className="min-w-0 flex-1">{fehler} Bis dahin gibt es keine Summe, kein PDF und keinen Versand.</p>
                {onNeuLaden && (
                    <Button variant="outline" size="sm" onClick={onNeuLaden}>
                        <RefreshCw className="h-4 w-4" aria-hidden="true" />
                        Neu laden
                    </Button>
                )}
            </div>
        );
    }

    if (!vorschlag) return null;
    const grund = sperrgrund ?? (umstellenGesperrt ? 'Umstellen geht nur, solange du das Dokument bearbeitest.' : null);
    return (
        <div className="flex flex-shrink-0 items-center gap-3 border-b border-amber-200 bg-amber-50 px-4 py-2 text-sm text-amber-900">
            <Info className="h-4 w-4 flex-shrink-0 text-amber-600" aria-hidden="true" />
            <div className="min-w-0 flex-1">
                <p>{hinweisText(steuer, vorschlag, vorschlagGrund)}</p>
                {grund && <p id={grundId} className="font-medium">{grund}</p>}
            </div>
            <Button variant="outline" size="sm" onClick={onUmstellen} disabled={stelltUm || beschaeftigt || !!grund} aria-describedby={grund ? grundId : undefined}>
                {stelltUm && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}
                Umsatzsteuer umstellen
            </Button>
        </div>
    );
}
