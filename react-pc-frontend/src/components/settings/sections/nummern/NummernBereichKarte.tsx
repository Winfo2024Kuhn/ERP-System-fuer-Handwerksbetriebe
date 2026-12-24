import { Hash, Scale } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { ThemenKarte } from '../../../themen/ThemenKarte';
import { NummernFormular } from './NummernFormular';
import { NummernVorschauKarte } from './NummernVorschauKarte';
import { BEREICH_NAMEN, type NummernRegel } from './nummernTypen';
import { useNummernEntwurf } from './useNummernEntwurf';
import { ohneNummer, useNummernVorschau, type VorschauStand } from './useNummernVorschau';

interface NummernBereichKarteProps {
    regel: NummernRegel;
    onGespeichert: (neu: NummernRegel) => void;
    onVeraltet: () => void;
}

/** Was trotz Änderung gegen das Speichern spricht. Ist nur die Vorschau gestört, prüft der Server beim Speichern. */
function sperrgrund(stand: VorschauStand): string | null {
    if (stand.fehler) return null;
    if (!stand.aktuell) return 'Die Nummer wird gerade geprüft.';
    if (stand.vorschau && !stand.vorschau.gueltig) return stand.vorschau.meldung ?? 'So geht das Muster nicht.';
    return null;
}

/** Ein Bereich (Aufträge, Dokumente, Anfragen): Formular links, Beispiele vom Server rechts daneben. */
export function NummernBereichKarte({ regel, onGespeichert, onVeraltet }: NummernBereichKarteProps) {
    const { entwurf, setEntwurf, geaendert, speichert, speichern } = useNummernEntwurf({ regel, onGespeichert, onVeraltet });
    const vorschau = useNummernVorschau(entwurf);
    const name = BEREICH_NAMEN[regel.bereich];
    return (
        <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_18rem]">
            <ThemenKarte
                icon={<Hash className="h-5 w-5 text-rose-600" aria-hidden="true" />}
                titel={`Nummern für ${name}`}
                satz="Leg fest, wie neue Nummern aussehen und wie sie hochzählen. Bestehende Nummern ändern sich nie."
                fuss={(
                    <KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void speichern()}
                        gesperrt={sperrgrund(vorschau)} was={`den Nummern für ${name}`} />
                )}
            >
                <NummernFormular
                    entwurf={entwurf}
                    onChange={setEntwurf}
                    vorschlagNaechste={vorschau.vorschau ? vorschau.vorschau.naechsteNummer : entwurf.regel.naechsteNummer}
                />
            </ThemenKarte>
            <div className="space-y-4 xl:sticky xl:top-0">
                <NummernVorschauKarte stand={vorschau} ohneNummer={ohneNummer(entwurf.regel)} />
                <div className="flex items-start gap-3 px-1 text-sm text-slate-600">
                    <Scale className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
                    <div className="space-y-1">
                        <p>Rechnungsnummern dürfen nie doppelt vorkommen (§ 14 UStG). Lücken sind erlaubt, wenn du sie erklären kannst.</p>
                        <p>Jede Nummer wird nur einmal vergeben, auch wenn du einen Entwurf löschst. Alle Änderungen an diesen Einstellungen werden für die Steuerprüfung festgehalten.</p>
                    </div>
                </div>
            </div>
        </div>
    );
}
