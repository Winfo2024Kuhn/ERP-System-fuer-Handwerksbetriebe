import { Palmtree, Scale } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { Button } from '../../../ui/button';
import { useConfirm } from '../../../ui/confirm-dialog';
import { Select } from '../../../ui/select-custom';
import { AuswahlKarten } from '../../../ui/auswahl-karten';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { MONAT_OPTIONEN, STANDARD_REGEL, bereinigeRegel, pruefeRegel, tageImMonat, verfallsTagText, vorGesetzlichemTag } from './urlaubsverfall';
import { zeiterfassungApi, type UrlaubsverfallRegel } from './zeiterfassungApi';
import { ResturlaubInfo } from './ZeiterfassungInfos';

/**
 * Einstellungen → Zeiterfassung: Was passiert mit Urlaub, der im alten Jahr
 * übrig bleibt? Voreinstellung ist die gesetzliche Regel (Übertrag, Verfall am
 * 31. März). Der Betrieb kann einen anderen Tag wählen oder den Verfall abschalten.
 */
export function ResturlaubKarte({ einstellung, onSaved }: { einstellung: Einstellung<UrlaubsverfallRegel>; onSaved?: () => void }) {
    const confirm = useConfirm();
    const formular = useEntwurf(einstellung, { onSaved });
    const { geaendert, speichert, fehler } = formular;
    const entwurf = formular.wert ?? STANDARD_REGEL;
    const gespeichert = einstellung.wert ?? STANDARD_REGEL;
    const setze = (teil: Partial<UrlaubsverfallRegel>) => formular.aendern({ ...entwurf, ...teil });

    const sichern = async () => {
        const problem = pruefeRegel(entwurf);
        if (problem) return formular.melde(problem);
        // Vor dem 31. März nur mit Tarifvertrag: bewusst nachfragen, das Backend nimmt es dann an.
        if (entwurf.verfaellt && vorGesetzlichemTag(entwurf) && !await confirm({
            title: 'Verfall vor dem 31. März?',
            message: `Gesetzlich muss Resturlaub bis mindestens 31. März genommen werden können. Ein früheres Datum `
                + `(hier ${verfallsTagText(entwurf)}) ist nur erlaubt, wenn dein Tarifvertrag das vorsieht. Trotzdem speichern?`,
            confirmLabel: 'Ja, laut Tarifvertrag',
            cancelLabel: 'Abbrechen',
            variant: 'warning',
        })) return;
        await formular.speichern(async (regel) => bereinigeRegel(await zeiterfassungApi.speichereUrlaubsverfall(regel)), {
            erfolg: 'Regel für Resturlaub gespeichert.',
            fehler: 'Die Regel für Resturlaub konnte nicht gespeichert werden.',
        });
    };

    const tagOptionen = Array.from({ length: tageImMonat(entwurf.monat) }, (_, i) => ({ value: String(i + 1), label: `${i + 1}.` }));
    const andererTag = entwurf.tag !== STANDARD_REGEL.tag || entwurf.monat !== STANDARD_REGEL.monat;

    return (
        <EinstellungsKarte
            icon={<Palmtree aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Resturlaub ins neue Jahr"
            info={<ResturlaubInfo />}
            satz="Übriger Urlaub geht ins neue Jahr mit. Hier legst du fest, ob und wann er dort verfällt."
            stand={einstellung}
            speichert={speichert}
            fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void sichern()} was="der Regel für Resturlaub" />}
        >
            <AuswahlKarten
                beschriftung="Verfällt Resturlaub?"
                wert={entwurf.verfaellt ? 'verfaellt' : 'bleibt'}
                onChange={(wert) => setze({ verfaellt: wert === 'verfaellt' })}
                optionen={[
                    { wert: 'verfaellt', titel: 'Resturlaub wird übertragen und verfällt', zusatz: 'Gesetzlicher Standard', text: 'Nicht genommener Urlaub geht ins neue Jahr mit und muss bis zum gewählten Tag genommen werden.' },
                    { wert: 'bleibt', titel: 'Resturlaub verfällt nicht', text: 'Nicht genommener Urlaub geht ins neue Jahr mit und bleibt erhalten, bis er genommen ist.' },
                ]}
            />

            {entwurf.verfaellt && (
                <div>
                    <p className="mb-1.5 block text-sm text-slate-800">Verfällt im Folgejahr nach dem</p>
                    <div className="flex flex-wrap items-center gap-2">
                        <Select aria-label="Verfallstag" className="w-28" value={String(entwurf.tag)} options={tagOptionen}
                            onChange={(tag) => setze({ tag: Number(tag) })} disabled={speichert} />
                        <Select aria-label="Verfallsmonat" className="w-44" value={String(entwurf.monat)} options={MONAT_OPTIONEN}
                            onChange={(monat) => setze({ monat: Number(monat), tag: Math.min(entwurf.tag, tageImMonat(Number(monat))) })} disabled={speichert} />
                        {andererTag && (
                            <Button variant="ghost" size="sm" onClick={() => setze({ tag: STANDARD_REGEL.tag, monat: STANDARD_REGEL.monat })}>
                                Auf 31. März zurücksetzen
                            </Button>
                        )}
                    </div>
                    {vorGesetzlichemTag(entwurf) && (
                        <p className="mt-2 text-sm text-amber-800">Früher als 31. März ist nur erlaubt, wenn dein Tarifvertrag das vorsieht.</p>
                    )}
                </div>
            )}

            <div className="flex items-start gap-3 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
                <Scale aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                <p className="max-w-[90ch]">
                    Gesetzlich verfällt Resturlaub am 31. März, aber nur, wenn du deine Leute vorher rechtzeitig
                    darauf hingewiesen hast, dass noch Urlaub offen ist und er sonst verfällt. Die Handy-App
                    erinnert zwei Monate vorher daran; ein schriftlicher Hinweis vom Betrieb ist trotzdem sicherer.
                </p>
            </div>

            {fehler && <p role="alert" className="text-sm text-rose-700">{fehler}</p>}
            <p className="text-sm text-slate-600">
                {gespeichert.verfaellt
                    ? `Gespeichert: Resturlaub verfällt nach dem ${verfallsTagText(gespeichert)} des Folgejahres.`
                    : 'Gespeichert: Resturlaub verfällt nicht.'}
            </p>
        </EinstellungsKarte>
    );
}
