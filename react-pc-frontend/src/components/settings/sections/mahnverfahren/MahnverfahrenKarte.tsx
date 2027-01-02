import { BellRing, Info } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { HintergrundInfo } from '../../../ui/info-button';
import { Schalter } from '../../../ui/schalter';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { MahnAblauf } from './MahnAblauf';
import { speichereMahnverfahren } from './mahnverfahrenApi';
import { formularAus, mahnverfahrenAus, SPEICHERN_GESPERRT, type MahnFormular } from './mahnverfahrenFormular';

interface Props {
    stand: Einstellung<MahnFormular>;
    onSaved?: () => void;
}

/** Automatische Mahnungen: an/aus und je Schritt die Tage (`/api/firma/mahnverfahren`, nur Admin). */
export function MahnverfahrenKarte({ stand, onSaved }: Props) {
    const { wert, geaendert, speichert, aendern, verwerfen, speichern } = useEntwurf(stand, { onSaved });
    const neu = wert && mahnverfahrenAus(wert);
    const sichern = () => {
        if (!neu) return;
        void speichern(async () => formularAus(await speichereMahnverfahren(neu)), {
            erfolg: 'Einstellung für Mahnungen gespeichert.', fehler: 'Die Einstellung für Mahnungen konnte nicht gespeichert werden.',
        });
    };
    return (
        <EinstellungsKarte
            stand={stand}
            speichert={speichert}
            icon={<BellRing className="h-5 w-5 text-rose-600" aria-hidden="true" />}
            titel="Mahnungen"
            satz="Erinnert deine Kunden an überfällige Rechnungen: per E-Mail oder, wenn keine Adresse da ist, per Brief zum Drucken."
            info={(
                <HintergrundInfo
                    titel="Mahnungen"
                    hintergrund="Jeden Morgen um 9 Uhr prüft das Programm die offenen Rechnungen und verschickt Zahlungserinnerung, 1. und 2. Mahnung per E-Mail. Hat der Kunde keine E-Mail-Adresse, legt es den Brief unter Offene Posten zum Drucken bereit. Bei Briefen läuft die Frist erst ab dem Tag, an dem du sie gedruckt hast."
                    wirkung="Geänderte Tage gelten für neue Schreiben und für Briefe, die noch nicht gedruckt sind. Die nächste Stufe kommt nie vor Ablauf der Frist, die schon auf einem Schreiben steht. Ausgeschaltet geht nichts von selbst raus, die Tage bleiben eingetragen."
                />
            )}
            aktion={wert && !stand.laedt && !stand.fehler && (
                <Schalter an={wert.aktiv} disabled={speichert} onChange={aktiv => aendern({ ...wert, aktiv })} beschriftung="Automatisch mahnen" />
            )}
            fuss={(
                <KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={sichern} verwerfen={verwerfen}
                    gesperrt={neu ? null : SPEICHERN_GESPERRT} was="den Mahnungen" />
            )}
        >
            {wert && (
                <>
                    <p className="text-sm text-slate-700">
                        Die Tage stehen als Frist auf dem Schreiben. Hat der Kunde bis dahin nicht bezahlt, kommt am Tag danach die nächste Stufe.
                    </p>
                    <MahnAblauf formular={wert} onTage={(feld, tage) => aendern({ ...wert, [feld]: tage })} />
                    <p className="flex items-start gap-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
                        <Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                        Schon überfällige Rechnungen starten mit der Zahlungserinnerung. Gemahnt werden nur Rechnungen, die mit dem Programm geschrieben wurden.
                    </p>
                </>
            )}
        </EinstellungsKarte>
    );
}
