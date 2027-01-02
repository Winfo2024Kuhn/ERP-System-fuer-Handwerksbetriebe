import { FileCheck2, Gem, Info } from 'lucide-react';
import { WarnHinweis } from '../../../../components/pdfDialog/WarnHinweis';
import { InfoButton } from '../../../../components/ui/info-button';
import { KI_AUS_ERKLAERUNG } from '../../../ki/useKiAktiv';
import type { AnalyzeResponse } from './dokumentFormular';
import { dokumentTypLabel } from './dokumentWoerter';
import { hatGelesen, leseHinweis, type LeseAusgang } from './leseHinweis';

interface Props {
    ausgang: LeseAusgang;
    analyse: AnalyzeResponse | null;
    kiAktiv: boolean;
    /** Zu einer Bestellung wird immer als Rechnung gespeichert. */
    nurRechnung: boolean;
    /** So viele Rechnungen stecken in der Datei, deren einzelne Seiten fehlen; sonst `null`. */
    ganzeDateiMit: number | null;
}

/** Über den Angaben: woher sie kommen und was vor dem Speichern auffallen muss. */
export function PruefHinweise({ ausgang, analyse, kiAktiv, nurRechnung, ganzeDateiMit }: Props) {
    const hinweis = leseHinweis(ausgang, analyse, kiAktiv);
    const art = analyse?.dokumentTyp;
    const Symbol = hinweis?.art === 'ki' ? Gem : hinweis?.art === 'erechnung' ? FileCheck2 : Info;
    return (
        <>
            {hinweis?.art === 'warnung' ? <WarnHinweis text={hinweis.text} ansage /> : hinweis && (
                <div className="flex items-center gap-2 text-sm text-slate-700">
                    <Symbol className={hinweis.art === 'ki' ? 'h-4 w-4 shrink-0 text-rose-600' : 'h-4 w-4 shrink-0 text-slate-500'} aria-hidden="true" />
                    <p role="status">{hinweis.text}</p>
                    {hinweis.art === 'kiAus' && <InfoButton titel="KI ist aus"><p>{KI_AUS_ERKLAERUNG}</p></InfoButton>}
                </div>
            )}
            {nurRechnung && hatGelesen(analyse) && art && art !== 'RECHNUNG' && (
                <WarnHinweis text={`Laut Datei ist das keine Rechnung (erkannt: ${dokumentTypLabel(art)}). Gespeichert wird sie hier als Rechnung.`} />
            )}
            {ganzeDateiMit && <WarnHinweis text={`Die Seiten dieser Rechnung ließen sich nicht einzeln herauslösen. Gespeichert wird hier die ganze Datei mit allen ${ganzeDateiMit} Rechnungen.`} />}
        </>
    );
}
