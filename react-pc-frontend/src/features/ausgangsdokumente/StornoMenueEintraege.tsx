import { Ban, CopyPlus, ExternalLink, Loader2 } from 'lucide-react';
import type { AusgangsGeschaeftsDokument, AusgangsGeschaeftsDokumentTyp } from '../../types';
import { kannNeueRechnungAusStorno, kannStornieren } from './stornoRegeln';

/** Gleiche Optik wie die übrigen Einträge im Aktionsmenü einer Dokumentkarte. */
const EINTRAG = 'w-full text-left px-4 py-2 text-sm flex items-center gap-2';
const SEKUNDAER = `${EINTRAG} text-slate-700 hover:bg-rose-50 hover:text-rose-700 disabled:cursor-wait disabled:text-slate-400 disabled:hover:bg-transparent`;

export interface NeueRechnungMenueEintragProps {
    dok: AusgangsGeschaeftsDokument;
    /** Bei einer Stornorechnung: Art des stornierten Originals (aus der geladenen Liste über `vorgaengerId`). */
    vorgaengerTyp?: AusgangsGeschaeftsDokumentTyp;
    /** Gerade wird für diese Rechnung der Entwurf angelegt. */
    laeuft: boolean;
    onAnlegen: (dok: AusgangsGeschaeftsDokument) => void;
    onOeffnen: (dokumentId: number) => void;
}

/**
 * Eintrag an einer stornierten Rechnung und an ihrer Stornorechnung: „Neue Rechnung daraus erstellen“
 * (der Server nimmt bei einer Stornorechnung deren Original), oder – wenn es
 * den Ersatz schon gibt – „Ersatz öffnen (RE-…)“. Sonst nichts.
 */
export function NeueRechnungMenueEintrag({ dok, vorgaengerTyp, laeuft, onAnlegen, onOeffnen }: NeueRechnungMenueEintragProps) {
    if (!kannNeueRechnungAusStorno(dok, vorgaengerTyp)) return null;
    const ersatzId = dok.ersetztDurchId;
    return (
        <>
            <hr className="my-1 border-slate-100" />
            {ersatzId != null ? (
                <button type="button" className={SEKUNDAER} onClick={() => onOeffnen(ersatzId)}>
                    <ExternalLink className="w-4 h-4" aria-hidden="true" />
                    {`Ersatz öffnen (${dok.ersetztDurchNummer ?? 'neue Rechnung'})`}
                </button>
            ) : (
                <button
                    type="button"
                    className={SEKUNDAER}
                    disabled={laeuft}
                    aria-busy={laeuft}
                    onClick={() => onAnlegen(dok)}
                >
                    {laeuft
                        ? <Loader2 className="w-4 h-4 motion-safe:animate-spin" aria-hidden="true" />
                        : <CopyPlus className="w-4 h-4" aria-hidden="true" />}
                    {laeuft ? 'Die neue Rechnung wird erstellt …' : 'Neue Rechnung daraus erstellen'}
                </button>
            )}
        </>
    );
}

export interface StornierenMenueEintragProps {
    dok: AusgangsGeschaeftsDokument;
    onStornieren: (dok: AusgangsGeschaeftsDokument) => void;
}

/** „Stornieren“ für gebuchte Rechnungen und Gutschriften, die noch nicht storniert sind. */
export function StornierenMenueEintrag({ dok, onStornieren }: StornierenMenueEintragProps) {
    if (!kannStornieren(dok)) return null;
    return (
        <>
            <hr className="my-1 border-slate-100" />
            <button type="button" className={`${EINTRAG} text-red-600 hover:bg-red-50`} onClick={() => onStornieren(dok)}>
                <Ban className="w-4 h-4" aria-hidden="true" />
                Stornieren
            </button>
        </>
    );
}
