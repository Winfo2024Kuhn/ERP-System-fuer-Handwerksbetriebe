import { useMemo, useState } from 'react';
import { Building2 } from 'lucide-react';
import { KartenFuss } from '../../../components/themen/KartenFuss';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Schalter } from '../../../components/ui/schalter';
import { mitBeispielPerson } from './beispielPerson';
import { FormularMitVorschau } from '../gemeinsam/FormularMitVorschau';
import { MailVorschau } from './MailVorschau';
import type { AufbauBeispiel, Firmenstandard } from './signaturApi';
import { Abschnitt, Achtung } from '../gemeinsam/FormularTeile';
import { SignaturFormular } from './SignaturFormular';
import { useDatenVorschau } from './useDatenVorschau';
import { useFirmenstandardEntwurf } from './useFirmenstandardEntwurf';

interface FirmenstandardAnsichtProps {
    standard: Firmenstandard;
    beispiele: AufbauBeispiel[] | null;
    onNeuerStand: (standard: Firmenstandard) => void;
}

/** Der Admin legt Aussehen und Firmenangaben für alle Signaturen fest. */
export function FirmenstandardAnsicht({ standard, beispiele, onNeuerStand }: FirmenstandardAnsichtProps) {
    const f = useFirmenstandardEntwurf(standard, onNeuerStand);
    const { daten, handyAusMitarbeiter: handy, festnetzAusMitarbeiter: festnetz } = f.entwurf;
    const [beschaeftigt, setBeschaeftigt] = useState<string | null>(null);
    const vorschau = useDatenVorschau(useMemo(() => mitBeispielPerson(daten, { handy, festnetz }), [daten, handy, festnetz]));
    const gesperrt = beschaeftigt ?? (daten.firma.trim() ? vorschau.gesperrt : 'Der Firmenname fehlt noch.');

    return (
        <FormularMitVorschau vorschau={<MailVorschau {...vorschau} kennzeichen="Beispiel mit Max Mustermann" />}>
            <ThemenKarte
                titel="Firmenstandard"
                icon={<Building2 aria-hidden="true" className="h-5 w-5 text-rose-600" />}
                info={<HintergrundInfo titel="Firmenstandard"
                    hintergrund="Aus dem Firmenstandard und den Mitarbeiterdaten baut das Programm für jeden aktiven Benutzer eine Signatur. Speicherst du eine Änderung, werden diese Signaturen sofort neu erstellt."
                    wirkung="Alle E-Mails im Betrieb sehen gleich aus. Mitarbeiter ändern nur ihre eigenen Angaben und ihr Foto. Schon verschickte E-Mails und die Signatur für automatische E-Mails bleiben, wie sie sind." />}
                satz="Gilt für alle aktiven Benutzer. Name und Kontakt kommen aus den Mitarbeiterdaten."
                fuss={<KartenFuss geaendert={f.geaendert} speichert={f.speichert} onSpeichern={() => void f.speichern()} was="dem Firmenstandard"
                    speicherbar={!standard.vorhanden} status={standard.vorhanden ? undefined : 'Noch nicht gespeichert'} gesperrt={gesperrt} />}
            >
                {f.konflikt && (
                    <div role="alert" aria-label="Firmenstandard inzwischen geändert" className="mb-5">
                        <Achtung>
                            <p>{f.konflikt}</p>
                            <p>Deine Eingaben stehen noch hier. „Neu laden“ verwirft sie, „Trotzdem speichern“ ersetzt den anderen Stand.</p>
                            <div className="flex flex-wrap gap-2">
                                <Button type="button" variant="outline" size="sm" disabled={f.speichert || beschaeftigt !== null} title={beschaeftigt ?? undefined} onClick={() => void f.neuLaden()}>Neu laden</Button>
                                <Button type="button" variant="outline" size="sm" disabled={f.speichert || !!gesperrt} title={gesperrt ?? undefined} onClick={() => void f.trotzdemSpeichern()}>Trotzdem speichern</Button>
                            </div>
                        </Achtung>
                    </div>
                )}
                <SignaturFormular daten={daten} fassung={f.fassung} beispiele={beispiele} aendere={f.aendereDaten} firmaPflicht gesperrt={f.speichert} onBeschaeftigt={setBeschaeftigt}>
                    <Abschnitt
                        titel="Aus den Mitarbeiterdaten übernehmen"
                        satz="Aus heißt: In der Signatur steht nur die Firmennummer."
                        info={<HintergrundInfo titel="Nummern der Mitarbeiter"
                            hintergrund="Das Programm nimmt die Nummer, die beim Mitarbeiter hinterlegt ist. Ist der Schalter aus, steht nur die Firmennummer in der Signatur."
                            wirkung="Jeder Empfänger sieht diese Nummer. Schalte das nur ein, wenn dort dienstliche Nummern stehen. Jeder kann seine Nummer in der eigenen Signatur ändern oder leeren." />}
                    >
                        <div className="flex flex-wrap gap-x-8 gap-y-2">
                            <Schalter beschriftung="Handynummer" an={handy} onChange={(an) => f.aendere({ handyAusMitarbeiter: an })} />
                            <Schalter beschriftung="Festnetznummer" an={festnetz} onChange={(an) => f.aendere({ festnetzAusMitarbeiter: an })} />
                        </div>
                    </Abschnitt>
                </SignaturFormular>
            </ThemenKarte>
        </FormularMitVorschau>
    );
}
