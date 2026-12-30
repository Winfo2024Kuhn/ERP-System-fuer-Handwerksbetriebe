import { Send } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { AuswahlKarten } from '../../../ui/auswahl-karten';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { zeiterfassungApi, type SteuerberaterStundenart } from './zeiterfassungApi';
import { SteuerberaterStundenartInfo } from './ZeiterfassungInfos';

type Art = 'SOLL' | 'IST';

/** Noch nie gewählt heißt Sollstunden: Das ist die Vorgabe, keine Änderung. */
const art = (wert: SteuerberaterStundenart | null): Art => wert?.stundenart ?? 'SOLL';

/**
 * Einstellungen → Zeiterfassung: Welche Stunden schickt das Report Centre dem
 * Steuerberater? Bewusst hier (nur Admins) und nicht im Bericht, damit niemand
 * versehentlich das Falsche schickt. Noch nie gewählt heißt: Sollstunden.
 */
export function SteuerberaterStundenartKarte({ einstellung, onSaved }: { einstellung: Einstellung<SteuerberaterStundenart>; onSaved?: () => void }) {
    const { wert, geaendert, speichert, aendern, speichern } = useEntwurf(einstellung, { onSaved, gleich: (a, b) => art(a) === art(b) });
    const offen = einstellung.wert !== null && (einstellung.wert.stundenart ?? null) === null;

    const sichern = () => speichern(async (neu) => ({ stundenart: (await zeiterfassungApi.speichereSteuerberaterStundenart(art(neu)))?.stundenart ?? art(neu) }), {
        erfolg: (neu) => `Gespeichert: Der Steuerberater bekommt ab jetzt ${art(neu) === 'IST' ? 'Iststunden' : 'Sollstunden'}.`,
        fehler: 'Die Stunden für den Steuerberater konnten nicht gespeichert werden.',
    });

    return (
        <EinstellungsKarte
            icon={<Send aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Stunden für den Steuerberater"
            info={<SteuerberaterStundenartInfo />}
            satz="Welche Arbeitsstunden schickt das Report Centre jeden Monat an den Steuerberater?"
            stand={einstellung}
            speichert={speichert}
            fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void sichern()} was="den Stunden für den Steuerberater"
                speicherbar={offen} status={offen ? 'Noch nicht festgelegt. Speichern legt die Auswahl fest.' : undefined} />}
        >
            {offen && (
                <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
                    Noch nicht festgelegt. Bis dahin werden Sollstunden übermittelt.
                </p>
            )}
            <AuswahlKarten
                beschriftung="Stunden für den Steuerberater"
                wert={art(wert)}
                onChange={(stundenart) => aendern({ stundenart })}
                optionen={[
                    { wert: 'SOLL', titel: 'Sollstunden: bezahlt nach Vertrag', text: 'Vertragsstunden abzüglich Urlaub, Feiertage, Krankheit und Fortbildung. Überstunden bleiben im Stundenkonto.' },
                    { wert: 'IST', titel: 'Iststunden: tatsächlich gearbeitet', text: 'Die wirklich gebuchte Arbeitszeit des Monats, ohne Pausen.' },
                ]}
            />
        </EinstellungsKarte>
    );
}
