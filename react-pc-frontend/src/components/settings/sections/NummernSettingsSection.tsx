import { useEffect, useRef } from 'react';
import { Hash, Scale } from 'lucide-react';
import { Button } from '../../ui/button';
import { SegmentAuswahl } from '../../ui/segment-auswahl';
import { useToast } from '../../ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { useNavigationsSperre } from '../../../hooks/useNavigationsSperre';
import { SectionLoading, SettingsCard } from '../settingsUi';
import type { VerlassenPruefung } from '../useReiterInAdresse';
import { holeNummernProtokoll } from './nummern/nummernApi';
import { NummernFormular } from './nummern/NummernFormular';
import { NummernProtokoll } from './nummern/NummernProtokoll';
import { NummernVorschauKarte } from './nummern/NummernVorschauKarte';
import { BEREICH_NAMEN, type NummernBereich } from './nummern/nummernTypen';
import { useNummernRegeln } from './nummern/useNummernRegeln';
import { ohneNummer, useNummernVorschau } from './nummern/useNummernVorschau';

const BEREICHE = (Object.keys(BEREICH_NAMEN) as NummernBereich[]).map((wert) => ({ wert, text: BEREICH_NAMEN[wert] }));

interface NummernSettingsSectionProps {
    /** Meldet die Rückfrage vor dem Reiterwechsel an, solange etwas ungespeichert ist. */
    onVerlassenPruefen: (pruefung: VerlassenPruefung | null) => void;
}

/**
 * Reiter „Nummern für Belege“: Muster und Zählweise der Nummern für Aufträge,
 * Dokumente und Anfragen, je Bereich getrennt. Prüfung und Beispiele kommen
 * vom Server, damit hier keine zweite Regelsammlung entsteht.
 */
export function NummernSettingsSection({ onVerlassenPruefen }: NummernSettingsSectionProps) {
    const toast = useToast();
    const protokoll = useNachladeListe('nummern-protokoll', holeNummernProtokoll, toast.error);
    const regeln = useNummernRegeln(protokoll.neuLaden);
    const { bereich, entwurf, geaendert, verlassenFragen } = regeln;
    const vorschau = useNummernVorschau(entwurf);

    useNavigationsSperre({
        // Reiterwechsel ändern nur den Teil hinter #, danach fragt die Reiterleiste selbst.
        sperren: ({ currentLocation, nextLocation }) => geaendert && currentLocation.pathname !== nextLocation.pathname,
        entscheiden: verlassenFragen,
        beimSchliessenWarnen: geaendert,
    });

    const fragenRef = useRef(verlassenFragen);
    useEffect(() => { fragenRef.current = verlassenFragen; });
    useEffect(() => {
        onVerlassenPruefen(geaendert ? () => fragenRef.current() : null);
        return () => onVerlassenPruefen(null);
    }, [geaendert, onVerlassenPruefen]);

    if (!entwurf) {
        if (!regeln.fehler) return <SectionLoading />;
        return (
            <div className="space-y-3 py-6 text-sm text-slate-700">
                <p>{regeln.fehler}</p>
                <Button variant="outline" size="sm" onClick={regeln.neuLaden} disabled={regeln.laedt}>Regeln erneut laden</Button>
            </div>
        );
    }

    return (
        <div className="space-y-6">
            <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]">
                <SettingsCard
                    icon={<Hash className="h-5 w-5 text-rose-600" />}
                    title="Nummern für Belege"
                    description="Leg fest, wie neue Nummern aussehen und wie sie hochzählen. Bestehende Nummern ändern sich nie."
                >
                    <div className="space-y-5">
                        <SegmentAuswahl
                            beschriftung="Nummern für"
                            optionen={BEREICHE}
                            wert={bereich}
                            onChange={(wert) => void regeln.wechsleBereich(wert as NummernBereich)}
                        />
                        <NummernFormular
                            key={bereich}
                            entwurf={entwurf}
                            onChange={regeln.setEntwurf}
                            vorschlagNaechste={vorschau.vorschau ? vorschau.vorschau.naechsteNummer : entwurf.regel.naechsteNummer}
                        />
                    </div>
                </SettingsCard>
                <div className="lg:sticky lg:top-4">
                    <NummernVorschauKarte
                        stand={vorschau}
                        ohneNummer={ohneNummer(entwurf.regel)}
                        geaendert={geaendert}
                        speichert={regeln.speichert}
                        onSpeichern={() => void regeln.speichern()}
                    />
                </div>
            </div>
            <div className="flex items-start gap-3 rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm text-slate-700">
                <Scale className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
                <div className="space-y-1">
                    <p>Rechnungsnummern dürfen nie doppelt vorkommen (§ 14 UStG). Lücken sind erlaubt, wenn du sie erklären kannst.</p>
                    <p>Jede Nummer wird nur einmal vergeben, auch wenn du einen Entwurf löschst. Alle Änderungen an diesen Einstellungen werden für die Steuerprüfung festgehalten.</p>
                </div>
            </div>
            <NummernProtokoll liste={protokoll} />
        </div>
    );
}
