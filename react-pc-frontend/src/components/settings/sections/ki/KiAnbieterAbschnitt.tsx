import { useId, useRef, useState } from 'react';
import type { KeyboardEvent } from 'react';
import { AlertTriangle, Brain } from 'lucide-react';
import { anbieterName, fehlendeFaehigkeiten, speichereKiWahl } from '../../../../features/ki/kiEinstellungenApi';
import type { KiAnbieterTyp, KiEinstellungen } from '../../../../features/ki/kiEinstellungenApi';
import type { KiModellListeZustand } from '../../../../features/ki/useKiModellListe';
import { fehlerText } from '../../../../lib/apiFehler';
import { ThemenKarte } from '../../../themen/ThemenKarte';
import { Schalter } from '../../../ui/schalter';
import { useToast } from '../../../ui/toast';
import { KiAnbieterKarte } from './KiAnbieterKarte';
import { KiAnbieterInfo, KiErsatzInfo } from './kiInfos';
import { neuEinzuschalten } from './kiStand';

interface KiAnbieterAbschnittProps {
    einstellungen: KiEinstellungen;
    onAenderung: (stand: KiEinstellungen) => void;
    modellListe: KiModellListeZustand;
}

/**
 * „KI-Anbieter“: Auswahl (Radio-Gruppe), je Anbieter Schlüssel und Modelle,
 * darunter der Schalter „Ersatz-Anbieter erlauben“.
 *
 * <p>Wählen und Umschalten speichern sofort – wie beim Spam-Filter gibt es
 * keinen extra Speichern-Knopf. Die Anzeige wechselt erst mit der Antwort
 * des Servers, damit sie nie einen Anbieter als gewählt zeigt, der es auf
 * dem Server gar nicht ist.</p>
 *
 * <p>Tastatur: Tab erreicht nur die gewählte Karte, die Pfeiltasten wandern
 * zwischen den Karten, Leertaste oder Enter wählt. Bewusst wählt der Pfeil
 * nicht gleich mit (wie sonst bei Radios): Jede Wahl ändert sofort, wohin
 * die Daten gehen – das soll nicht nebenbei beim Durchblättern passieren.</p>
 */
