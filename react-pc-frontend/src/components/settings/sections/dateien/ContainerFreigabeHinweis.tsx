import { useId } from 'react';
import { AlertTriangle, ArrowUp, Check, Network } from 'lucide-react';
import { Button } from '../../../ui/button';
import { InfoAbschnitt, InfoButton } from '../../../ui/info-button';

interface ContainerFreigabeHinweisProps {
    adresse: string;
    /** Im Feld „Netzwerk-Adresse“ steht schon die Adresse der Freigabe. */
    eingetragen: boolean;
    /** Gibt die Freigabe einen anderen Ordner frei als den, in dem das Programm ablegt? Sonst `null`. */
    abweichenderOrdner: { freigegeben: string; programm: string } | null;
    onEintragen: () => void;
}

/**
 * Ruhiger Hinweis auf die Ordner-Freigabe aus dem ERP-Paket, mit einem Klick als Netzwerk-Adresse
 * übernehmen. Gibt die Freigabe einen anderen Ordner frei als den, in dem das Programm seine Dateien
 * ablegt, gibt es keinen Knopf: Den Ordner hier umzustellen, ließe die vorhandenen Dateien im alten
 * Ordner zurück. Das muss der Administrator auf dem Server lösen.
 */
export function ContainerFreigabeHinweis({ adresse, eingetragen, abweichenderOrdner, onEintragen }: ContainerFreigabeHinweisProps) {
    const titelId = useId();
    return (
        <section
            aria-labelledby={titelId}
            className="mt-3 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm"
        >
            <div className="flex min-h-6 items-center gap-1.5">
                <h4 id={titelId} className="flex items-center gap-2 font-semibold text-slate-900">
                    <Network aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-500" />
                    Ordner-Freigabe des ERP ist eingeschaltet
                </h4>
                <ContainerFreigabeInfo />
            </div>
            <p className="mt-1 text-slate-600">Kollegen erreichen den Ordner unter dieser Adresse:</p>
            <p className="mt-1 break-all font-mono text-slate-800">{adresse}</p>
            {abweichenderOrdner ? (
                <p className="mt-3 flex items-start gap-2 text-amber-800">
                    <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
                    <span>
                        Die Freigabe gibt den Ordner{' '}
                        <span className="break-all font-mono">{abweichenderOrdner.freigegeben}</span> frei, das Programm
                        legt Zeichnungen aber in <span className="break-all font-mono">{abweichenderOrdner.programm}</span>{' '}
                        ab. So würden die Links ins Leere zeigen. Bitte den Administrator fragen: Er stellt die Freigabe
                        auf den bisherigen Ordner um oder zieht die Dateien um.
                    </span>
                </p>
            ) : (
                <div className="mt-3">
                    {eingetragen ? (
                        <p className="flex items-center gap-1.5 font-medium text-emerald-700">
                            <Check aria-hidden="true" className="h-4 w-4" />
                            Eingetragen
                        </p>
                    ) : (
                        <>
                            <Button variant="outline" size="sm" onClick={onEintragen}>
                                <ArrowUp aria-hidden="true" className="h-4 w-4" />
                                Diese Adresse eintragen
                            </Button>
                            <p className="mt-1.5 text-xs text-slate-500">
                                Danach speichern. Die PCs mit dem Hilfsprogramm übernehmen die neue Adresse beim
                                nächsten Öffnen einer Datei.
                            </p>
                        </>
                    )}
                </div>
            )}
        </section>
    );
}

function ContainerFreigabeInfo() {
    return (
        <InfoButton titel="Ordner-Freigabe des ERP">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Das ERP-Paket bringt eine eigene Ordner-Freigabe mit. Sie ist nur im eigenen Tailscale-Netz
                    erreichbar, im Büro wie unterwegs. Die tägliche Sicherung nimmt den Ordner automatisch mit.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Alle öffnen dieselbe Datei direkt im Ordner, es entstehen keine Kopien. Eine Windows-Freigabe oder
                    ein Windows-Konto braucht es dafür nicht. Bereits hochgeladene Zeichnungen und Tabellen bleiben, wo
                    sie sind. Nur der Weg dorthin ändert sich.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
