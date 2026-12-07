import { useCallback } from 'react';
import { PhoneOff, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import { ArtSymbol } from './ArtSymbol';
import { anrufbeantworterName, formatDauerMinuten, formatWann } from './format';
import { SprachnachrichtEintrag } from './SprachnachrichtEintrag';
import type { AktenTyp, Sprachnachricht, TelefonAnruf, ZuordnenZiel } from './types';
import { useKontaktTelefonVerlauf } from './useKontaktTelefonVerlauf';
import { useZuordnen } from './useZuordnen';
import { ZuordnungsMenue } from './WerAnzeige';

/**
 * Reiter „Anrufe" in der Kunden- bzw. Lieferantenakte: Anrufe und
 * Anrufbeantworter-Nachrichten dieses Kontakts, neueste zuerst. Nachrichten
 * lassen sich direkt hier abspielen.
 *
 * <p>Gehört ein Anruf zu einer Nachricht, steht die Nachricht direkt unter
 * dem Anruf statt doppelt in der Liste. Anrufe und Nachrichten kommen je
 * seitenweise, „Mehr laden“ holt von beiden die nächste Seite.</p>
 */

interface KontaktAnrufeTabProps {
    typ: AktenTyp;
    kontaktId: number;
}

export function KontaktAnrufeTab({ typ, kontaktId }: KontaktAnrufeTabProps) {
    const verlauf = useKontaktTelefonVerlauf(typ, kontaktId);
    const { zeilen, anrufbeantworter, laedt, fehler, neuLaden, ersetzeNachricht } = verlauf;

    // Wer hier die Zuordnung aufhebt oder ändert, nimmt den Eintrag aus dieser Akte – also neu laden.
    const zuordnenAnruf = useZuordnen<TelefonAnruf>(useCallback(() => neuLaden(), [neuLaden]));
    const zuordnenNachricht = useZuordnen<Sprachnachricht>(useCallback(() => neuLaden(), [neuLaden]));

    if (fehler) {
        return (
            <div role="alert" className="flex flex-col items-center gap-3 rounded-lg border border-slate-200 bg-white p-10 text-center">
                <p className="text-rose-800">{fehler}</p>
                <Button variant="outline" size="sm" onClick={neuLaden}>
                    <RefreshCw aria-hidden="true" className="h-4 w-4" />
                    Erneut laden
                </Button>
            </div>
        );
    }
    if (laedt && zeilen.length === 0) {
        return (
            <div role="status" aria-label="Anrufe werden geladen" className="space-y-3">
                {Array.from({ length: 3 }, (_, i) => (
                    <div key={i} className="h-16 rounded-lg bg-slate-100 motion-safe:animate-pulse" />
                ))}
            </div>
        );
    }
    if (zeilen.length === 0) {
        return (
            <div className="flex flex-col items-center justify-center gap-2 py-12 text-center text-slate-400">
                <PhoneOff aria-hidden="true" className="h-12 w-12" />
                <p>Noch keine Anrufe von diesem Kontakt.</p>
            </div>
        );
    }

    return (
        <>
            <ul className="space-y-3" aria-label="Anrufe und Nachrichten" aria-busy={laedt}>
                {zeilen.map((zeile) => {
                    if (zeile.art === 'nachricht') {
                        return (
                            <SprachnachrichtEintrag
                                key={`n-${zeile.nachricht.id}`}
                                nachricht={zeile.nachricht}
                                anrufbeantworterName={anrufbeantworterName(anrufbeantworter, zeile.nachricht.anrufbeantworter)}
                                onGeaendert={ersetzeNachricht}
                                zuordnen={zuordnenNachricht}
                                kompakt
                            />
                        );
                    }
                    const { anruf, nachricht } = zeile;
                    const ziel: ZuordnenZiel = { art: 'anruf', id: anruf.id };
                    return (
                        <li key={`a-${anruf.id}`} className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
                            <div className="flex flex-wrap items-center gap-x-6 gap-y-2">
                                <div className="min-w-[10rem] flex-1">
                                    <ArtSymbol
                                        art={anruf.art}
                                        zusatz={anruf.art === 'ANRUFBEANTWORTER' ? anrufbeantworterName(anrufbeantworter, anruf.anrufbeantworter) : undefined}
                                    />
                                </div>
                                <span className="text-sm tabular-nums text-slate-600">{anruf.nummer || 'Nummer unterdrückt'}</span>
                                <span className="text-sm text-slate-700">{formatWann(anruf.zeitpunkt)}</span>
                                <span className="w-24 text-sm tabular-nums text-slate-500">{formatDauerMinuten(anruf.dauerMinuten)}</span>
                                <ZuordnungsMenue
                                    beschriftung={`Anruf ${formatWann(anruf.zeitpunkt)}`}
                                    zugeordnet
                                    beschaeftigt={zuordnenAnruf.istBeschaeftigt(ziel)}
                                    onAndererKontakt={() => zuordnenAnruf.oeffneDialog(ziel, anruf.nummer)}
                                    onAufheben={() => zuordnenAnruf.aufheben(ziel)}
                                />
                            </div>
                            {nachricht && (
                                <ul className="mt-3">
                                    <SprachnachrichtEintrag
                                        nachricht={nachricht}
                                        anrufbeantworterName={anrufbeantworterName(anrufbeantworter, nachricht.anrufbeantworter)}
                                        onGeaendert={ersetzeNachricht}
                                        zuordnen={zuordnenNachricht}
                                        kompakt
                                        ohneZuordnung
                                    />
                                </ul>
                            )}
                        </li>
                    );
                })}
            </ul>
            {(verlauf.hatMehr || verlauf.anrufeGesamt > 0) && (
                <MehrLadenLeiste
                    className="pt-3" angezeigt={verlauf.anrufeAngezeigt} gesamt={verlauf.anrufeGesamt} hatMehr={verlauf.hatMehr}
                    laedtMehr={verlauf.laedtMehr} onMehrLaden={verlauf.mehrLaden}
                    zaehlerText={`${verlauf.anrufeAngezeigt} von ${verlauf.anrufeGesamt} Anrufen`}
                />
            )}
            {zuordnenAnruf.dialogElement}
            {zuordnenNachricht.dialogElement}
        </>
    );
}
