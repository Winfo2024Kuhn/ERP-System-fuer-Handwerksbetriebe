import { useCallback, useEffect, useRef, useState } from 'react';
import type { CSSProperties } from 'react';
import { useSearchParams, useNavigate } from 'react-router-dom';
import { AlertTriangle } from 'lucide-react';
import DocumentEditor from '../components/DocumentEditor';
import type { DocumentEditorHandle } from '../components/document-editor/types';
import { KiHilfeChat } from '../components/KiHilfeChat';
import { useKiFunktionAktiv } from '../features/ki/useKiAktiv';
import { useDatensatzLock } from '../components/lock/useDatensatzLock';
import { GesperrtHinweis } from '../components/lock/GesperrtHinweis';
import { BearbeitenLeiste } from '../components/lock/BearbeitenLeiste';
import { useFertigMitSpeichern } from '../components/lock/useFertigMitSpeichern';
import { useSeitenSperre } from '../components/document-editor/versand/useSeitenSperre';
import { useIdleTimer } from '../hooks/useIdleTimer';
import { useToast } from '../components/ui/toast';
import type { AusgangsGeschaeftsDokumentTyp } from '../types';
import { StandAnsichtSeite } from '../components/dokument/staende/StandAnsichtSeite';
import { useNeuLadenNachZurueckholen } from '../components/dokument/staende/useNeuLadenNachZurueckholen';

// Wortlaut fuer Inline-Hinweis UND Toast identisch (siehe LieferantDokumentModal,
// dieselbe Formulierung), damit der Nutzer nicht zwei verschiedene Texte fuer
// denselben Fehler liest.
const LOCK_FEHLER_TEXT = 'Sperre konnte nicht geholt werden — bitte neu laden.';

/**
 * Page wrapper for DocumentEditor that reads projektId/anfrageId from URL params.
 * Opens as fullscreen page (no MainLayout sidebar).
 *
 * Soft-Lock (Issue #82, Abschnitt 7a): der Datensatz-Sperren-Baustein
 * useDatensatzLock loest das bisherige, hart blockierende Sperr-Modal
 * ab. Ein bestehendes (gespeichertes) Dokument darf nach
 * wie vor nur EIN Nutzer gleichzeitig bearbeiten -- ein Kollege sieht den
 * aktuellen Stand jetzt aber weiterhin (Editor `readOnly`, `GesperrtHinweis`
 * + `BearbeitenLeiste`), statt komplett ausgesperrt zu werden. Neu erstellte
 * (noch nicht gespeicherte) Dokumente brauchen kein Lock -- der Editor laedt
 * sofort, editierbar, wie heute.
 */
export default function DocumentEditorPage() {
    const [searchParams] = useSearchParams();
    const dokumentId = parseDokumentId(searchParams.get('dokumentId'));
    const standId = parseDokumentId(searchParams.get('stand'));
    // Ansicht eines festgehaltenen Stands: eigene Seite ohne Sperre (siehe StandAnsichtSeite).
    if (dokumentId != null && standId != null) {
        return <StandAnsichtSeite key={`${dokumentId}/${standId}`} dokumentId={dokumentId} standId={standId} />;
    }
    return <AktuellesDokumentSeite />;
}

