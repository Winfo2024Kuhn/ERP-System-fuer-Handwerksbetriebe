import { CalendarClock, CalendarX } from 'lucide-react';
import { heuteIso, parseIsoDatum } from '../../../../lib/datum';
import { refreshNotifications } from '../../../../lib/notificationRefresh';
import { KartenFuss } from '../../../themen/KartenFuss';
import { Button } from '../../../ui/button';
import { DatePicker } from '../../../ui/datepicker';
import { Label } from '../../../ui/label';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { zeiterfassungApi, type ZeiterfassungStart } from './zeiterfassungApi';
import { tagText } from './zeiterfassungStand';
import { StartDerZeiterfassungInfo } from './ZeiterfassungInfos';

const FELD_ID = 'zeiterfassung-eingefuehrt-am';
const FEHLER_ID = `${FELD_ID}-fehler`;
const STATUS_ID = `${FELD_ID}-status`;

const monatText = (iso: string) => parseIsoDatum(iso)?.toLocaleDateString('de-DE', { month: 'long', year: 'numeric' }) ?? iso;

/** Prüft den Entwurf vor dem Speichern – leer heißt „keine Grenze“ und ist erlaubt. */
function pruefe(entwurf: string): string {
    if (!entwurf) return '';
    if (!parseIsoDatum(entwurf)) return 'Bitte ein gültiges Datum wählen.';
    if (entwurf > heuteIso()) return 'Das Datum darf nicht in der Zukunft liegen.';
    return '';
}

/**
 * Einstellungen → Zeiterfassung: Ab wann erfasst der Betrieb Zeiten?
 *
 * <p>Ohne dieses Datum verlangt die Glocke („Zeiten prüfen“) auch Monate wie
 * „05/2014 abschließen“, obwohl es damals noch gar keine Zeiterfassung gab.
 * Monate vor dem Datum müssen nicht mehr abgeschlossen werden. Leer heißt:
 * keine Grenze.</p>
 */
export function StartDerZeiterfassungKarte({ einstellung, onSaved }: { einstellung: Einstellung<ZeiterfassungStart>; onSaved?: () => void }) {
    const { wert, geaendert, speichert, fehler, aendern, melde, speichern } = useEntwurf(einstellung, { onSaved });
    const entwurf = wert?.eingefuehrtAm ?? '';
    const gespeichert = einstellung.wert?.eingefuehrtAm ?? '';
    const setze = (tag: string) => aendern({ eingefuehrtAm: tag || null });

    const sichern = async () => {
        const problem = pruefe(entwurf);
        if (problem) return melde(problem);
        const ergebnis = await speichern(({ eingefuehrtAm }) => zeiterfassungApi.speichereStart(eingefuehrtAm), {
            erfolg: ({ eingefuehrtAm }) => eingefuehrtAm ? 'Start der Zeiterfassung gespeichert.' : 'Datum entfernt. Es gibt keine Grenze mehr.',
            fehler: 'Der Start der Zeiterfassung konnte nicht gespeichert werden.',
        });
        // Die Glocke soll alte Monate sofort weglassen, nicht erst beim nächsten Abruf.
        if ('neu' in ergebnis) refreshNotifications();
    };

    return (
        <EinstellungsKarte
            icon={<CalendarClock aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Start der Zeiterfassung"
            info={<StartDerZeiterfassungInfo />}
            satz="Ab welchem Tag erfasst dein Betrieb Arbeitszeiten mit diesem Programm? Monate davor musst du nicht abschließen."
            stand={einstellung}
            speichert={speichert}
            fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void sichern()} was="dem Start der Zeiterfassung" />}
        >
            <div>
                <Label htmlFor={FELD_ID}>Zeiterfassung eingeführt am</Label>
                <div className="flex flex-wrap items-center gap-2">
                    <DatePicker
                        id={FELD_ID}
                        aria-label="Zeiterfassung eingeführt am"
                        aria-describedby={[STATUS_ID, fehler ? FEHLER_ID : ''].filter(Boolean).join(' ')}
                        className="w-full sm:w-64"
                        value={entwurf}
                        min="1900-01-01"
                        max={heuteIso()}
                        placeholder="Kein Datum, keine Grenze"
                        disabled={speichert}
                        onChange={setze}
                    />
                    <Button variant="outline" className="h-10" disabled={!entwurf || speichert}
                        title={!entwurf ? 'Es ist kein Datum eingetragen.' : undefined} onClick={() => setze('')}>
                        <CalendarX aria-hidden="true" className="h-4 w-4" />
                        Datum entfernen
                    </Button>
                </div>
                {fehler && <p id={FEHLER_ID} role="alert" className="mt-2 text-sm text-rose-700">{fehler}</p>}
                <p id={STATUS_ID} className="mt-3 text-sm text-slate-600">
                    {gespeichert
                        ? `Gespeichert: Zeiterfassung seit ${tagText(gespeichert)}. Monate vor ${monatText(gespeichert)} müssen nicht abgeschlossen werden.`
                        : 'Noch kein Datum gespeichert: Alle Monate mit Zeiten müssen abgeschlossen werden.'}
                </p>
            </div>
        </EinstellungsKarte>
    );
}
