import { useEffect } from 'react';
import { Bell, FileText, Loader2, Network, Pencil } from 'lucide-react';
import DocumentPreviewModal from '../../../components/DocumentPreviewModal';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button, LinkKnopf } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { formatDatum, formatDatumUhrzeit } from '../../../lib/datum';
import { hinweisText } from '../../organigramm/bausteine';
import { BlattAnsicht } from '../../organigramm/blatt/BlattAnsicht';
import { ladeOrganigramm } from '../../organigramm/organigrammApi';
import { beiOrganigrammGespeichert } from '../../organigramm/organigrammChannel';
import type { Organigramm } from '../../organigramm/typen';
import { useOrganigrammPdf } from '../../organigramm/useOrganigrammPdf';

const EDITOR = '/organigramm-editor';

/** Gespeichertes Organigramm; lädt neu, wenn im Editor-Tab gespeichert wurde oder man zurückkommt. */
function useGespeichertesOrganigramm() {
    const stand = useGeladeneDaten<Organigramm>('organigramm', ladeOrganigramm, useToast().error);
    const { neuLaden } = stand;
    useEffect(() => {
        const zurueck = () => { if (document.visibilityState === 'visible') neuLaden(); };
        document.addEventListener('visibilitychange', zurueck);
        const abmelden = beiOrganigrammGespeichert(neuLaden);
        return () => { document.removeEventListener('visibilitychange', zurueck); abmelden(); };
    }, [neuLaden]);
    return stand;
}

/** Thema „Organigramm“: ruhige Vorschau des gespeicherten Blatts, bearbeitet wird im eigenen Tab. */
export function OrganigrammUebersicht() {
    const { daten, fehler, neuLaden } = useGespeichertesOrganigramm();
    const pdf = useOrganigrammPdf();
    const inhalt = daten?.inhalt ?? null;
    const hinweis = daten ? hinweisText(daten.aenderungen) : null;
    return (
        <ThemenKarte
            titel="Organigramm"
            info={(
                <HintergrundInfo
                    titel="Organigramm"
                    hintergrund="Das Organigramm ist mit deinen Mitarbeitern, Abteilungen und Positionen verknüpft. Neue Namen erscheinen von selbst. Stellst du einen Mitarbeiter auf nicht aktiv, steht auf seiner Karte Position offen."
                    wirkung="Kommt jemand dazu oder geht jemand, meldet sich die Glocke. Neue Karten setzt du selbst ein, damit deine Anordnung bleibt."
                />
            )}
            satz={inhalt && daten?.geaendertAm
                ? `Zuletzt gespeichert am ${formatDatumUhrzeit(daten.geaendertAm)}${daten.geaendertVon ? ` von ${daten.geaendertVon}` : ''}`
                : 'Wer macht was im Betrieb, als Blatt zum Aushängen von A4 bis A1.'}
            aktion={inhalt && (
                <div className="flex flex-wrap gap-2">
                    <Button variant="outline" onClick={() => void pdf.zeige('gespeichert', inhalt.titel)} disabled={pdf.laedt} aria-busy={pdf.laedt}>
                        {pdf.laedt ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <FileText aria-hidden="true" className="h-4 w-4" />}PDF öffnen
                    </Button>
                    <LinkKnopf to={EDITOR} target="_blank" rel="noopener"><Pencil aria-hidden="true" className="h-4 w-4" />Organigramm bearbeiten</LinkKnopf>
                </div>
            )}
        >
            {!daten ? (fehler
                ? <div className="flex justify-center py-16"><VerbindungsHinweis text={fehler} onErneut={neuLaden} /></div>
                : <div role="status" aria-label="Organigramm wird geladen" className="aspect-[420/297] rounded-lg bg-slate-100 motion-safe:animate-pulse" />
            ) : !inhalt ? <Leer /> : (
                <>
                    {hinweis && (
                        <p role="status" className="mb-4 flex items-center gap-2 rounded-lg border border-amber-200 bg-amber-50 px-4 py-2 text-sm text-amber-900">
                            <Bell aria-hidden="true" className="h-4 w-4 shrink-0 text-amber-600" />{hinweis}
                        </p>
                    )}
                    <div className="rounded-lg bg-slate-100 p-4 lg:p-6">
                        <BlattAnsicht inhalt={inhalt} firma={daten.firma} beschriftung={`${inhalt.titel}, Stand ${formatDatum(daten.geaendertAm)}`} />
                    </div>
                </>
            )}
            {pdf.vorschau && <DocumentPreviewModal doc={pdf.vorschau} onClose={pdf.schliesse} isPdf />}
        </ThemenKarte>
    );
}

function Leer() {
    return (
        <div className="rounded-lg border border-dashed border-slate-300 bg-slate-50 px-6 py-14 text-center">
            <Network aria-hidden="true" className="mx-auto h-10 w-10 text-slate-300" />
            <p className="mt-4 text-base font-semibold text-slate-900">Noch kein Organigramm</p>
            <p className="mx-auto mt-1 max-w-md text-sm text-slate-600">Der Editor macht dir aus Mitarbeitern und Abteilungen einen Vorschlag, den du frei umstellen kannst.</p>
            <LinkKnopf to={EDITOR} target="_blank" rel="noopener" className="mt-6"><Network aria-hidden="true" className="h-4 w-4" />Neues Organigramm</LinkKnopf>
        </div>
    );
}
