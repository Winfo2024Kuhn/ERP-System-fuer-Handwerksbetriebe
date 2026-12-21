import { useState } from 'react';
import { FileSpreadsheet, ListChecks, PencilLine } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { BwaHochladenKnopf } from '../bwa/BwaHochladenKnopf';
import { BwaMonatJahrDialog } from '../bwa/BwaMonatJahrDialog';
import { BwaZeilenDialog } from '../bwa/BwaZeilenDialog';
import { legeBwaVonHandAn } from '../bwa/bwaApi';
import { leseQuelleText } from '../bwa/bwaFormat';
import { AbschreibungHinweis } from './AbschreibungHinweis';
import { GemeinkostenTabelle } from './GemeinkostenTabelle';
import { SchrittKarte } from './SchrittKarte';
import { ZusatzkostenKarte } from './ZusatzkostenKarte';
import { kostenQuelleText } from './rechenweg';
import { LaufendeKostenInfo } from './stundensatzInfos';
import { formatEur } from '../../lib/dezimalZahl';
import type { StundensatzErgebnis } from './stundensatzTypen';
import type { Speichere } from './useStundensatzDaten';

interface SchrittKostenProps {
    ergebnis: StundensatzErgebnis;
    speichere: Speichere;
    /** Nach Änderungen an einer BWA neu rechnen lassen. */
    neuLaden: () => void;
}

/** Schritt 2 „Laufende Kosten“: Quelle (BWA oder Belege), Kostenzeilen, zusätzliche Kosten. */
export function SchrittKosten({ ergebnis, speichere, neuLaden }: SchrittKostenProps) {
    const toast = useToast();
    const [bwaId, setBwaId] = useState<number | null>(null);
    const [vonHand, setVonHand] = useState(false);
    const { bwaStand, jahr } = ergebnis;

    const legeVonHandAn = (j: number, monat: number | null) => legeBwaVonHandAn(j, monat)
        .then(bwa => { setBwaId(bwa.id); return true; })
        .catch((e: unknown) => { toast.error(fehlerText(e, 'Die BWA konnte nicht gespeichert werden.')); return false; });

    return (
        <div className="space-y-4">
            <SchrittKarte
                titel="Laufende Kosten"
                info={<LaufendeKostenInfo />}
                beschreibung={(
                    <span className="flex items-start gap-2">
                        <FileSpreadsheet aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                        <span>
                            {kostenQuelleText(ergebnis)}
                            {bwaStand && <span className="text-slate-500"> Gelesen: {leseQuelleText(bwaStand.leseQuelle)}.</span>}
                        </span>
                    </span>
                )}
                aktionen={(
                    <>
                        <BwaHochladenKnopf jahr={jahr} onHochgeladen={bwa => { neuLaden(); setBwaId(bwa.id); }} />
                        <Button variant="outline" size="sm" onClick={() => setVonHand(true)}>
                            <PencilLine aria-hidden="true" className="h-4 w-4" />
                            Zeilen von Hand eintragen
                        </Button>
                        {bwaStand && (
                            <Button variant="outline" size="sm" onClick={() => setBwaId(bwaStand.bwaId)}>
                                <ListChecks aria-hidden="true" className="h-4 w-4" />
                                Zeilen ansehen und bearbeiten
                            </Button>
                        )}
                    </>
                )}
            >
                {ergebnis.abschreibungFehlt && <AbschreibungHinweis />}
                <GemeinkostenTabelle ergebnis={ergebnis} speichere={speichere} />
            </SchrittKarte>

            <ZusatzkostenKarte ergebnis={ergebnis} speichere={speichere} />

            <p className="text-right text-sm text-slate-600">
                Laufende und zusätzliche Kosten zusammen: <span className="font-semibold tabular-nums text-slate-900">{formatEur(ergebnis.gemeinkostenGesamt + ergebnis.zusatzkostenGesamt)}</span>
            </p>

            <BwaZeilenDialog bwaId={bwaId} onSchliessen={geaendert => { setBwaId(null); if (geaendert) neuLaden(); }} />
            {vonHand && (
                <BwaMonatJahrDialog
                    titel="BWA von Hand eintragen"
                    beschreibung={`Für welchen Monat stehen die Zahlen? Bei „Ganzes Jahr“ trägst du die Jahreswerte für ${jahr} ein.`}
                    bestaetigenText="Weiter zu den Zeilen"
                    jahr={jahr}
                    jahrFest
                    onBestaetigen={legeVonHandAn}
                    onSchliessen={() => setVonHand(false)}
                />
            )}
        </div>
    );
}
