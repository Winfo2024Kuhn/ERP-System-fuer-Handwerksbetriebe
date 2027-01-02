import { FileText, Loader2 } from 'lucide-react';
import { DateiAuswahl } from '../../../../components/dokumentPruefen/DateiAuswahl';
import type { DateiRegel } from '../../../../components/dokumentPruefen/dateiRegel';
import { LeseAnzeige } from '../../../../components/dokumentPruefen/LeseAnzeige';
import { leseText } from '../../../../components/dokumentPruefen/lesen';
import { PruefRahmen } from '../../../../components/dokumentPruefen/PruefRahmen';
import { VorigerStand } from '../../../../components/dokumentPruefen/VorigerStand';
import { Zweispalter } from '../../../../components/dokumentPruefen/Zweispalter';
import { Button } from '../../../../components/ui/button';
import { HintergrundInfo } from '../../../../components/ui/info-button';
import { LadenOderFehler } from '../../../../components/ui/laden-oder-fehler';
import { useKiFunktionAktiv } from '../../../ki/useKiAktiv';
import { istXmlDatei } from '../erechnungRegeln';
import { andereBestellnummer } from './dokumentFormular';
import { DokumentAngaben } from './DokumentAngaben';
import { nummerWort } from './dokumentWoerter';
import { GewaehlteDatei } from './GewaehlteDatei';
import { hatGelesen } from './leseHinweis';
import { PruefHinweise } from './PruefHinweise';
import { useDokumentHochladen, type HochladenZiel } from './useDokumentHochladen';

const HINTERGRUND = 'Das Programm liest die Datei und füllt die Angaben aus. E-Rechnungen liest es direkt, alles andere liest die KI. Ist die KI aus, trägst du die Angaben selbst ein. Gespeichert ist bis dahin nichts.';
const GENAU = 'Gespeichert wird genau das, was im Fenster steht.';
const GENEHMIGUNG = 'Prüfen ist keine Genehmigung: Die Rechnung wird wie bisher getrennt genehmigt.';
const WIRKUNG = `${GENAU} ${GENEHMIGUNG}`;
/** Nur an der Bestellung liest das Programm nach dem Speichern die Positionen nach. */
const WIRKUNG_BESTELLUNG = `${GENAU} Danach liest das Programm im Hintergrund noch die Positionen für Artikelpreise und Lieferscheine, deine Angaben bleiben dabei stehen. ${GENEHMIGUNG}`;

interface Props {
    titel: string;
    /** Name der Dateiauswahl, z. B. „Rechnungsdatei“. */
    beschriftung: string;
    regel: DateiRegel;
    /** `null`, solange die Bestellung noch lädt. */
    ziel: HochladenZiel | null;
    /** Die Bestellung ließ sich nicht laden. */
    zielFehler?: string | null;
    onZielErneut?: () => void;
    onClose: () => void;
}

