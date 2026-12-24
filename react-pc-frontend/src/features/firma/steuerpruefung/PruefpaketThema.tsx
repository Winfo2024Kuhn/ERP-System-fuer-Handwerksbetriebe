import { useId } from 'react';
import { AlertTriangle, Download, Loader2, Package } from 'lucide-react';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { DatePicker } from '../../../components/ui/datepicker';
import { InfoAbschnitt, InfoButton } from '../../../components/ui/info-button';
import { Label } from '../../../components/ui/label';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { apiJson } from '../../../lib/apiFehler';
import { aktuellesJahr } from '../../../lib/datum';
import { PaketInhalt } from './PaketInhalt';
import { AUDIT, type PaketDatei, type Pruefpaket } from './usePruefpaket';

const ZAEHL_FEHLER = 'Die Einträge konnten nicht gezählt werden.';

/** Thema „Prüfpaket“: Zeitraum wählen und die Daten für das Finanzamt herunterladen. */
export function PruefpaketThema({ paket }: { paket: Pruefpaket }) {
    const id = useId();
    const toast = useToast();
    const jahr = aktuellesJahr();
    const { von, setVon, bis, setBis, zeitraum, laedtDatei, herunterladen } = paket;
    const anzahl = useGeladeneDaten(zeitraum, signal => apiJson<number>(`${AUDIT}/anzahl?${zeitraum}`, { signal }, ZAEHL_FEHLER), toast.error, ZAEHL_FEHLER);

    const icon = (art: PaketDatei, Symbol: typeof Package) => laedtDatei === art
        ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />
        : <Symbol aria-hidden="true" className="h-4 w-4" />;

    return (
        <ThemenKarte titel="Prüfpaket" info={<PaketInfo />} satz="Alle Aktionen an deinen Ausgangsdokumenten für den Steuerprüfer, als eine Datei.">
            <div className="grid items-start gap-6 xl:grid-cols-[5fr_7fr]">
                <div className="space-y-3">
                    <div className="grid gap-4 sm:grid-cols-2">
                        <div>
                            <Label htmlFor={`${id}-von`}>Von</Label>
                            <DatePicker id={`${id}-von`} value={von} onChange={setVon} />
                        </div>
                        <div>
                            <Label htmlFor={`${id}-bis`}>Bis</Label>
                            <DatePicker id={`${id}-bis`} value={bis} onChange={setBis} />
                        </div>
                        <div role="group" aria-label="Ganzes Jahr wählen" className="flex flex-wrap items-center gap-2 sm:col-span-2">
                            <span className="text-sm text-slate-600">Ganzes Jahr:</span>
                            {[jahr, jahr - 1, jahr - 2].map(j => (
                                <Button key={j} variant="outline" size="sm" aria-pressed={von === `${j}-01-01` && bis === `${j}-12-31`} onClick={() => { setVon(`${j}-01-01`); setBis(`${j}-12-31`); }}>
                                    {j}
                                </Button>
                            ))}
                        </div>
                    </div>

                    <p role="status" className="text-sm text-slate-600">
                        <span className="font-semibold tabular-nums text-slate-900">
                            {anzahl.laedt ? 'Einträge werden gezählt …' : anzahl.fehler || anzahl.daten === null ? '–' : `${anzahl.daten.toLocaleString('de-DE')} Audit-Einträge`}
                        </span>{' '}
                        im gewählten Zeitraum
                    </p>

                    <div className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
                        <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
                        <p>
                            Die Datei enthält personenbezogene Daten (Bearbeiter-IDs, IP-Adressen). Gib sie nur an
                            autorisierte Prüfer weiter und lösch sie nach Abschluss der Prüfung sicher.
                        </p>
                    </div>

                    <div className="flex flex-wrap gap-2">
                        <Button disabled={!!laedtDatei || !zeitraum} onClick={() => void herunterladen('zip')}>
                            {icon('zip', Package)}Prüfpaket herunterladen (ZIP)
                        </Button>
                        <Button variant="outline" disabled={!!laedtDatei || !zeitraum || anzahl.daten === 0} title={anzahl.daten === 0 ? 'Im Zeitraum gibt es keine Einträge.' : undefined} onClick={() => void herunterladen('csv')}>
                            {icon('csv', Download)}Nur CSV
                        </Button>
                    </div>
                </div>
                <PaketInhalt />
            </div>
        </ThemenKarte>
    );
}

const PaketInfo = () => (
    <InfoButton titel="Prüfpaket">
        <InfoAbschnitt titel="Was passiert im Hintergrund?">
            <p>Das Programm schreibt zu jedem Ausgangsdokument mit, wenn es erstellt, geändert, gebucht, versendet, storniert oder gelöscht wird, mit Begründung, Bearbeiter und Zeitstempel. Eine Hash-Kette macht nachträgliche Änderungen sichtbar.</p>
        </InfoAbschnitt>
        <InfoAbschnitt titel="Was bewirkt das?">
            <p>Das Paket ist der GoBD-Export für den Prüfer (Z3, Datenträgerüberlassung). „Nur CSV“ enthält allein die mitgeschriebenen Aktionen.</p>
        </InfoAbschnitt>
    </InfoButton>
);
