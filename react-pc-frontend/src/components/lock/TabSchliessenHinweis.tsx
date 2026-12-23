import { CheckCircle2 } from 'lucide-react';

/** `nichtsOffen`: nur gelesen oder nichts zu speichern. */
export type SchliessAusgang = 'gespeichert' | 'verworfen' | 'nichtsOffen';

const TEXTE: Record<SchliessAusgang, string> = {
    gespeichert: 'Dokument gespeichert und freigegeben — du kannst diesen Tab jetzt schließen.',
    verworfen: 'Die letzten Änderungen sind verworfen — du kannst diesen Tab jetzt schließen.',
    nichtsOffen: 'Fertig — du kannst diesen Tab jetzt schließen.',
};

/**
 * Ruhige Vollbild-Seite, KEIN Modal -- wird anstelle des Editors gerendert,
 * wenn der X-Button-Ablauf (speichern -> Sperre freigeben -> Tab schliessen,
 * siehe document-editor/index.tsx) den Tab nicht selbst schliessen konnte.
 *
 * Hintergrund (Issue #82): auf manchen Systemen (z.B. macOS Safari) blockiert
 * der Browser `window.close()`, wenn das Skript den Tab nicht zweifelsfrei
 * selbst geoeffnet hat. Der Nutzer haette sonst keine Rueckmeldung -- diese
 * Seite sagt, was mit seinen Aenderungen passiert ist (`ausgang`), und macht den Tab bewusst ohne weitere Aktion "fertig zum Wegklicken".
 *
 * Bewusst keine eigene Aktion/kein Knopf: die Sperre ist zu diesem Zeitpunkt
 * schon freigegeben, es gibt nichts mehr zu tun
 * ausser den Tab von Hand zu schliessen.
 */
export function TabSchliessenHinweis({ ausgang }: { ausgang: SchliessAusgang }) {
    return (
        <div className="fixed inset-0 z-50 bg-slate-50 flex flex-col items-center justify-center gap-4 px-6 text-center">
            <div className="p-4 bg-rose-100 rounded-full">
                <CheckCircle2 className="w-8 h-8 text-rose-600" aria-hidden="true" />
            </div>
            <p role="status" className="max-w-sm text-base text-slate-700 text-balance">
                {TEXTE[ausgang]}
            </p>
        </div>
    );
}

export default TabSchliessenHinweis;
