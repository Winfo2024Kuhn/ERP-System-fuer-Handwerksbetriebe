import { AlertTriangle, PencilLine } from 'lucide-react';
import { ABSCHREIBUNG_SCHLUESSEL, betragFeldId } from './gemeinkostenZeilen';
import { HINWEIS_KNOPF } from './SchrittKarte';
import { AbschreibungInfo } from './stundensatzInfos';

/** Springt in das Betragsfeld der Abschreibung (scrollt dorthin und setzt den Fokus). */
function springeZurAbschreibung() {
    const feld = document.getElementById(betragFeldId(ABSCHREIBUNG_SCHLUESSEL));
    if (!feld) return;
    feld.scrollIntoView?.({ block: 'center' });
    feld.focus({ preventScroll: true });
}

/** Amber Hinweis über der Kostentabelle, solange die Abschreibung im BWA-Modus fehlt. */
export function AbschreibungHinweis() {
    return (
        <div role="status" className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-amber-200 bg-amber-50 p-4">
            <div className="flex min-w-0 flex-1 items-start gap-2 text-sm text-amber-900">
                <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                <span>
                    <span className="font-semibold">Abschreibungen fehlen noch.</span>{' '}
                    Der Steuerberater bucht sie erst zum Jahresende. Bitte den Jahresbetrag aus dem letzten Jahresabschluss eintragen.
                </span>
                <AbschreibungInfo />
            </div>
            <button type="button" className={HINWEIS_KNOPF} onClick={springeZurAbschreibung}>
                <PencilLine aria-hidden="true" className="h-4 w-4" />
                Betrag eintragen
            </button>
        </div>
    );
}
