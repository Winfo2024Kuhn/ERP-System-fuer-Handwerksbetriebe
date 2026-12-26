import { useState } from 'react';
import { ArrowLeft, Building2, Copy, UserRound } from 'lucide-react';
import { Link } from 'react-router-dom';
import { KartenFuss } from '../../../components/themen/KartenFuss';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { fehlerText } from '../../../lib/apiFehler';
import { BildFeld } from './BildFeld';
import { FormularMitVorschau } from '../gemeinsam/FormularMitVorschau';
import { LadenOderFehler } from '../../../components/ui/laden-oder-fehler';
import { MailVorschau } from './MailVorschau';
import { PersonFeldZeile } from './PersonFeldZeile';
import { anzeigeWert, gleichePerson, mitWert, type PersonSignatur } from './personSignatur';
import { ladePersonSignatur, ladePersonVorschau, speicherePersonSignatur, type SignaturZiel } from './signaturApi';
import { Achtung } from '../gemeinsam/FormularTeile';
import { falscherBildLink } from './useDatenVorschau';
import { useSignaturVorschau } from './useSignaturVorschau';
import { kopiereSignatur } from './zwischenablage';

interface PersonSignaturAnsichtProps {
    ziel: SignaturZiel;
    /** Name des Benutzers, wenn ein Admin eine fremde Signatur bearbeitet. */
    fuer?: string;
    onZurueck?: () => void;
    onGespeichert?: () => void;
    /** Nur Admins: Bereich „Firmenstandard“ öffnen. */
    onFirmenstandard?: () => void;
}

/** Persönliche Angaben einer Signatur mit Vorschau, für „Meine Signatur“ und für jeden Benutzer in der Liste. */
export function PersonSignaturAnsicht(props: PersonSignaturAnsichtProps) {
    const { ziel, fuer, onZurueck, onFirmenstandard } = props;
    const toast = useToast();
    const { daten, fehler, neuLaden } = useGeladeneDaten(`person-${ziel}`, (signal) => ladePersonSignatur(ziel, signal), toast.error);
    return (
        <div className="space-y-4">
            {onZurueck && (
                <Button type="button" variant="ghost" size="sm" onClick={onZurueck}><ArrowLeft aria-hidden="true" className="h-4 w-4" /> Zurück zur Liste</Button>
            )}
            {!daten ? <LadenOderFehler text="Signatur wird geladen …" fehler={fehler} onErneut={neuLaden} />
                : daten.firmenstandardVorhanden ? <Formular {...props} geladen={daten} />
                    : <OhneFirmenstandard html={daten.html} eigene={!fuer} onFirmenstandard={onFirmenstandard} />}
        </div>
    );
}

function OhneFirmenstandard({ html, eigene, onFirmenstandard }: { html: string | null; eigene: boolean; onFirmenstandard?: () => void }) {
    return (
        <FormularMitVorschau vorschau={html ? <MailVorschau html={html} kennzeichen="Bisherige Signatur" /> : null}>
            <Card className="flex flex-col items-start gap-3 p-6">
                <Building2 aria-hidden="true" className="h-8 w-8 text-slate-400" />
                <h3 className="text-lg font-semibold text-slate-900">{onFirmenstandard ? 'Noch kein Firmenstandard' : 'Dein Betrieb hat noch keinen Firmenstandard'}</h3>
                <p className="text-sm text-slate-700">
                    {onFirmenstandard ? 'Leg ihn zuerst an. Danach entsteht jede Signatur von selbst aus den Mitarbeiterdaten.' : 'Ein Admin legt ihn in den E-Mail-Einstellungen an. Danach entsteht deine Signatur von selbst aus deinen Mitarbeiterdaten.'}
                    {html && (eigene ? ' Bis dahin gilt deine bisherige Signatur.' : ' Bis dahin gilt die bisherige Signatur.')}
                </p>
                {onFirmenstandard && <Button type="button" onClick={onFirmenstandard}>Zum Firmenstandard</Button>}
            </Card>
        </FormularMitVorschau>
    );
}

