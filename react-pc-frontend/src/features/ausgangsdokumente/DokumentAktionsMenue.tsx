import type { ReactNode } from 'react';
import { Clock, FileText, HandCoins, Trash2 } from 'lucide-react';
import type { AusgangsGeschaeftsDokument, AusgangsGeschaeftsDokumentTyp } from '../../types';
import { kannGutschriftErstellen } from './aktionsMenueRegeln';
import { NeueRechnungMenueEintrag, StornierenMenueEintrag } from './StornoMenueEintraege';

const EINTRAG = 'w-full text-left px-4 py-2 text-sm flex items-center gap-2';
const TRENNER = <hr className="my-1 border-slate-100" />;

export interface DokumentAktionsMenueProps {
    dok: AusgangsGeschaeftsDokument;
    /** Menü zu (jede Aktion schließt es). */
    onSchliessen: () => void;
    /** „Öffnen (neuer Tab)“. */
    onOeffnen: () => void;
    /** Abschnitt nach „Öffnen“, der vom Ort abhängt: Folgedokumente im Projekt, „Umwandeln in“ in der Anfrage. */
    folgedokumente?: ReactNode;
    onGutschrift: (dok: AusgangsGeschaeftsDokument) => void;
    /** „Neue Rechnung daraus erstellen“ bzw. „Ersatz öffnen“ (siehe `NeueRechnungMenueEintrag`). */
    neueRechnung: {
        vorgaengerTyp?: AusgangsGeschaeftsDokumentTyp;
        laeuft: boolean;
        onAnlegen: (dok: AusgangsGeschaeftsDokument) => void | Promise<void>;
        onOeffnen: (dokumentId: number) => void;
    };
    /** Nur wo storniert werden darf (Projekt); fehlt es, gibt es keinen Eintrag. */
    onStornieren?: (dok: AusgangsGeschaeftsDokument) => void;
    onVerlauf: (dok: AusgangsGeschaeftsDokument) => void;
    /** Ob „Löschen“ erscheint; die Regel hängt vom Ort ab (`loeschbarImProjekt`, `loeschbarInAnfrage`). */
    loeschbar: boolean;
    onLoeschen: (dok: AusgangsGeschaeftsDokument) => void;
}

/**
 * Aktionsmenü einer Dokumentkarte (Projekt-Dokumentliste und `DokumentHierarchie`).
 * Reihenfolge: Öffnen, Folgedokumente, Gutschrift, neue Rechnung, Stornieren, Verlauf, Löschen.
 */
export function DokumentAktionsMenue(props: DokumentAktionsMenueProps) {
    const { dok, onSchliessen, neueRechnung } = props;
    return (
        <div
            className="absolute right-4 top-4 bg-white rounded-lg shadow-xl border border-slate-200 py-2 z-20 min-w-[220px]"
            onClick={(e) => e.stopPropagation()}
        >
            <button
                type="button"
                className={`${EINTRAG} text-slate-700 hover:bg-rose-50 hover:text-rose-700`}
                onClick={() => { props.onOeffnen(); onSchliessen(); }}
            >
                <FileText className="w-4 h-4" />
                Öffnen (neuer Tab)
            </button>

            {props.folgedokumente}

            {kannGutschriftErstellen(dok) && (
                <>
                    {TRENNER}
                    <button
                        type="button"
                        className={`${EINTRAG} text-slate-700 hover:bg-rose-50 hover:text-rose-700`}
                        onClick={() => { onSchliessen(); props.onGutschrift(dok); }}
                    >
                        <HandCoins className="w-4 h-4" />
                        Gutschrift erstellen
                    </button>
                </>
            )}

            <NeueRechnungMenueEintrag
                dok={dok}
                vorgaengerTyp={neueRechnung.vorgaengerTyp}
                laeuft={neueRechnung.laeuft}
                onAnlegen={(d) => { void Promise.resolve(neueRechnung.onAnlegen(d)).then(onSchliessen); }}
                onOeffnen={(id) => { neueRechnung.onOeffnen(id); onSchliessen(); }}
            />

            {props.onStornieren && (
                <StornierenMenueEintrag dok={dok} onStornieren={(d) => { onSchliessen(); props.onStornieren?.(d); }} />
            )}

            {/* Verlauf: immer verfügbar (Steuerprüfung) */}
            {TRENNER}
            <button
                type="button"
                className={`${EINTRAG} text-slate-700 hover:bg-slate-50`}
                onClick={() => { props.onVerlauf(dok); onSchliessen(); }}
            >
                <Clock className="w-4 h-4" />
                Verlauf anzeigen
            </button>

            {props.loeschbar && (
                <>
                    {TRENNER}
                    <button
                        type="button"
                        className={`${EINTRAG} text-red-600 hover:bg-red-50`}
                        onClick={() => { props.onLoeschen(dok); onSchliessen(); }}
                    >
                        <Trash2 className="w-4 h-4" />
                        Löschen
                    </button>
                </>
            )}
        </div>
    );
}
