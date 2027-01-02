import { useEffect, useRef, useState } from 'react';
import { Info, Loader2, Lock, Trash2 } from 'lucide-react';
import { DateiVorschau } from '../../../components/dokumentPruefen/DateiVorschau';
import { Zweispalter } from '../../../components/dokumentPruefen/Zweispalter';
import { Button } from '../../../components/ui/button';
import { istBezahlbar } from '../../../components/kasse/zahlungsartRegeln';
import { cn } from '../../../lib/utils';
import type { Beleg, Sachkonto, Zahlungsart } from '../../../types';
import { BargeldHinweis } from '../../kasse/buchen/BargeldHinweis';
import { VerwerfenDialog } from '../GrundDialoge';
import { belegDateiUrl } from '../belegeApi';
import { AngabenAbschnitt } from './AngabenAbschnitt';
import { ArtAbschnitt } from './ArtAbschnitt';
import { AufteilungsTabelle } from './AufteilungsTabelle';
import { hatFesteKategorie, istBareinnahme } from './kassenWirkung';
import { KiStandHinweis } from './KiStandHinweis';
import { LieferantAbschnitt, LieferantFensterEbene, type LieferantFenster } from './LieferantAbschnitt';
import { useEnterAblauf } from './useEnterAblauf';
import { usePruefFormular, type Gespeichert } from './usePruefFormular';
import { WofuerAbschnitt } from './WofuerAbschnitt';
import { BareinnahmeHinweis, ZahlwegAbschnitt } from './ZahlwegAbschnitt';

export interface PruefStammdaten { sachkonten: Sachkonto[]; zahlungsarten: Zahlungsart[] }

interface Props {
    beleg: Beleg;
    stammdaten: PruefStammdaten;
    stand: { saldo: number; mindestbestand: number } | null;
    onStandNeu: () => void;
    /** Weitere Belege warten: Der Knopf führt zum nächsten. `null` = einzelner Beleg, kein Stapel. */
    weitere: boolean | null;
    /** Bar und nicht bar gemischt: Der Knopf spricht dann nur vom Speichern. */
    gemischt?: boolean;
    onUeberspringen: () => void;
    onUngespeichert: (ungespeichert: boolean) => void;
    onGespeichert: (ergebnis: Gespeichert) => void;
    onVerworfen: (beleg: Beleg) => void;
}

function knopfText(bar: boolean, weitere: boolean | null): string {
    if (weitere === null) return 'Speichern';
    if (bar) return weitere ? 'Eintragen & nächster Bon' : 'In die Kasse eintragen';
    return weitere ? 'Speichern & nächster Beleg' : 'Speichern';
}

