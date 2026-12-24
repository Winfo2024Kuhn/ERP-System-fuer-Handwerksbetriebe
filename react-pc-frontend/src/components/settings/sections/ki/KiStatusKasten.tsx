import { useId, type ReactNode } from 'react';
import { AlertTriangle, CheckCircle2, PowerOff } from 'lucide-react';
import { anbieterName } from '../../../../features/ki/kiEinstellungenApi';
import type { KiEinstellungen } from '../../../../features/ki/kiEinstellungenApi';
import { cn } from '../../../../lib/utils';
import { Aufklappbar } from '../../../ui/aufklappbar';
import { KiFunktionenInfo } from './kiInfos';
import { gesamtStand, type KiGesamtStand } from './kiStand';

/** Was ohne KI-Schlüssel wegfällt, in Handwerker-Sprache. */
const OHNE_SCHLUESSEL_FAELLT_WEG = [
    'KI-Hilfe in der Menüleiste',
    'Text-Verbesserung beim E-Mail-Schreiben und in Bestellungen',
    'Vorschläge für Beiträge auf der Webseite',
    'Automatisches Auslesen von Belegen, Rechnungen und Lieferscheinen aus PDFs und Fotos. Die Angaben werden dann von Hand eingetragen. E-Rechnungen (ZUGFeRD, XRechnung) liest das Programm weiter selbst.',
    'Automatische Zuordnung von E-Mails per KI',
    'Spracheingabe in der Handy-App',
];

const KASTEN_STIL: Record<KiGesamtStand, { rahmen: string; icon: string; titel: string; text: string }> = {
    an: { rahmen: 'border-emerald-200 bg-emerald-50', icon: 'text-emerald-700', titel: 'text-emerald-900', text: 'text-emerald-800' },
    teilweise: { rahmen: 'border-amber-200 bg-amber-50', icon: 'text-amber-700', titel: 'text-amber-900', text: 'text-amber-900' },
    aus: { rahmen: 'border-slate-200 bg-slate-50', icon: 'text-slate-600', titel: 'text-slate-900', text: 'text-slate-600' },
    ohneSchluessel: { rahmen: 'border-slate-200 bg-slate-50', icon: 'text-slate-600', titel: 'text-slate-900', text: 'text-slate-600' },
};

const KASTEN_TITEL: Record<KiGesamtStand, string> = {
    an: 'KI-Funktionen sind an',
    teilweise: 'KI-Funktionen sind teilweise an',
    aus: 'KI-Funktionen sind aus',
    ohneSchluessel: 'KI-Funktionen sind aus',
};

interface KiStatusKastenProps {
    einstellungen: KiEinstellungen;
    /** Auf welchem Thema der Kasten steht: Der Verweis auf die Liste passt sich an. */
    ort: 'anbieter' | 'funktionen';
}

/**
 * Sind die KI-Funktionen an, teilweise an oder aus? Eine Zeile über der Karte.
 *
 * <p>„Aus“ ist kein Fehler, sondern eine freie Entscheidung des Betriebs,
 * deshalb ruhig in Slate statt in Alarm-Rot. Ob etwas läuft, liest der Kasten
 * aus der Funktionsliste des Servers und nicht aus „Schlüssel da oder nicht“:
 * Ein Schlüssel beim falschen Anbieter schaltet noch nichts ein.</p>
 */
export function KiStatusKasten({ einstellungen, ort }: KiStatusKastenProps) {
    const titelId = useId();
    const stand = gesamtStand(einstellungen);
    const stil = KASTEN_STIL[stand];
    const Icon = stand === 'an' ? CheckCircle2 : stand === 'teilweise' ? AlertTriangle : PowerOff;
    return (
        <section aria-labelledby={titelId} className={cn('mb-3 flex items-start gap-3 rounded-lg border px-4 py-2', stil.rahmen)}>
            <Icon aria-hidden="true" className={cn('mt-0.5 h-5 w-5 shrink-0', stil.icon)} />
            <div className="flex min-w-0 flex-1 flex-wrap items-center gap-x-3">
                <div className="flex items-center gap-1.5">
                    <h3 id={titelId} className={cn('text-sm font-semibold', stil.titel)}>{KASTEN_TITEL[stand]}</h3>
                    <KiFunktionenInfo />
                </div>
                <p className={cn('max-w-[110ch] text-sm', stil.text)}>{standText(stand, einstellungen, ort === 'funktionen' ? 'steht in der Liste' : 'steht unter „Funktionen“')}</p>
                {stand === 'ohneSchluessel' && (
                    <Aufklappbar titel="Was ohne Schlüssel wegfällt" className="mt-1 basis-full">
                        <ul className="list-disc space-y-0.5 pl-5 text-sm text-slate-600">
                            {OHNE_SCHLUESSEL_FAELLT_WEG.map((punkt) => <li key={punkt}>{punkt}</li>)}
                        </ul>
                    </Aufklappbar>
                )}
            </div>
        </section>
    );
}

function standText(stand: KiGesamtStand, einstellungen: KiEinstellungen, verweis: string): ReactNode {
    const gewaehlt = anbieterName(einstellungen, einstellungen.anbieter);
    const anzahl = (status: string) => einstellungen.funktionen.filter((f) => f.status === status).length;
    const ersatz = anzahl('ERSATZ');
    const aus = anzahl('AUS');
    switch (stand) {
        case 'an':
            return `${ersatz > 0
                ? `Alle KI-Funktionen laufen: ${anzahl('AKTIV')} über ${gewaehlt}, ${ersatz} über einen Ersatz-Anbieter.`
                : `Alle KI-Funktionen laufen über ${gewaehlt}.`} Was genau wohin geht, ${verweis}.`;
        case 'teilweise':
            return `${aus === 1 ? 'Eine KI-Funktion ist' : `${aus} KI-Funktionen sind`} gerade aus, die übrigen laufen. Welche und warum, ${verweis}.`;
        case 'aus':
            return `Für ${gewaehlt} ist kein Schlüssel hinterlegt, und kein Ersatz springt ein. Das Programm funktioniert trotzdem vollständig: `
                + `Angebote, Rechnungen, Zeiterfassung und E-Mails laufen wie gewohnt. Was fehlt, ${verweis}.`;
        case 'ohneSchluessel':
            return 'Es ist kein KI-Schlüssel hinterlegt. Das Programm funktioniert trotzdem vollständig: Angebote, Rechnungen, Zeiterfassung und '
                + 'E-Mails laufen wie gewohnt. Zum Einschalten unter „Anbieter“ einen KI-Anbieter wählen, seinen Schlüssel eintragen und speichern.';
    }
}
