import type { ReactNode } from 'react';
import { Loader2, LockKeyhole, LockOpen, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import type { TagSperre } from './tagSperre';

interface Props {
    sperre: TagSperre;
    /** Nur bei abgeschlossenem Monat und mit Abschlussrecht. */
    onMonatsabschlussZuruecksetzen?: () => Promise<void>;
    onRegelNeuLaden?: () => void;
}

const knopfKlasse = 'border-amber-300 text-amber-900 hover:bg-amber-100 flex-shrink-0';

function Band({ children, aktion }: { children: ReactNode; aktion?: ReactNode }) {
    return (
        <div className="mx-6 mt-4 p-3 bg-amber-50 border border-amber-200 rounded-lg flex items-center justify-between gap-3 text-amber-800 text-sm">
            <div className="flex items-center gap-2">
                <LockKeyhole className="w-4 h-4 text-amber-600 flex-shrink-0" aria-hidden="true" />
                <span>{children}</span>
            </div>
            {aktion}
        </div>
    );
}

/** Hinweisband über einem Tag, der nur zum Ansehen offen ist: sagt den Grund und was man tun kann. */
export function TagSperreHinweis({ sperre, onMonatsabschlussZuruecksetzen, onRegelNeuLaden }: Props) {
    switch (sperre) {
        case 'MONAT_ABGESCHLOSSEN':
            return (
                <Band aktion={onMonatsabschlussZuruecksetzen && (
                    <Button size="sm" variant="outline" className={knopfKlasse} onClick={onMonatsabschlussZuruecksetzen}>
                        <LockOpen className="w-4 h-4 mr-1.5" />
                        Monatsabschluss zurücksetzen
                    </Button>
                )}>
                    Dieser Monat ist abgeschlossen (schreibgeschützt). Keine Buchungsänderungen möglich.
                </Band>
            );
        case 'NICHT_HEUTE':
            return (
                <Band aktion={(
                    <HintergrundInfo
                        titel="Zeiten nachträglich ändern"
                        hintergrund="Das Programm prüft bei jeder Änderung im Zeitkalender, ob die Buchung von heute ist. Es zählt der Tag in Deutschland. Admins sind ausgenommen."
                        wirkung="Du kannst nur Zeiten von heute eintragen, ändern oder löschen, eigene und die von Kollegen. Andere Tage übernimmt ein Admin. Er kann unter Einstellungen → Zeiterfassung auch umstellen, dass alle Zeiten nachträglich ändern dürfen."
                    />
                )}>
                    Dieser Tag ist nicht heute. Zeiten ändern kann hier nur ein Admin. Bitte melde dich bei einem Admin.
                </Band>
            );
        case 'REGEL_FEHLER':
            return (
                <Band aktion={onRegelNeuLaden && (
                    <Button size="sm" variant="outline" className={knopfKlasse} onClick={onRegelNeuLaden}>
                        <RefreshCw className="w-4 h-4 mr-1.5" />
                        Neu laden
                    </Button>
                )}>
                    Ob du diesen Tag ändern darfst, konnte nicht geprüft werden. Er ist deshalb nur zum Ansehen offen.
                </Band>
            );
        case 'REGEL_LAEDT':
            return (
                <p role="status" className="mx-6 mt-4 flex items-center gap-2 text-sm text-slate-600">
                    <Loader2 className="w-4 h-4 motion-safe:animate-spin" aria-hidden="true" />
                    Es wird geprüft, ob du diesen Tag ändern darfst …
                </p>
            );
    }
}