/** Ein Beleg im Prüffenster: links ansehen, rechts von oben nach unten durchgehen, Folge lesen, speichern. */
export function PruefBeleg(props: Props) {
    const { beleg, stammdaten, stand, onStandNeu, weitere, gemischt, onUeberspringen, onUngespeichert, onGespeichert, onVerworfen } = props;
    const z = usePruefFormular({ beleg, stand, onUngespeichert, onGespeichert });
    const { f, setze, fest } = z;
    const [lieferantFenster, setLieferantFenster] = useState<LieferantFenster>(null);
    const [verwerfen, setVerwerfen] = useState(false);
    const flaeche = useRef<HTMLDivElement>(null);
    // Jeder neue Beleg bekommt den Fokus: Tasten wirken sofort, Vorleseprogramme lesen ihn vor.
    useEffect(() => { flaeche.current?.focus({ preventScroll: true }); }, []);

    const festeArt = hatFesteKategorie(beleg);
    const mitLieferant = f.art !== 'BELEG';
    const gesperrt = Boolean(z.hindernis || (z.luecke && !z.speichert));
    const knopf = useRef<HTMLButtonElement>(null);
    const { beiTaste, beiKlick, meldeZuSehen, hinweis } = useEnterAblauf({ gesperrt: gesperrt || z.speichert, onZumKnopf: () => knopf.current?.focus(), onSpeichern: () => z.speichere(true) });

    return (
        <>
            <Zweispalter ref={flaeche} name="Beleg prüfen" ansehen="Beleg ansehen" onKeyDown={beiTaste} onPointerDown={beiKlick}
                links={<DateiVorschau key={beleg.id} url={belegDateiUrl(beleg.id)} mimeType={beleg.mimeType} dateiname={beleg.originalDateiname} onBereit={meldeZuSehen} className="min-h-0 w-full flex-1" />}
                fuss={<>
                    {z.luecke && !z.hindernis && <BargeldHinweis luecke={z.luecke} onAufgefuellt={() => { z.vergissKonflikt(); onStandNeu(); }} />}
                    {z.absage && <p role="alert" className="flex gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-950"><Lock className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />{z.absage}</p>}
                    {!z.absage && <p role="status" data-testid="folge" className={cn('flex gap-2 text-sm', z.hindernis ? 'font-medium text-slate-900' : 'text-slate-700')}>
                        <Info className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />{z.hindernis ?? z.folge}
                    </p>}
                    <div className="flex items-center gap-2">
                        {weitere !== null && <Button type="button" variant="outline" className="min-h-11 lg:min-h-10" disabled={z.speichert} onClick={onUeberspringen}>Überspringen</Button>}
                        {/* Der zweite Klick eines Doppelklicks träfe schon den nächsten Beleg. */}
                        <Button ref={knopf} type="button" className="min-h-11 flex-1 lg:min-h-10" disabled={gesperrt || z.speichert} onClick={(e) => { if (e.detail < 2) z.speichere(true); }}>
                            {z.speichert && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}{knopfText(z.bar && !gemischt, weitere)}
                        </Button>
                    </div>
                    <p className="hidden min-h-4 text-xs text-slate-600 lg:block">{hinweis}</p>
                </>}>
                <div className="space-y-5">
                    {fest && <p className="flex gap-2 rounded-lg bg-slate-100 p-3 text-sm text-slate-700"><Lock className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />Dieser Beleg ist fest gebucht. Konto und Notiz kannst du noch bearbeiten, alles andere nur mit einem Storno.</p>}
                    <KiStandHinweis beleg={beleg} />
                    <AngabenAbschnitt beleg={beleg} f={f} setze={setze} fest={fest} fehler={z.feldFehler} absage={z.absage} />
                    <AufteilungsTabelle beleg={beleg} />
                    {!festeArt && <ArtAbschnitt f={f} setze={setze} gesperrt={fest} />}
                    {!festeArt && !fest && mitLieferant && <LieferantAbschnitt beleg={beleg} f={f} setze={setze} pflicht fenster={lieferantFenster} onFenster={setLieferantFenster} />}
                    {istBareinnahme(beleg) && !beleg.istUmbuchung && <BareinnahmeHinweis fest={fest} />}
                    {!festeArt && istBezahlbar(f.art) && <ZahlwegAbschnitt f={f} setze={setze} zahlungsarten={stammdaten.zahlungsarten} gesperrt={fest} vonKi={Boolean(beleg.kiZahlungsart) && beleg.kiZahlungsart === beleg.zahlungsart && !z.geaendert} />}
                    {z.bar && !beleg.istUmbuchung && <WofuerAbschnitt beleg={beleg} f={f} setze={setze} sachkonten={stammdaten.sachkonten} mitKostenziel={z.barausgabe && !fest} />}
                    {!festeArt && !fest && !mitLieferant && <LieferantAbschnitt beleg={beleg} f={f} setze={setze} pflicht={false} fenster={lieferantFenster} onFenster={setLieferantFenster} />}
                    {!fest && (
                        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 pt-3">
                            {z.zwischenspeicherbar && <Button type="button" variant="ghost" size="sm" className="max-lg:min-h-11" disabled={z.speichert || Object.keys(z.feldFehler).length > 0} onClick={() => z.speichere(false)}>Zwischenspeichern</Button>}
                            <Button type="button" variant="ghost" size="sm" className="ml-auto text-red-700 hover:bg-red-50 hover:text-red-800 max-lg:min-h-11" disabled={z.speichert} onClick={() => setVerwerfen(true)}><Trash2 className="h-4 w-4" aria-hidden="true" />Beleg verwerfen</Button>
                        </div>
                    )}
                </div>
            </Zweispalter>
            <LieferantFensterEbene beleg={beleg} f={f} setze={setze} fenster={lieferantFenster} onFenster={setLieferantFenster} />
            {verwerfen && <VerwerfenDialog beleg={beleg} name={f.beschreibung || beleg.lieferantName} onClose={() => setVerwerfen(false)} onVerworfen={() => { setVerwerfen(false); onUngespeichert(false); onVerworfen(beleg); }} />}
        </>
    );
}