function AktuellesDokumentSeite() {
    const [searchParams] = useSearchParams();
    const navigate = useNavigate();
    const toast = useToast();
    const kiAktiv = useKiFunktionAktiv('PROGRAMM_HILFE');

    const projektId = searchParams.get('projektId');
    const anfrageId = searchParams.get('anfrageId');
    const dokumentId = searchParams.get('dokumentId');
    const dokumentTyp = searchParams.get('dokumentTyp');

    const dokumentIdNum = parseDokumentId(dokumentId);
    const hatId = dokumentIdNum != null;

    const lock = useDatensatzLock('AUSGANG', dokumentIdNum);
    // Stand zurückgeholt (hier oder in einem anderen Tab): Editor neu aufbauen und laden.
    const editorSchluessel = useNeuLadenNachZurueckholen(dokumentIdNum, () => editorRef.current?.hatUngespeicherteAenderungen?.() ?? false);

    // --- Kein Flackern / kein Remount beim Anlegen eines neuen Dokuments ---
    //
    // Ein Dokument OHNE Id braucht kein Lock (siehe Klassenkommentar) -- der
    // Editor ist von Anfang an editierbar. Sobald der Editor beim ersten
    // Speichern die neu vergebene Id per Router in die URL schreibt
    // (setSearchParams, siehe document-editor/index.tsx), bekommt diese Seite
    // sie als Prop-Aenderung mit: `dokumentIdNum` wechselt von undefined zu
    // einer Zahl, useDatensatzLock erwirbt daraufhin das Lock (der Server
    // antwortet dem ERSTELLER garantiert mit ACQUIRED). Zwischen diesem
    // Id-Wechsel und der Server-Antwort liegt aber ein echter, wenn auch
    // kurzer Roundtrip: `lock.status` durchlaeuft 'idle'/'loading', bevor er
    // 'acquired' erreicht, und `lock.modus` haengt dem (er wechselt erst BEIM
    // erfolgreichen Erwerb auf 'bearbeiten') einen Tick hinterher.
    //
    // Ein readOnly, das sich strikt an `lock.modus` orientiert, wuerde in
    // genau diesem Fenster kurz auf `true` springen -- der Editor (der schon
    // die ganze Zeit editierbar war) wuerde fuer einen Moment schreibgeschuetzt
    // wirken, obwohl der Nutzer ununterbrochen weiterschreibt. Das ist exakt
    // das "Flackern", das die Spec verbietet. `kamOhneId` haelt fest, ob
    // die Seite OHNE Id gestartet ist (unveraenderlich fuer die Lebensdauer
    // der Komponente); `ersterErwerbNachAnlageGeschehen` schaltet die
    // optimistische Behandlung nach der ERSTEN Aufloesung dieses Erwerbs
    // endgueltig ab (egal ob sie erfolgreich war oder nicht) -- ein SPAETERER
    // Lock-Verlust (Heartbeat-409) oder ein manueller Uebernahmeversuch nach
    // Fremdsperre/Fehler durchlaeuft danach wieder ganz normal die echten
    // Zustaende, ohne die Optimistik erneut anzuwenden.
    const [kamOhneId] = useState(dokumentIdNum == null);
    // Vollbild-Ladeanzeige ("Dokument wird geoeffnet ..."): nur bis zur
    // ERSTEN Aufloesung eines Locks fuer ein Dokument, das schon MIT Id
    // geoeffnet wurde. Ein Dokument ohne Id am Seitenstart hat nichts
    // aufzuloesen -- Startwert daher bereits "true" (niemals anzeigen).
    // Einmal aufgeloest, bleibt der Editor auch bei einem SPAETEREN erneuten
    // Erwerbsversuch (Klick auf "Bearbeiten" nach Fremdsperre/Fehler) sicht-
    // bar -- kein Remount, kein Ersetzen durch die Ladeanzeige, genau wie im
    // Lieferant-Dokument-Modal (dort blendet ein Retry ebenfalls nur den
    // Knopf-Zustand um, nie die ganze Ansicht).
    //
    // Beide Merker sind State (sie bestimmen die Anzeige) und kippen nur einmal
    // von false auf true: beim ersten aufgeloesten Lock-Status. Schon in DEM
    // Render, der den Status sieht, gelten sie als gesetzt (`|| lockAufgeloest`),
    // der State zieht per Render-Anpassung nach und haelt es danach fest.
    const [ersteLockAufloesungGeschehenState, setErsteLockAufloesungGeschehen] = useState(dokumentIdNum == null);
    const [ersterErwerbNachAnlageGeschehenState, setErsterErwerbNachAnlageGeschehen] = useState(false);

    const lockAufgeloest = lock.status === 'acquired' || lock.status === 'locked-by-other' || lock.status === 'error';
    if (lockAufgeloest && (!ersteLockAufloesungGeschehenState || !ersterErwerbNachAnlageGeschehenState)) {
        setErsteLockAufloesungGeschehen(true);
        setErsterErwerbNachAnlageGeschehen(true);
    }
    const ersteLockAufloesungGeschehen = ersteLockAufloesungGeschehenState || lockAufgeloest;
    const ersterErwerbNachAnlageGeschehen = ersterErwerbNachAnlageGeschehenState || lockAufgeloest;

    const zeigeLadeSeite =
        hatId && !ersteLockAufloesungGeschehen && (lock.status === 'idle' || lock.status === 'loading');
    const optimistischEditierbarNachAnlage = kamOhneId && !ersterErwerbNachAnlageGeschehen;

    const readOnly = hatId ? (optimistischEditierbarNachAnlage ? false : lock.modus !== 'bearbeiten') : false;
    // Nur fuer die ANZEIGE (Leiste): optimistisch "bearbeiten", solange die
    // Seite so tut, als waere der Erwerb schon durch (siehe oben). Fuer
    // FUNKTIONALE Entscheidungen (Untaetigkeits-Timer, Freigabe) zaehlt
    // dagegen ausschliesslich der echte `lock.modus`/`lock.freigeben`.
    const effektiverModus: 'lesen' | 'bearbeiten' = hatId
        ? (optimistischEditierbarNachAnlage ? 'bearbeiten' : lock.modus)
        : 'bearbeiten';

    const gesperrtDurchAnderen = hatId && lock.status === 'locked-by-other';
    const zeigeFehler = hatId && lock.status === 'error';
    // "Du liest nur mit.": eigenes "Fertig" (idle nach Freigabe), NICHT der
    // kurze idle-artige Zwischenzustand direkt nach dem Anlegen (siehe oben)
    // und NICHT die Fremdsperre (die hat ihren eigenen Hinweis).
    const zeigeNurLesenHinweis = hatId && !optimistischEditierbarNachAnlage && lock.status === 'idle';

    // Fehler beim Sperren: Hinweis auf der Seite (unten) UND Toast, wie von
    // den Frontend-Regeln fuer fehlgeschlagene Aktionen verlangt (siehe
    // LieferantDokumentModal, dieselbe Formulierung). Nur beim UEBERGANG in
    // 'error' ausloesen, nicht bei jedem Render.
    useEffect(() => {
        if (lock.status === 'error') {
            toast.error(LOCK_FEHLER_TEXT);
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [lock.status]);

    // Der Editor haelt selbst keine Lock-Logik mehr (siehe document-editor/
    // index.tsx) -- die Seite braucht darum einen Weg, ihn vor dem
    // automatischen Freigeben (Untaetigkeit) zum Speichern zu bringen. Siehe
    // DocumentEditorHandle (types.ts) und Kontext-Log, Abweichung vom Plan.
    const editorRef = useRef<DocumentEditorHandle>(null);

    const seitenSperre = useSeitenSperre();

    // Untaetigkeits-Timer: nur waehrend WIRKLICH bearbeitet wird (echter,
    // nicht der optimistische Modus) -- ein rein lesend geoeffnetes,
    // gesperrtes oder fehlerhaftes Dokument soll niemandem die Sperre
    // wegnehmen, es gibt nichts zu verlieren. onIdle speichert ERST (falls
    // noetig, siehe DocumentEditorHandle) und gibt DANACH die Sperre frei --
    // niemals umgekehrt, sonst waeren ungespeicherte Aenderungen weg.
    const idleTimer = useIdleTimer({
        enabled: lock.modus === 'bearbeiten',
        onIdle: () => {
            void (async () => {
                await editorRef.current?.speichernFuerFreigabe();
                await lock.freigeben();
            })();
        },
    });

    // „Fertig“ speichert auf demselben Weg, behaelt die Sperre aber, wenn das scheitert.
    const fertigKnopf = useFertigMitSpeichern(
        async () => (await editorRef.current?.speichernFuerFreigabe()) ?? true,
        lock.onFertig,
    );

    // Der X-Button-Ablauf im Editor (tabSchliessen(), siehe document-editor/
    // index.tsx) ruft NACH dem Speichern genau diesen Prop auf, BEVOR er
    // window.close() versucht -- danach zeigt der Editor bei Bedarf
    // TabSchliessenHinweis, eine bewusst alleinstehende Vollbild-Bestaetigung
    // OHNE weitere Aktion ("nichts mehr zu tun, ausser den Tab zu schliessen").
    // Ohne diese Markierung wuerde `lock.freigeben()` sofort modus='lesen'
    // setzen -- die Leiste der Seite haette dann faelschlich weiterhin einen
    // aktiven "Bearbeiten"-Knopf sichtbar, direkt UEBER dieser Bestaetigung
    // (kein Layout-Ueberlapp, aber ein widerspruechlicher, ablenkender
    // zweiter Kopf: "Sie koennen schliessen" + ein Knopf, der wieder oeffnet).
    // Ein normales "Fertig" (BearbeitenLeiste.onFertig, siehe
    // useFertigMitSpeichern) durchlaeuft diesen Wrapper NICHT
    // -- dort bleibt die Leiste bewusst sichtbar (Spec: "'lesen' nach eigenem
    // Fertig ⇒ ... Leiste mit zeigeNurLesenHinweis").
    const [schliesstGerade, setSchliesstGerade] = useState(false);
    const onLockFreigebenFuerSchliessen = useCallback(async () => {
        setSchliesstGerade(true);
        await lock.freigeben();
    }, [lock]);

    // Unveraendert seit Abschnitt 6a: Fallback fuer den Fall, dass der Editor
    // keinen Tab zum Schliessen hat (onLockFreigeben fehlt, z.B. weil die
    // Seite kein Lock haelt -- neues, noch ungespeichertes Dokument). Haelt
    // der Editor dagegen ein Lock, uebernimmt er selbst per
    // onLockFreigeben -> window.close() -> ggf. TabSchliessenHinweis die
    // volle Verantwortung fuers Schliessen, `onClose` wird dann nicht mehr
    // aufgerufen (siehe document-editor/index.tsx, tabSchliessen()).
    const handleClose = () => {
        if (window.history.length > 1) {
            navigate(-1);
        } else {
            window.close();
        }
    };

    // Hoehe der eigenen Bearbeiten-Leiste (Design-Review Abschnitt 7-2,
    // Befund 2): der Editor bekommt sie ueber die CSS Custom Property
    // `--lock-leiste-hoehe` als oberen Versatz gereicht (siehe
    // document-editor/index.tsx, `top-[var(--lock-leiste-hoehe,0px)]`
    // statt `inset-0`). Fruehere Loesung war ein `transform`-Container, der
    // fuer ALLE `position:fixed`-Nachfahren des Editors (auch dessen
    // Vollbild-Dialoge) ein eigenes "containing block" erzeugte -- ein
    // offenes Modal deckte die Leiste dadurch nicht mehr ab, ein Klick ging
    // durch den (optisch wirkenden) Backdrop hindurch. Mit einem einfachen
    // oberen Versatz bleibt der Editor selbst weiterhin `position:fixed`
    // relativ zum ECHTEN Viewport -- seine eigenen Dialoge liegen also
    // wieder ueber allem, inklusive dieser Leiste.
    //
    // Ein ResizeObserver statt einer festen Zahl, weil die Leiste ihre Hoehe
    // ohne Remount aendern kann (GesperrtHinweis erscheint/verschwindet,
    // Fehlerband, Countdown-/Verbindung-weg-Band aus der Leiste selbst).
    //
    // Bewusst ein CALLBACK-Ref (State statt useRef): die Leiste haengt an
    // ZWEI Bedingungen, die NICHT gemeinsam in einer einzigen, einfachen
    // Dependency abbildbar sind -- `hatId && !schliesstGerade` UND "die
    // Vollbild-Ladeanzeige ist gerade NICHT aktiv" (`zeigeLadeSeite`, weiter
    // unten per frühem Return). Ein `useRef` + `useEffect(..., [irgendeine
    // Bedingung])` haette hier tatsaechlich einen Bug erzeugt: `hatId` (und
    // damit eine simple "zeigeLeiste"-Bedingung) steht bei einem Dokument
    // MIT Id schon VOR der Ladeanzeige auf true und aendert sich beim
    // Uebergang "Ladeanzeige weg, Leiste erscheint" gar nicht -- der Effekt
    // waere nie erneut gelaufen, `leisteRef.current` waere fuer immer der
    // Stand von VOR dem ersten echten Rendern (null) geblieben, und
    // `--lock-leiste-hoehe` waere dauerhaft bei 0px haengen geblieben (roter
    // Playwright-Fund: Editor deckte die Leiste komplett zu). Ein
    // Callback-Ref feuert dagegen GARANTIERT genau dann, wenn React den
    // DOM-Knoten tatsaechlich an-/abhaengt -- unabhaengig davon, ob dieser
    // Render zufaellig noch aus einem fruehen `return` bestand oder nicht.
    const [leisteElement, setLeisteElement] = useState<HTMLDivElement | null>(null);
    const [leisteHoehe, setLeisteHoehe] = useState(0);
    const zeigeLeiste = hatId && !schliesstGerade;
    // Leiste weg: Versatz sofort auf 0 (gemessen wird nur eine vorhandene Leiste).
    const [vorherigesLeisteElement, setVorherigesLeisteElement] = useState(leisteElement);
    if (vorherigesLeisteElement !== leisteElement) {
        setVorherigesLeisteElement(leisteElement);
        if (!leisteElement) setLeisteHoehe(0);
    }
    useEffect(() => {
        if (!leisteElement) return;
        // Bewusst IMMER `getBoundingClientRect()` messen, auch im
        // ResizeObserver-Callback -- NICHT `entries[0].contentRect`. Die
        // Leiste hat Padding UND einen unteren Rand (`px-4 py-2.5 border-b`);
        // `contentRect` liefert nur die Inhaltsbox OHNE Padding/Rand, hier
        // z.B. 34px statt der tatsaechlichen (Rand-)Box von 55px. Der Editor
        // braucht die volle sichtbare Hoehe als Versatz, sonst ragt sein
        // eigener Kopfbereich in genau diese Differenz hinein (roter
        // Playwright-Fund: "Fertig" ueberlappte "E-Mail"/"PDF").
        const messen = () => setLeisteHoehe(leisteElement.getBoundingClientRect().height);
        messen();
        const beobachter = new ResizeObserver(messen);
        beobachter.observe(leisteElement);
        return () => beobachter.disconnect();
    }, [leisteElement]);

    if (zeigeLadeSeite) {
        return (
            <div className="fixed inset-0 flex items-center justify-center bg-slate-50 text-slate-500 text-sm">
                Dokument wird geöffnet ...
            </div>
        );
    }

    return (
        <div
            className="fixed inset-0 z-50 flex flex-col"
            style={{ '--lock-leiste-hoehe': `${leisteHoehe}px` } as CSSProperties}
        >
            {zeigeLeiste && (
                <div
                    ref={setLeisteElement}
                    className="shrink-0 bg-white border-b border-slate-200 px-4 py-2.5 flex flex-wrap items-center justify-between gap-3"
                >
                    <div className="flex-1 min-w-0">
                        {gesperrtDurchAnderen && <GesperrtHinweis halterName={lock.halterName} seit={lock.seit} />}
                        {zeigeFehler && (
                            <div
                                role="alert"
                                className="flex items-center gap-2 rounded-lg border border-red-300 bg-red-50 px-3 py-2 text-sm font-semibold text-red-700"
                            >
                                <AlertTriangle className="w-4 h-4 shrink-0 text-red-600" aria-hidden="true" />
                                {LOCK_FEHLER_TEXT}
                            </div>
                        )}
                    </div>
                    <BearbeitenLeiste
                        modus={effektiverModus}
                        kannBearbeiten={lock.kannBearbeiten}
                        verbleibendeSekunden={idleTimer.verbleibendeSekunden}
                        verbindungWeg={lock.verbindungWeg}
                        bearbeitenGesperrtGrund={zeigeFehler ? LOCK_FEHLER_TEXT : undefined}
                        zeigeNurLesenHinweis={zeigeNurLesenHinweis}
                        onBearbeiten={lock.onBearbeiten}
                        onFertig={() => { void fertigKnopf.fertig(); }}
                        fertigLaeuft={fertigKnopf.laeuft}
                        fertigGesperrtGrund={seitenSperre.sperrgrund}
                    />
                </div>
            )}
            {/*
              Kein `transform` mehr auf diesem Container (Design-Review
              Abschnitt 7-2, Befund 2, siehe die ausfuehrliche Begruendung bei
              `leisteHoehe` oben) -- DocumentEditor bleibt selbst
              `position:fixed` relativ zum echten Viewport und bekommt seinen
              oberen Versatz stattdessen ueber `--lock-leiste-hoehe`
              (gesetzt hier am gemeinsamen Vorfahren, s.o.) direkt gereicht.
              Dieser Container traegt nur noch den Test-Hook.
            */}
            <div data-testid="dokument-editor-flaeche">
                <DocumentEditor
                    key={editorSchluessel}
                    ref={editorRef}
                    projektId={parseDokumentId(projektId)}
                    anfrageId={parseDokumentId(anfrageId)}
                    dokumentId={dokumentIdNum}
                    initialDokumentTyp={dokumentTyp as AusgangsGeschaeftsDokumentTyp | undefined}
                    onClose={handleClose}
                    readOnly={readOnly}
                    onVersandLaeuft={seitenSperre.setVersandLaeuft}
                    onLockFreigeben={hatId ? onLockFreigebenFuerSchliessen : undefined}
                />
            </div>
            {/* Ohne KI-Schlüssel kein Chat – sonst ginge er über den gemerkten Offen-Zustand von selbst auf. */}
            {kiAktiv && <KiHilfeChat />}
        </div>
    );
}

function parseDokumentId(raw: string | null): number | undefined {
    if (raw == null || raw === '') return undefined;
    const n = Number(raw);
    return Number.isFinite(n) ? n : undefined;
}
