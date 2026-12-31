import { AlertCircle, Plus } from 'lucide-react';
import { PdfDialogRahmen } from '../../components/pdfDialog/PdfDialogRahmen';
import { Button } from '../../components/ui/button';
import { DialogEbene } from '../../components/ui/dialog';
import { useVerwerfenFrage } from '../../hooks/useVerwerfenFrage';
import { aendereTeil, fuegeTeilHinzu, istGeaendert, loescheTeil, MAX_TEILE, offeneSeitenIn, schalteSeite, seitenFehler, seitenVon, teilLoeschGrund, verschiebeZeile } from './aufteilungEntwurf';
import { SeitenWahl } from './SeitenWahl';
import { TeilFormular } from './TeilFormular';
import { useAufteilung } from './useAufteilung';
import { offeneSeitenText } from './zeugnisTexte';
import type { Zeugnis } from './zeugnisTypen';

/** „Dokument bearbeiten“ liegt mit z-50 fest über der Seite, dieser Dialog muss darüber liegen. */
const UEBER_DOKUMENT_Z_INDEX = 50;

interface Props {
    zeugnis: Zeugnis;
    /** Neuer Stand vom Server, nach dem Speichern oder einer fremden Änderung. */
    onStand: (zeugnis: Zeugnis) => void;
    onSchliessen: () => void;
}

/** Welche Seiten der PDF gehören zu welchem Zeugnis? Links die Teile, rechts die Seiten zum Anklicken. */
export function AufteilungDialog({ zeugnis, onStand, onSchliessen }: Props) {
    const { entwurf, setEntwurf, aktiv, setAktiv, konflikt, sendet, sperrgrund, speichern, verwirf } = useAufteilung(zeugnis, onStand, onSchliessen);
    const frage = useVerwerfenFrage();
    const gesamt = zeugnis.seitenGesamt;
    const offen = offeneSeitenText(offeneSeitenIn(entwurf, gesamt));
    const voll = entwurf.teile.length >= MAX_TEILE;
    const teilOptionen = entwurf.teile.map((t, i) => ({ value: t.schluessel, label: `Teil ${i + 1}` }));

    const schliesse = async () => {
        if (!istGeaendert(entwurf, zeugnis) || await frage()) onSchliessen();
    };

    const neuerTeil = () => {
        const neu = fuegeTeilHinzu(entwurf, gesamt);
        setEntwurf(neu);
        setAktiv(neu.teile[neu.teile.length - 1].schluessel);
    };

    return (
        <DialogEbene ueberZIndex={UEBER_DOKUMENT_Z_INDEX}>
            <PdfDialogRahmen
                titel="Aufteilung bearbeiten" beschreibung="Sag, welche Seiten zu welchem Zeugnis gehören. Die Original-PDF bleibt, wie sie ist."
                sendet={sendet} sperrgrund={sperrgrund} speichernText="Speichern" onSpeichern={() => void speichern()} onSchliessen={() => void schliesse()}
                formular={() => (
                    <>
                        {konflikt && (
                            <div role="alert" className="space-y-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
                                <p className="flex gap-2">
                                    <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                                    <span>{konflikt}</span>
                                </p>
                                <Button type="button" variant="outline" size="sm" onClick={verwirf}>Eingaben verwerfen</Button>
                            </div>
                        )}
                        {entwurf.teile.map((teil, i) => (
                            <TeilFormular
                                key={teil.schluessel} teil={teil} nr={i + 1} aktiv={teil.schluessel === aktiv}
                                seitenFehler={seitenFehler(teil, gesamt)} loeschGrund={teilLoeschGrund(entwurf, teil)} teilOptionen={teilOptionen}
                                onAktiv={() => setAktiv(teil.schluessel)}
                                onAendern={felder => setEntwurf(alt => aendereTeil(alt, teil.schluessel, felder))}
                                onLoeschen={() => setEntwurf(alt => loescheTeil(alt, teil.schluessel))}
                                onZeile={(zeileId, nach) => {
                                    setEntwurf(alt => verschiebeZeile(alt, zeileId, nach));
                                    // Als Nächstes kommen die Seiten dieses Teils dran, nicht die des alten.
                                    setAktiv(nach);
                                }}
                            />
                        ))}
                        <Button type="button" variant="outline" size="sm" onClick={neuerTeil} disabled={voll} title={voll ? `Höchstens ${MAX_TEILE} Teile.` : undefined}>
                            <Plus className="h-4 w-4" aria-hidden="true" />
                            Teil hinzufügen
                        </Button>
                        <p aria-live="polite" className="text-sm text-slate-700">{offen ?? 'Alle Seiten gehören zu einem Zeugnis.'}</p>
                        {sperrgrund && <p className="text-sm text-slate-600">{sperrgrund}</p>}
                    </>
                )}
                pdfSpalte={(
                    <div className="h-full rounded-lg bg-slate-50 p-4 lg:overflow-y-auto">
                        <SeitenWahl
                            url={zeugnis.originalUrl} gesamt={gesamt ?? 1} teile={entwurf.teile.map(seitenVon)}
                            aktiverTeil={entwurf.teile.findIndex(t => t.schluessel === aktiv)}
                            onSeite={seite => setEntwurf(alt => schalteSeite(alt, aktiv, seite))}
                        />
                    </div>
                )}
            />
        </DialogEbene>
    );
}
