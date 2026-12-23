import { AlertTriangle, Eye, Loader2 } from 'lucide-react';
import { Button } from '../../../ui/button';
import { cn } from '../../../../lib/utils';
import { SaveButton, SettingsCard } from '../../settingsUi';
import type { VorschauStand } from './useNummernVorschau';

interface NummernVorschauKarteProps {
    stand: VorschauStand;
    /** Anfragen ohne eigene Nummer: nichts zu zeigen. */
    ohneNummer: boolean;
    geaendert: boolean;
    speichert: boolean;
    onSpeichern: () => void;
}

/** Was gerade gegen das Speichern spricht. Ist nur die Vorschau gestört, prüft der Server beim Speichern. */
function sperrgrund({ stand, geaendert }: Pick<NummernVorschauKarteProps, 'stand' | 'geaendert'>): string | undefined {
    if (!geaendert) return 'Du hast noch nichts geändert.';
    if (stand.fehler) return undefined;
    if (!stand.aktuell) return 'Die Nummer wird gerade geprüft.';
    if (stand.vorschau && !stand.vorschau.gueltig) return stand.vorschau.meldung ?? 'So geht das Muster nicht.';
    return undefined;
}

/** Beispiele aus dem Server, Zählweise in Klartext und der Speichern-Knopf. */
export function NummernVorschauKarte({ stand, ohneNummer, geaendert, speichert, onSpeichern }: NummernVorschauKarteProps) {
    const { vorschau, aktuell, fehler, neuLaden } = stand;
    const grund = sperrgrund({ stand, geaendert });
    return (
        <SettingsCard icon={<Eye className="h-5 w-5 text-rose-600" />} title="So sieht es aus">
            <div aria-live="polite" aria-busy={!aktuell && !fehler}>
                {fehler ? (
                    <div className="space-y-2 text-sm text-slate-700">
                        <p>{fehler}</p>
                        <Button variant="outline" size="sm" onClick={neuLaden}>Erneut versuchen</Button>
                    </div>
                ) : ohneNummer ? (
                    <p className="text-sm text-slate-600">Anfragen haben hier keine Nummer. Wähl links ein Format, wenn du sie nummerieren willst.</p>
                ) : !vorschau ? (
                    <p className="flex items-center gap-2 text-sm text-slate-500"><Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> Lade Vorschau …</p>
                ) : !vorschau.gueltig ? (
                    <p className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
                        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />
                        <span className="min-w-0 [overflow-wrap:anywhere]">{vorschau.meldung ?? 'So geht das Muster nicht.'}</span>
                    </p>
                ) : (
                    <div className={cn('space-y-3', !aktuell && 'opacity-60')}>
                        <dl className="space-y-2">
                            {vorschau.beispiele.map((b, i) => (
                                <div key={i}>
                                    <dt className="text-xs text-slate-500">{b.bezeichnung}</dt>
                                    <dd className="text-base font-semibold tabular-nums text-slate-900 [overflow-wrap:anywhere]">{b.nummer}</dd>
                                </div>
                            ))}
                        </dl>
                        {vorschau.zaehlerErklaerung && <p className="text-sm text-slate-600">{vorschau.zaehlerErklaerung}</p>}
                    </div>
                )}
            </div>
            <SaveButton onClick={onSpeichern} saving={speichert} disabled={grund !== undefined} title={grund}>Speichern</SaveButton>
        </SettingsCard>
    );
}