export function KiAnbieterAbschnitt({ einstellungen, onAenderung, modellListe }: KiAnbieterAbschnittProps) {
    const toast = useToast();
    const ersatzBeschreibungId = useId();
    const [waehlt, setWaehlt] = useState<KiAnbieterTyp | null>(null);
    const [ersatzSpeichert, setErsatzSpeichert] = useState(false);
    const kartenRefs = useRef<(HTMLButtonElement | null)[]>([]);

    const { anbieterListe, anbieter: gewaehlterTyp, ersatzErlaubt } = einstellungen;
    const gewaehlter = anbieterListe.find((a) => a.typ === gewaehlterTyp);
    const fokusIndex = Math.max(0, anbieterListe.findIndex((a) => a.typ === gewaehlterTyp));
    const beschaeftigt = waehlt !== null || ersatzSpeichert;

    const waehlen = (typ: KiAnbieterTyp) => {
        if (beschaeftigt || typ === gewaehlterTyp) return;
        setWaehlt(typ);
        speichereKiWahl(typ, ersatzErlaubt)
            .then((stand) => {
                const name = anbieterName(stand, stand.anbieter);
                const aus = neuEinzuschalten(einstellungen, stand).length;
                if (aus > 0) {
                    toast.warning(`${name} ist jetzt der KI-Anbieter. ${aus === 1 ? 'Eine Funktion ist' : `${aus} Funktionen sind`} dadurch aus. `
                        + `Schalte sie unter „Funktionen“ für ${name} neu ein.`, 8000);
                } else {
                    toast.success(`${name} ist jetzt der KI-Anbieter. Das gilt ab sofort.`);
                }
                onAenderung(stand);
            })
            .catch((e: unknown) => toast.error(fehlerText(e, 'Die Auswahl konnte nicht gespeichert werden.')))
            .finally(() => setWaehlt(null));
    };

    const ersatzUmschalten = (next: boolean) => {
        setErsatzSpeichert(true);
        speichereKiWahl(gewaehlterTyp, next)
            .then((stand) => {
                toast.success(next ? 'Ersatz-Anbieter erlaubt.' : 'Ersatz-Anbieter ausgeschaltet.');
                onAenderung(stand);
            })
            .catch((e: unknown) => toast.error(fehlerText(e, 'Der Schalter konnte nicht gespeichert werden.')))
            .finally(() => setErsatzSpeichert(false));
    };

    const pfeilTaste = (index: number) => (event: KeyboardEvent<HTMLButtonElement>) => {
        const letzter = anbieterListe.length - 1;
        let ziel: number | null = null;
        if (event.key === 'ArrowDown' || event.key === 'ArrowRight') ziel = index === letzter ? 0 : index + 1;
        else if (event.key === 'ArrowUp' || event.key === 'ArrowLeft') ziel = index === 0 ? letzter : index - 1;
        else if (event.key === 'Home') ziel = 0;
        else if (event.key === 'End') ziel = letzter;
        if (ziel === null) return;
        event.preventDefault();
        kartenRefs.current[ziel]?.focus();
    };

    return (
        <ThemenKarte
            icon={<Brain className="w-5 h-5 text-rose-600" />}
            titel="KI-Anbieter"
            info={<KiAnbieterInfo />}
            satz={(
                <>
                    <span className="font-medium text-slate-700">Freiwillig.</span>{' '}
                    Wähle, über welchen Anbieter die KI-Funktionen laufen, und hinterlege dort einen Schlüssel. Der Wechsel gilt sofort.
                </>
            )}
        >
            {anbieterListe.length === 0 ? (
                <p className="rounded-lg border border-dashed border-slate-200 p-4 text-sm text-slate-500">
                    Der Server hat keine KI-Anbieter gemeldet.
                </p>
            ) : (
                <div role="radiogroup" aria-label="KI-Anbieter wählen" className="grid gap-3 xl:grid-cols-2">
                    {anbieterListe.map((a, index) => (
                        <KiAnbieterKarte
                            key={a.typ}
                            ref={(el) => { kartenRefs.current[index] = el; }}
                            anbieter={a}
                            gewaehlt={a.typ === gewaehlterTyp}
                            waehltGerade={waehlt === a.typ}
                            wahlGesperrt={beschaeftigt}
                            fehlend={fehlendeFaehigkeiten(a, einstellungen)}
                            verschluesselungBereit={einstellungen.verschluesselungBereit}
                            tabIndex={index === fokusIndex ? 0 : -1}
                            onWaehlen={() => waehlen(a.typ)}
                            onPfeilTaste={pfeilTaste(index)}
                            onAenderung={onAenderung}
                            modellListe={modellListe}
                        />
                    ))}
                </div>
            )}

            <WahlHinweis einstellungen={einstellungen} />

            <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1">
                <div className="flex items-center gap-1">
                    <Schalter
                        an={ersatzErlaubt}
                        onChange={ersatzUmschalten}
                        beschriftung="Ersatz-Anbieter erlauben"
                        disabled={beschaeftigt}
                        beschreibungId={ersatzBeschreibungId}
                    />
                    <KiErsatzInfo />
                </div>
                <p id={ersatzBeschreibungId} className="text-sm text-slate-500">
                    {ersatzErlaubt
                        ? `Kann ${gewaehlter?.name ?? 'der gewählte Anbieter'} eine Funktion nicht, springt ein anderer Anbieter mit Schlüssel ein.`
                        : `Funktionen, die ${gewaehlter?.name ?? 'der gewählte Anbieter'} nicht kann, sind aus. Es geht nichts an andere Anbieter.`}
                </p>
            </div>
        </ThemenKarte>
    );
}

/** Deutlicher Hinweis, wenn der gewählte Anbieter (noch) nicht arbeiten kann. */
function WahlHinweis({ einstellungen }: { einstellungen: KiEinstellungen }) {
    const gewaehlter = einstellungen.anbieterListe.find((a) => a.typ === einstellungen.anbieter);
    if (gewaehlter?.schluesselGesetzt) return null;
    return (
        <p role="note" className="mt-3 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
            <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
            {gewaehlter ? (
                <span>
                    Für {gewaehlter.name} ist noch kein Schlüssel hinterlegt. Bis dahin laufen die KI-Funktionen nicht
                    über {gewaehlter.name}. Was stattdessen gilt, steht unter „Funktionen“. Trag den
                    Schlüssel in der Karte von {gewaehlter.name} ein.
                </span>
            ) : (
                <span>
                    Der eingestellte KI-Anbieter „{einstellungen.anbieter}“ ist diesem Programm nicht bekannt. Bitte oben
                    einen Anbieter wählen.
                </span>
            )}
        </p>
    );
}
