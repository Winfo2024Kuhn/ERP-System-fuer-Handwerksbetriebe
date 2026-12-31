import { useId, useState } from 'react';
import { FileBadge, Pencil } from 'lucide-react';
import DocumentPreviewModal, { type PreviewDoc } from '../../components/DocumentPreviewModal';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import { VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { AufteilungDialog } from './AufteilungDialog';
import { MaterialDialog } from './MaterialDialog';
import { MaterialKnopf } from './MaterialKnopf';
import { StandHinweis } from './StandHinweis';
import { TeilKarte } from './TeilKarte';
import { useZeugnis } from './useZeugnis';
import type { MaterialZiel } from './zeugnisApi';
import { ZuordnungInfo } from './ZuordnungInfo';

function AufteilungInfo() {
    return (
        <HintergrundInfo
            titel="Mehrere Zeugnisse in einer PDF"
            hintergrund="Kommt eine PDF mit mehreren Zeugnissen, sucht die KI-Hilfe die Seiten zu jedem Zeugnis heraus. Die Original-PDF bleibt, wie sie ist. Klappt das Lesen nicht, meldet es die Glocke. Dann teilst du das Zeugnis von Hand auf und trägst das Material selbst ein."
            wirkung="Jedes Zeugnis lässt sich danach einzeln öffnen und einer Position zuordnen. Was du von Hand änderst, überschreibt das Programm nicht mehr. Zeugnisse, die schon vor dieser Funktion da waren, bleiben ganz."
        />
    );
}

/**
 * Inhalt eines Werkstoffzeugnisses im Dialog „Dokument bearbeiten“: die einzelnen Zeugnisse der PDF
 * und zu welchen Positionen sie gehören. Änderungen hier werden sofort gespeichert.
 */
export function ZeugnisAnsicht({ dokumentId, gesperrt }: { dokumentId: number; gesperrt: boolean }) {
    const id = useId();
    const { zeugnis, fehler, wartetNichtMehr, neuLaden, ersetze, ersetzeZeile } = useZeugnis(dokumentId);
    const [bearbeitet, setBearbeitet] = useState(false);
    const [material, setMaterial] = useState<MaterialZiel | null>(null);
    const [vorschau, setVorschau] = useState<PreviewDoc | null>(null);
    const darf = !!zeugnis?.darfBearbeiten && !gesperrt;
    const darfAendern = darf && zeugnis.stand !== 'WIRD_GELESEN';
    const nichtGelesen = zeugnis?.stand === 'NICHT_GELESEN';
    /** Nicht gelesen: Die nächsten Schritte stehen im Hinweis, nicht noch einmal daneben. */
    const aufteilenImHinweis = darfAendern && nichtGelesen && zeugnis.aufteilbar;
    const materialImHinweis = darfAendern && nichtGelesen && zeugnis.teile.length === 1;

    const aufteilenKnopf = zeugnis && (
        <Button type="button" variant="outline" size="sm" onClick={() => setBearbeitet(true)} disabled={!zeugnis.aufteilbar}
            aria-describedby={zeugnis.nichtAufteilbarGrund ? `${id}-grund` : undefined}>
            <Pencil className="h-4 w-4" aria-hidden="true" />
            Aufteilung bearbeiten
        </Button>
    );

    return (
        <section aria-labelledby={`${id}-titel`} className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-1.5">
                    <FileBadge className="h-4 w-4 text-slate-500" aria-hidden="true" />
                    <h3 id={`${id}-titel`} className="text-sm font-medium text-slate-700">Inhalt des Werkstoffzeugnisses</h3>
                    <AufteilungInfo />
                </div>
                {/* Ohne Grund gibt es an der Aufteilung nichts zu ändern, z. B. bei alten Zeugnissen. */}
                {darfAendern && !aufteilenImHinweis && (zeugnis.aufteilbar || zeugnis.nichtAufteilbarGrund) && (
                    <span title={zeugnis.nichtAufteilbarGrund ?? undefined}>{aufteilenKnopf}</span>
                )}
            </div>
            {darfAendern && zeugnis.nichtAufteilbarGrund && <p id={`${id}-grund`} className="text-sm text-slate-600">{zeugnis.nichtAufteilbarGrund}</p>}

            {!zeugnis && !fehler && (
                <div role="status" aria-label="Zeugnis wird geladen" className="space-y-2">
                    {[0, 1].map(i => <div key={i} className="h-20 rounded-lg bg-slate-100 motion-safe:animate-pulse" />)}
                </div>
            )}
            {!zeugnis && fehler && <VerbindungsHinweis text={fehler} onErneut={neuLaden} />}

            {zeugnis && (
                <>
                    <StandHinweis zeugnis={zeugnis} wartetNichtMehr={wartetNichtMehr} darf={darf} onNeuLaden={neuLaden} aktionen={(aufteilenImHinweis || materialImHinweis) && (
                        <>
                            {aufteilenImHinweis && aufteilenKnopf}
                            {materialImHinweis && <MaterialKnopf onClick={() => setMaterial({ teil: zeugnis.teile[0], zeile: null })} variant="outline" />}
                        </>
                    )} />
                    {zeugnis.teile.length > 0 && (
                        <p className="flex items-center gap-1.5 text-sm text-slate-600">
                            Zuordnung zu Lieferschein und Rechnung
                            <ZuordnungInfo />
                        </p>
                    )}
                    {zeugnis.teile.map(teil => (
                        <TeilKarte key={teil.id} teil={teil} darfBearbeiten={darf} darfMaterial={darfAendern} ohneHinzufuegen={materialImHinweis} nichtGelesen={nichtGelesen}
                            onZeile={ersetzeZeile} onMaterial={setMaterial} onNeuLaden={neuLaden}
                            onOeffnen={() => setVorschau({ url: teil.pdfUrl, title: `Werkstoffzeugnis ${teil.bezeichnung}` })} />
                    ))}
                </>
            )}

            {bearbeitet && zeugnis && <AufteilungDialog zeugnis={zeugnis} onStand={ersetze} onSchliessen={() => setBearbeitet(false)} />}
            {material && <MaterialDialog ziel={material} onGespeichert={() => { setMaterial(null); neuLaden(); }} onSchliessen={() => setMaterial(null)} />}
            {vorschau && <DocumentPreviewModal isPdf doc={vorschau} onClose={() => setVorschau(null)} />}
        </section>
    );
}
