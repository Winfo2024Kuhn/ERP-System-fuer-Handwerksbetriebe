import { BadgePercent } from 'lucide-react';
import { speichereSkontoVorgabe } from '../../../../lib/skontoApi';
import type { SkontoModus } from '../../../../lib/skonto';
import { SkontoFelder } from '../../../skonto/SkontoFelder';
import { KartenFuss } from '../../../themen/KartenFuss';
import { AuswahlKarten, type AuswahlKartenOption } from '../../../ui/auswahl-karten';
import { HintergrundInfo } from '../../../ui/info-button';
import { Schalter } from '../../../ui/schalter';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { brauchtWerte, formularAus, vorgabeAus, type SkontoFormular } from './skontoFormular';

const MODI: AuswahlKartenOption<SkontoModus>[] = [
    { wert: 'AUS', titel: 'Kein Skonto', text: 'Auf Angeboten und Rechnungen steht kein Skonto.' },
    { wert: 'FUER_ALLE', titel: 'Für alle Kunden gleich', text: 'Jedes neue Angebot bekommt dasselbe Skonto, eine Rechnung ohne Angebot auch. Beim Kunden lässt sich nichts ändern.' },
    { wert: 'JE_KUNDE', titel: 'Je Kunde einstellbar', text: 'Beim Kunden legst du eigenes Skonto oder kein Skonto fest. Für alle anderen gilt die Vorgabe hier.' },
];

interface Props {
    stand: Einstellung<SkontoFormular>;
    onSaved?: () => void;
}

/** Skonto für Kunden: aus, für alle gleich oder je Kunde (`/api/firma/skonto`, nur Admin). */
export function SkontoKarte({ stand, onSaved }: Props) {
    const { wert, geaendert, speichert, aendern, verwerfen, speichern } = useEntwurf(stand, { onSaved });
    const vorgabe = wert && vorgabeAus(wert);
    const sichern = () => {
        if (!vorgabe) return;
        void speichern(async () => formularAus(await speichereSkontoVorgabe(vorgabe)), {
            erfolg: 'Skonto gespeichert.', fehler: 'Das Skonto konnte nicht gespeichert werden.',
        });
    };
    return (
        <EinstellungsKarte
            stand={stand}
            speichert={speichert}
            icon={<BadgePercent className="h-5 w-5 text-rose-600" aria-hidden="true" />}
            titel="Skonto"
            satz="Leg fest, ob Kunden weniger zahlen dürfen, wenn sie schnell zahlen."
            info={(
                <HintergrundInfo
                    titel="Skonto"
                    hintergrund="Bei „Kein Skonto“ kann im Büro niemand Skonto eintragen, weder beim Kunden noch auf Angebot oder Rechnung. Bei „Für alle Kunden gleich“ steht dieser Wert auf jedem neuen Angebot und auf Rechnungen ohne Angebot, beim Kunden lässt sich nichts ändern. Bei „Je Kunde einstellbar“ kann jeder Kunde eigene Werte oder kein Skonto haben."
                    wirkung="Ist Skonto eingeschaltet, kannst du es auf dem einzelnen Angebot oder der Rechnung trotzdem abschalten oder ändern. Bestehende Dokumente bleiben, wie sie sind. Die Rechnung übernimmt, was im Angebot steht. Steht dort kein Skonto, bekommt sie auch keines."
                />
            )}
            fuss={(
                <KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={sichern} verwerfen={verwerfen}
                    gesperrt={vorgabe ? null : 'Trag Prozent und Tage ein.'} was="dem Skonto" />
            )}
        >
            {wert && (
                <>
                    <AuswahlKarten untereinander beschriftung="Skonto für Kunden" optionen={MODI} wert={wert.modus}
                        disabled={speichert} onChange={modus => aendern({ ...wert, modus })} />
                    {wert.modus === 'JE_KUNDE' && (
                        <Schalter an={wert.standardAn} onChange={standardAn => aendern({ ...wert, standardAn })} beschriftung="Skonto für alle, die nichts Eigenes haben" />
                    )}
                    {brauchtWerte(wert) && <SkontoFelder entwurf={wert} onChange={werte => aendern({ ...wert, ...werte })} />}
                </>
            )}
        </EinstellungsKarte>
    );
}
