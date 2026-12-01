import type { SyntheticEvent } from 'react';
import { HintergrundInfo } from '../../components/ui/info-button';
import type { AusgangsGeschaeftsDokument } from '../../types';
import { ERSATZ_INFO } from './stornoRegeln';

type ErsatzFelder = Pick<AusgangsGeschaeftsDokument, 'ersatzFuerId' | 'ersatzFuerNummer' | 'ersetztDurchId' | 'ersetztDurchNummer'>;

/** Die Dokumentkarte öffnet bei Klick ihr Menü und bei Doppelklick den Editor: hier nicht. */
const anhalten = (e: SyntheticEvent) => e.stopPropagation();

function NummerKnopf({ id, nummer, onOeffnen }: { id: number; nummer: string; onOeffnen: (id: number) => void }) {
    return (
        <button
            type="button"
            onClick={() => onOeffnen(id)}
            aria-label={`${nummer} im Editor öffnen`}
            title={`${nummer} im Editor öffnen`}
            className="rounded font-medium text-slate-700 underline underline-offset-2 hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
        >
            {nummer}
        </button>
    );
}

/**
 * Kleine Zeile an der Dokumentkarte: „Ersatz für RE-…“ an der neuen Rechnung (mit Info),
 * „Ersetzt durch RE-…“ an der stornierten. Die Nummer öffnet das Dokument im Editor.
 */
export function ErsatzHinweis({ dok, onOeffnen }: { dok: ErsatzFelder; onOeffnen: (dokumentId: number) => void }) {
    const fuer = dok.ersatzFuerId != null && dok.ersatzFuerNummer ? { id: dok.ersatzFuerId, nummer: dok.ersatzFuerNummer } : null;
    const durch = dok.ersetztDurchId != null && dok.ersetztDurchNummer ? { id: dok.ersetztDurchId, nummer: dok.ersetztDurchNummer } : null;
    if (!fuer && !durch) return null;
    return (
        <div className="mt-1 flex flex-col gap-0.5 text-xs text-slate-600" onClick={anhalten} onDoubleClick={anhalten}>
            {fuer && (
                <p className="flex items-center gap-1">
                    <span>Ersatz für</span>
                    <NummerKnopf id={fuer.id} nummer={fuer.nummer} onOeffnen={onOeffnen} />
                    <HintergrundInfo {...ERSATZ_INFO} />
                </p>
            )}
            {durch && (
                <p className="flex items-center gap-1">
                    <span>Ersetzt durch</span>
                    <NummerKnopf id={durch.id} nummer={durch.nummer} onOeffnen={onOeffnen} />
                </p>
            )}
        </div>
    );
}
