import { useState } from 'react';
import DocumentPreviewModal from '../../../../components/DocumentPreviewModal';
import { Aufklappbar } from '../../../../components/ui/aufklappbar';
import { ImageViewer } from '../../../../components/ui/image-viewer';
import { passtText, teilePositionen } from '../ergebnis';
import type { Nachweis } from '../wareneingangTypen';
import { DokumentListe } from './DokumentListe';
import { ErgebnisKopf } from './ErgebnisKopf';
import { FotoReihe } from './FotoReihe';
import { PositionenTabelle } from './PositionenTabelle';
import { VerlaufListe } from './VerlaufListe';

const TITEL = 'text-base font-semibold text-slate-900';

/** Inhalt einer Lieferung: Ergebnis, Auffälliges, Passendes, Papiere, Verlauf. In dieser Reihenfolge. */
export function NachweisInhalt({ nachweis, onKlaeren }: { nachweis: Nachweis; onKlaeren: () => void }) {
    const [foto, setFoto] = useState<number | null>(null);
    const [vorschau, setVorschau] = useState<{ url: string; title: string } | null>(null);
    const { kontrolle, positionen, fotos, dokumente, verlauf, verlaufGesamt, nurTeil } = nachweis;
    const { auffaellig, passend } = teilePositionen(positionen);
    const tabelle = { fotos, kontrolliert: kontrolle !== null, onFoto: (f: { id: number }) => setFoto(f.id) };
    const fotoGruppen = [
        { titel: 'Fotos zur ganzen Lieferung', zu: 'der ganzen Lieferung', fotos: fotos.filter(f => f.positionId === null) },
        // Ein Foto, dessen Position hier nicht steht (Ausschnitt im Projekt), darf nicht verschwinden
        { titel: 'Fotos zu anderen Positionen', zu: 'anderen Positionen', fotos: fotos.filter(f => f.positionId !== null && !positionen.some(p => p.id === f.positionId)) },
    ].filter(g => g.fotos.length > 0);
    const bilder = fotos.map((f, i) => ({ url: f.url, name: `Foto ${i + 1}` }));
    const index = fotos.findIndex(f => f.id === foto);
    const passtTitel = passtText(passend.length, auffaellig.length > 0, kontrolle !== null);

    return (
        <div className="space-y-6">
            <ErgebnisKopf nachweis={nachweis} onKlaeren={onKlaeren} />
            {nurTeil && <p className="text-sm text-slate-600">Hier stehen nur die Positionen dieses Projekts. Die Lieferung enthält noch weitere.</p>}
            {auffaellig.length > 0 && (
                <section className="space-y-3">
                    <h4 className={TITEL}>Das ist aufgefallen</h4>
                    <PositionenTabelle titel="Das ist aufgefallen" positionen={auffaellig} {...tabelle} />
                </section>
            )}
            {passend.length > 0 && (
                <Aufklappbar key={nachweis.lieferung.id} titel={passtTitel} startOffen={auffaellig.length === 0}>
                    <PositionenTabelle titel={passtTitel} positionen={passend} {...tabelle} />
                </Aufklappbar>
            )}
            {positionen.length === 0 && <p className="text-sm text-slate-600">Zu dieser Lieferung sind keine Positionen gespeichert. Öffne unten den Lieferschein.</p>}
            {fotoGruppen.map(g => (
                <section key={g.titel} className="space-y-3">
                    <h4 className={TITEL}>{g.titel}</h4>
                    <FotoReihe fotos={g.fotos} zu={g.zu} onOeffnen={f => setFoto(f.id)} />
                </section>
            ))}
            {dokumente.length > 0 && (
                <section className="space-y-3">
                    <h4 className={TITEL}>Dokumente</h4>
                    <DokumentListe dokumente={dokumente} onOeffnen={setVorschau} />
                </section>
            )}
            {verlauf.length > 0 && (
                <Aufklappbar titel={`Verlauf (${verlaufGesamt})`}>
                    <VerlaufListe key={`${nachweis.lieferung.id}-${kontrolle?.version}-${verlaufGesamt}`} nachweis={nachweis} />
                </Aufklappbar>
            )}
            {index >= 0 && <ImageViewer src={bilder[index].url} alt={bilder[index].name} images={bilder} startIndex={index} onClose={() => setFoto(null)} />}
            {vorschau && <DocumentPreviewModal doc={vorschau} onClose={() => setVorschau(null)} />}
        </div>
    );
}