function Formular({ ziel, fuer, onGespeichert, onFirmenstandard, geladen }: PersonSignaturAnsichtProps & { geladen: PersonSignatur }) {
    const toast = useToast();
    const [person, setPerson] = useState(geladen);
    const [eigene, setEigene] = useState(geladen.eigene);
    const [speichert, setSpeichert] = useState(false);
    const bildFehler = falscherBildLink(eigene);
    const vorschau = useSignaturVorschau(bildFehler ? null : eigene, (wert, signal) => ladePersonVorschau(ziel, wert, signal));
    const feld = { person, eigene, onChange: setEigene };
    const admin = !!onFirmenstandard;

    const speichern = async () => {
        setSpeichert(true);
        try {
            const neu = await speicherePersonSignatur(ziel, eigene);
            setPerson(neu);
            setEigene(neu.eigene);
            toast.success('Signatur gespeichert.');
            onGespeichert?.();
        } catch (err) {
            toast.error(fehlerText(err, 'Signatur konnte nicht gespeichert werden.'));
        } finally {
            setSpeichert(false);
        }
    };

    const kopieren = async () => {
        try {
            const art = await kopiereSignatur(vorschau.html ?? '');
            toast.success(art === 'formatiert' ? 'Signatur kopiert. Füg sie in Outlook oder am Handy ein.' : 'Nur der Text wurde kopiert, dein Browser kann keine Formatierung kopieren.');
        } catch (err) {
            toast.error(fehlerText(err, 'Die Signatur konnte nicht kopiert werden.'));
        }
    };

    return (
        <FormularMitVorschau vorschau={
            <div className="space-y-3">
                <MailVorschau html={vorschau.html} laedt={vorschau.laedt} fehler={vorschau.fehler} onErneut={vorschau.erneut} leerText={bildFehler ?? undefined} />
                <div className="flex justify-end">
                    <Button type="button" variant="ghost" size="sm" disabled={!vorschau.html || vorschau.laedt || !!bildFehler} onClick={() => void kopieren()} title="Zum Einfügen in ein anderes E-Mail-Programm">
                        <Copy aria-hidden="true" className="h-4 w-4" /> Signatur kopieren
                    </Button>
                </div>
            </div>
        }>
            <ThemenKarte
                titel={fuer ? `Signatur von ${fuer}` : 'Meine Signatur'}
                icon={<UserRound aria-hidden="true" className="h-5 w-5 text-rose-600" />}
                info={fuer ? undefined : <HintergrundInfo titel="Meine Signatur"
                    hintergrund="Name, Abteilung und Kontakt kommen aus deinen Mitarbeiterdaten und deinem Postfach. Ändert sich dort etwas, ändert sich deine Signatur mit."
                    wirkung="Was du hier selbst einträgst, geht vor und bleibt auch, wenn der Betrieb den Firmenstandard ändert." />}
                satz="Aussehen und Firmenangaben legt der Betrieb im Firmenstandard fest. Hier änderst du nur die persönlichen Angaben."
                fuss={<KartenFuss geaendert={!gleichePerson(eigene, person.eigene)} speichert={speichert} onSpeichern={() => void speichern()} gesperrt={bildFehler} was={fuer ? `der Signatur von ${fuer}` : 'deiner Signatur'} />}
            >
                <fieldset disabled={speichert} className="min-w-0 space-y-4">
                    {!person.mitarbeiterZugewiesen && (
                        <Achtung>
                            <p>{fuer ? `${fuer} ist noch kein Mitarbeiter zugewiesen.` : 'Dir ist noch kein Mitarbeiter zugewiesen.'} Deshalb steht hier nur der Anzeigename.{!admin && ' Ein Admin kann das in der Benutzerverwaltung ändern.'}</p>
                            {admin && <Link to="/benutzer" className="inline-block font-medium text-rose-700 underline underline-offset-2 hover:text-rose-800">Zur Benutzerverwaltung</Link>}
                        </Achtung>
                    )}
                    <div className="grid gap-4 xl:grid-cols-2">
                        <PersonFeldZeile {...feld} feld="name" label="Name" platzhalter="z. B. Max Mustermann" />
                        <PersonFeldZeile {...feld} feld="position" label="Position" platzhalter="z. B. Metallbaumeister" />
                        <PersonFeldZeile {...feld} feld="abteilung" label="Abteilung" platzhalter="z. B. Werkstatt" />
                        <PersonFeldZeile {...feld} feld="email" label="E-Mail" typ="email" platzhalter="z. B. max@example.com" />
                        <PersonFeldZeile {...feld} feld="telefon" label="Telefon" typ="tel" platzhalter="z. B. 0931 123456" />
                        <PersonFeldZeile {...feld} feld="mobil" label="Handy" typ="tel" platzhalter="z. B. 0171 1234567" />
                    </div>
                    {person.fotoMoeglich && (
                        <BildFeld art="foto" label="Foto" hinweis="Ohne Foto rückt der Text nach." wert={anzeigeWert(eigene, person.vorgabe, 'fotoUrl')}
                            onChange={(wert) => setEigene(mitWert(eigene, person.vorgabe, 'fotoUrl', wert))} />
                    )}
                </fieldset>
            </ThemenKarte>
        </FormularMitVorschau>
    );
}