/** Datei wählen, lesen lassen, links ansehen und rechts prüfen, speichern. Gleich für Lieferant und Bestellung. */
export function DokumentHochladenFenster({ titel, beschriftung, regel, ziel, zielFehler = null, onZielErneut, onClose }: Props) {
    const kiAktiv = useKiFunktionAktiv('DOKUMENT_ANALYSE');
    const h = useDokumentHochladen(ziel, onClose);
    const { pruefung, teil, gesamt, speichert, fehler } = h;
    const analyse = h.eintrag?.analyzeResponse ?? null;
    const bestellung = ziel?.bestellung;
    const ohneNummer = !pruefung?.f.dokumentNummer.trim();
    const mehrere = pruefung !== null && gesamt > 1;
    const letzte = !pruefung || pruefung.nr + 1 >= gesamt;
    const folge = ohneNummer ? `Trag noch die ${nummerWort(pruefung?.f.dokumentTyp ?? 'RECHNUNG')} ein.`
        : Object.keys(h.feldFehler).length > 0 ? 'Prüf die rot markierten Angaben.'
            : bestellung ? `Die Rechnung hängt danach an ${bestellung.dokument}.` : 'Steht danach beim Lieferanten unter „Dokumente“.';

    return (
        <PruefRahmen titel={titel} rahmen={h.rahmen} gesperrt={speichert} info={<HintergrundInfo titel={titel} hintergrund={HINTERGRUND} wirkung={bestellung ? WIRKUNG_BESTELLUNG : WIRKUNG} />}
            kopf={mehrere && <><p className="text-sm font-medium tabular-nums text-slate-900">Rechnung {pruefung.nr + 1} von {gesamt}</p><VorigerStand text={h.zuletzt} /></>}>
            {!ziel ? <div className="flex-1 p-6"><LadenOderFehler text="Bestellung wird geladen" fehler={zielFehler} onErneut={onZielErneut ?? onClose} /></div> : !teil ? (
                <DateiAuswahl beschriftung={beschriftung} regel={regel} onDatei={h.lies}
                    erklaerung={kiAktiv ? 'Die KI liest die Datei und füllt die Angaben aus. Du prüfst sie, bevor etwas gespeichert wird.' : 'E-Rechnungen liest das Programm selbst. Bei allen anderen Dateien trägst du die Angaben ein.'} />
            ) : (
                <Zweispalter name="Angaben prüfen" ansehen="Datei ansehen"
                    links={<GewaehlteDatei datei={teil.datei} lieferantId={ziel.lieferantId} />}
                    fuss={<>
                        {fehler && <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">{fehler}</p>}
                        {pruefung && <p role="status" className={ohneNummer ? 'text-sm font-medium text-slate-900' : 'text-sm text-slate-700'}>{folge}</p>}
                        <div className="flex items-center gap-2">
                            <Button type="button" variant="outline" className="min-h-11 lg:min-h-10" disabled={speichert} onClick={h.rahmen.schliesse}>Abbrechen</Button>
                            {mehrere && <Button type="button" variant="outline" className="min-h-11 lg:min-h-10" disabled={speichert} title="Diese Rechnung nicht speichern, z. B. wenn es sie schon gibt" onClick={() => void h.ueberspringe()}>Überspringen</Button>}
                            {/* Der zweite Klick eines Doppelklicks träfe schon die nächste Rechnung. */}
                            {pruefung && <Button type="button" className="min-h-11 flex-1 lg:min-h-10" disabled={speichert || ohneNummer} title={ohneNummer ? folge : undefined} onClick={(e) => { if (e.detail < 2) void h.speichere(); }}>
                                {speichert && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}{speichert ? 'Wird gespeichert …' : letzte ? 'Speichern' : 'Speichern & nächste'}
                            </Button>}
                        </div>
                    </>}>
                    <div className="space-y-5">
                        <div className="flex items-center gap-2">
                            <FileText className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
                            <p className="min-w-0 flex-1 truncate text-sm text-slate-700" title={teil.datei.name}>{teil.datei.name}</p>
                            {h.andereDatei && <Button type="button" variant="ghost" size="sm" className="text-rose-700 max-lg:min-h-11" onClick={h.andereDatei}>Andere Datei</Button>}
                        </div>
                        {h.liest || !pruefung ? <LeseAnzeige text={leseText(kiAktiv && !istXmlDatei(teil.datei))} onSelbst={h.selbstEintragen} /> : (
                            <>
                                <PruefHinweise ausgang={pruefung.ausgang} analyse={analyse} kiAktiv={kiAktiv} nurRechnung={Boolean(bestellung)} ganzeDateiMit={teil.ganzeDatei ? gesamt : null} />
                                {bestellung && (
                                    <dl className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-4 gap-y-1 rounded-lg bg-slate-50 p-3 text-sm">
                                        <dt className="text-slate-700">Lieferant</dt><dd className="break-words font-medium text-slate-900">{bestellung.lieferantName}</dd>
                                        <dt className="text-slate-700">Gehört zu</dt><dd className="break-words font-medium text-slate-900">{bestellung.dokument}</dd>
                                    </dl>
                                )}
                                <DokumentAngaben key={pruefung.nr} f={pruefung.f} setze={h.setze} fehler={h.feldFehler} gelesen={hatGelesen(analyse)} festeArt={Boolean(bestellung)}
                                    andereBestellnummer={bestellung ? andereBestellnummer(analyse, bestellung.bestellnummer) : null} gesperrt={speichert} />
                            </>
                        )}
                    </div>
                </Zweispalter>
            )}
        </PruefRahmen>
    );
}
