import { useState } from 'react';
import { FileOutput, RefreshCw } from 'lucide-react';
import { normalisiereKonfiguration, pruefeKonfiguration, zumSpeichern } from '../../../../features/monatsabschluss/datevRegeln';
import type { Konfiguration } from '../../../../features/monatsabschluss/types';
import { KartenFuss } from '../../../themen/KartenFuss';
import { Button } from '../../../ui/button';
import { SegmentAuswahl } from '../../../ui/segment-auswahl';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import { useEinstellung, type Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { DatevLohnarten } from './datev/DatevLohnarten';
import { DatevMitarbeiter } from './datev/DatevMitarbeiter';
import { DatevZugang } from './datev/DatevZugang';
import { EinstellungenFehler, zeiterfassungApi } from './zeiterfassungApi';
import { teilAusMeldung, type DatevTeil } from './zeiterfassungStand';
import { DatevEinrichtenInfo } from './ZeiterfassungInfos';

const TEILE: { wert: DatevTeil; text: string }[] = [
    { wert: 'zugang', text: 'Zugang & Stunden' },
    { wert: 'lohnarten', text: 'Lohnarten' },
    { wert: 'mitarbeiter', text: 'Mitarbeiter' },
];

/** Vergleichsform: Was tatsächlich gespeichert würde, in fester Reihenfolge. */
function vergleichsform(c: Konfiguration): string {
    const gespeichert = zumSpeichern(c);
    return JSON.stringify({ ...gespeichert, personalnummern: [...gespeichert.personalnummern].sort((a, b) => a.mitarbeiterId - b.mitarbeiterId) });
}
const gleich = (a: Konfiguration, b: Konfiguration) => vergleichsform(a) === vergleichsform(b);

/**
 * Einstellungen → Zeiterfassung: „Stunden ans Steuerbüro & DATEV“.
 *
 * <p>Drei Teile, ein Entwurf, ein Speichern: Umschalten zwischen den Teilen
 * verwirft nichts. Meldet die Prüfung oder der Server einen Fehler, öffnet
 * sich der Teil, in dem er steckt.</p>
 *
 * <p>Alles hängt an einer Konfiguration mit Versionsnummer. Hat jemand
 * anderes inzwischen gespeichert, antwortet der Server mit 409; der Entwurf
 * bleibt dann stehen und wird erst auf ausdrücklichen Wunsch neu geladen.</p>
 */
export function DatevEinstellungenKarte({ einstellung, onSaved }: { einstellung: Einstellung<Konfiguration>; onSaved?: () => void }) {
    const mitarbeiter = useEinstellung('datev-mitarbeiter', zeiterfassungApi.ladeMitarbeiter, 'Die Mitarbeiter konnten nicht geladen werden.');
    const { wert: config, geaendert, speichert, fehler, aendern, verwerfen, melde, speichern } = useEntwurf(einstellung, { onSaved, gleich });
    const [teil, setTeil] = useState<DatevTeil>('zugang');
    const [konflikt, setKonflikt] = useState(false);

    const oeffneTeilZu = (meldung: string) => setTeil((offen) => teilAusMeldung(meldung) ?? offen);

    const sichern = async () => {
        if (!config) return;
        setKonflikt(false);
        const problem = pruefeKonfiguration(config, (id) => mitarbeiter.wert?.find((m) => m.id === id)?.name ?? `Mitarbeiter ${id}`);
        if (problem) {
            oeffneTeilZu(problem);
            return melde(problem);
        }
        const ergebnis = await speichern(async (c) => normalisiereKonfiguration(await zeiterfassungApi.speichereDatev(zumSpeichern(c))), {
            erfolg: 'DATEV-Einstellungen gespeichert.',
            fehler: 'Die DATEV-Einstellungen konnten nicht gespeichert werden.',
        });
        if ('neu' in ergebnis || !(ergebnis.fehler instanceof Error)) return;
        setKonflikt(ergebnis.fehler instanceof EinstellungenFehler && ergebnis.fehler.status === 409);
        oeffneTeilZu(ergebnis.fehler.message);
    };

    /** Holt den Stand des anderen; der eigene Entwurf wird dabei verworfen. */
    const neuLaden = () => {
        setKonflikt(false);
        verwerfen();
        einstellung.neuLaden();
    };

    const teilProps = config && { config, speichert, onChange: aendern };
    return (
        <EinstellungsKarte
            icon={<FileOutput aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Stunden ans Steuerbüro & DATEV"
            info={<DatevEinrichtenInfo />}
            satz="Im Monatsabschluss werden die Stunden als DATEV-Datei (LODAS) fürs Steuerbüro erstellt."
            aktion={config && <SegmentAuswahl beschriftung="Teil der DATEV-Einstellungen" optionen={TEILE} wert={teil} onChange={(neu) => setTeil(neu as DatevTeil)} />}
            stand={einstellung}
            speichert={speichert}
            fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void sichern()} was="den DATEV-Einstellungen" />}
        >
            {fehler && (
                <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
                    {fehler}
                    {konflikt && (
                        <Button variant="outline" size="sm" onClick={neuLaden}>
                            <RefreshCw aria-hidden="true" className="h-4 w-4" />
                            Neu laden
                        </Button>
                    )}
                </div>
            )}
            {teilProps && teil === 'zugang' && <DatevZugang {...teilProps} />}
            {teilProps && teil === 'lohnarten' && <DatevLohnarten {...teilProps} />}
            {teilProps && teil === 'mitarbeiter' && <DatevMitarbeiter mitarbeiter={mitarbeiter} {...teilProps} />}
        </EinstellungsKarte>
    );
}
