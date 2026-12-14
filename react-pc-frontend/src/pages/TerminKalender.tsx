import { useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { AlertTriangle, RefreshCw } from 'lucide-react';
import { PageLayout } from '../components/layout/PageLayout';
import { Button } from '../components/ui/button';
import { EintragDetail } from '../features/kalender/EintragDetail';
import { KalenderKopf } from '../features/kalender/KalenderKopf';
import { KalenderLegende } from '../features/kalender/KalenderLegende';
import { filtereNachArten, terminDetail, type KalenderInhalt } from '../features/kalender/kalenderModell';
import type { DetailEintrag, Termin } from '../features/kalender/kalenderTypen';
import {
    blaettere, formatLocalDate, parseLocalDate, sichtbarerZeitraum, tageImZeitraum, type KalenderAnsicht,
} from '../features/kalender/kalenderZeit';
import { MonatsAnsicht } from '../features/kalender/MonatsAnsicht';
import { TerminDialog } from '../features/kalender/TerminDialog';
import { eigeneMitarbeiterId, useAktiveMitarbeiter, useKalenderDaten } from '../features/kalender/useKalenderDaten';
import { useKalenderFilter } from '../features/kalender/useKalenderFilter';
import { ZeitAnsicht } from '../features/kalender/ZeitAnsicht';

/** Datum aus dem Link `?date=2026-03-06`, oder `null`, wenn keins oder ungültig. */
function datumAusLink(params: URLSearchParams): Date | null {
    const wert = params.get('date');
    if (!wert || !/^\d{4}-\d{2}-\d{2}$/.test(wert)) return null;
    const datum = parseLocalDate(wert);
    return Number.isNaN(datum.getTime()) ? null : datum;
}

const anzahlEintraege = (i: KalenderInhalt) => i.termine.length + i.bloecke.length + i.feiertage.length + i.geburtstage.length;

const heuteOhneZeit = () => parseLocalDate(formatLocalDate(new Date()));

/**
 * Kalender (`/kalender`): setzt Kopf, Legende, Ansicht, Seitenpanel und
 * Termin-Dialog zusammen. Laden, Filter und Darstellung liegen in `features/kalender/`.
 */
export default function TerminKalender() {
    const [searchParams, setSearchParams] = useSearchParams();
    // Ein Stichtag für alle Ansichten: Monat, Woche und Tag zeigen den Zeitraum um diesen Tag.
    const [stichtag, setStichtag] = useState<Date>(heuteOhneZeit);
    const [ansicht, setAnsicht] = useState<KalenderAnsicht>('monat');
    const [detail, setDetail] = useState<DetailEintrag | null>(null);
    const [dialog, setDialog] = useState<{ datum: string; termin: Termin | null } | null>(null);

    const zeitraum = useMemo(() => sichtbarerZeitraum(ansicht, stichtag), [ansicht, stichtag]);
    const tage = useMemo(() => tageImZeitraum(zeitraum), [zeitraum]);
    const { inhalt, laden, fehler, neuLaden } = useKalenderDaten(zeitraum);
    const mitarbeiter = useAktiveMitarbeiter();
    const { ausgeblendet, umschalten } = useKalenderFilter();
    const sichtbar = useMemo(() => filtereNachArten(inhalt, ausgeblendet), [inhalt, ausgeblendet]);
    const heute = formatLocalDate(new Date());
    const stichtagText = formatLocalDate(stichtag);

    // Link mit ?date=…: Tag beim Rendern übernehmen, die Adresszeile räumt der Effekt danach auf.
    const [ausgewertet, setAusgewertet] = useState<URLSearchParams | null>(null);
    if (ausgewertet !== searchParams) {
        setAusgewertet(searchParams);
        const datum = datumAusLink(searchParams);
        if (datum) {
            setStichtag(datum);
            setAnsicht('tag');
        }
    }
    useEffect(() => {
        if (datumAusLink(searchParams)) setSearchParams({}, { replace: true });
    }, [searchParams, setSearchParams]);

    const zeigeTag = (datum: string) => { setStichtag(parseLocalDate(datum)); setAnsicht('tag'); };
    const neuerTermin = (datum: string) => setDialog({ datum, termin: null });
    const nachAenderung = () => { setDialog(null); setDetail(null); neuLaden(); };
    // Abbrechen beim Bearbeiten führt zurück ins Seitenpanel des Termins.
    const abbrechen = () => {
        if (dialog?.termin) setDetail({ art: 'TERMIN', termin: dialog.termin });
        setDialog(null);
    };
    const nichtsDa = anzahlEintraege(sichtbar) === 0;
    const ersterLauf = laden && anzahlEintraege(inhalt) === 0;
    // Erledigt umgeschaltet: Panel zeigt sofort den neuen Stand, der Kalender holt ihn nach.
    const nachErledigt = (termin: Termin) => { setDetail(terminDetail(termin)); neuLaden(); };

    return (
        <PageLayout ribbonCategory="Projektmanagement" title="Kalender" subtitle="Termine planen und sehen, wer wann fehlt.">
            <div className="space-y-4 rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
                <KalenderKopf
                    ansicht={ansicht}
                    stichtag={stichtag}
                    laedt={laden && !ersterLauf}
                    onAnsicht={setAnsicht}
                    onBlaettern={richtung => setStichtag(blaettere(ansicht, stichtag, richtung))}
                    // Sprung landet auf dem 1. des Monats; die gewählte Ansicht bleibt.
                    onSprung={(jahr, monat) => setStichtag(new Date(jahr, monat, 1))}
                    onHeute={() => setStichtag(heuteOhneZeit())}
                    onNeu={() => neuerTermin(stichtagText)}
                />
                <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3">
                    <KalenderLegende ausgeblendet={ausgeblendet} onUmschalten={umschalten} />
                    {!laden && !fehler && nichtsDa && (
                        <p className="text-sm text-slate-500">
                            Keine Einträge in diesem Zeitraum.{ausgeblendet.size > 0 && ' Ausgeblendete Arten zählen nicht mit.'}
                        </p>
                    )}
                </div>
            </div>

            {fehler && (
                <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">
                    <AlertTriangle aria-hidden="true" className="h-4 w-4 shrink-0" />
                    <p className="min-w-0 flex-1">{fehler}</p>
                    <Button variant="outline" size="sm" onClick={neuLaden}>
                        <RefreshCw aria-hidden="true" className="mr-1 h-4 w-4" /> Erneut versuchen
                    </Button>
                </div>
            )}

            {ersterLauf ? (
                <div aria-label="Kalender wird geladen" role="status" className="h-[34rem] rounded-xl border border-slate-200 bg-slate-100 motion-safe:animate-pulse" />
            ) : ansicht === 'monat' ? (
                <MonatsAnsicht tage={tage} monat={stichtagText.slice(0, 7)} heute={heute} gewaehlt={stichtagText} inhalt={sichtbar}
                    onOeffnen={setDetail} onTagZeigen={zeigeTag} onNeu={neuerTermin} />
            ) : (
                <ZeitAnsicht tage={tage} heute={heute} inhalt={sichtbar} onOeffnen={setDetail} onTagZeigen={zeigeTag} onNeu={neuerTermin} />
            )}

            {detail && (
                <EintragDetail
                    eintrag={detail}
                    onSchliessen={() => setDetail(null)}
                    onBearbeiten={termin => { setDetail(null); setDialog({ datum: termin.datum, termin }); }}
                    onGeloescht={nachAenderung}
                    onGeaendert={nachErledigt}
                />
            )}
            {dialog && (
                <TerminDialog
                    datum={dialog.datum}
                    termin={dialog.termin}
                    mitarbeiter={mitarbeiter}
                    eigeneMitarbeiterId={eigeneMitarbeiterId()}
                    onSchliessen={abbrechen}
                    onGespeichert={nachAenderung}
                />
            )}
        </PageLayout>
    );
}
