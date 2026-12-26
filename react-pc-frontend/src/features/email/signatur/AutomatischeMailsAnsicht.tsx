import { useCallback, useState } from 'react';
import { Copy, MailCheck } from 'lucide-react';
import { KartenFuss } from '../../../components/themen/KartenFuss';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { fehlerText } from '../../../lib/apiFehler';
import { FormularMitVorschau } from '../gemeinsam/FormularMitVorschau';
import { LadenOderFehler } from '../../../components/ui/laden-oder-fehler';
import { MailVorschau } from './MailVorschau';
import { ladeAutomatischeMails, speichereAutomatischeMails, type AufbauBeispiel, type AutomatischeMails, type Firmenstandard } from './signaturApi';
import { gleicheDaten, type SignaturDaten } from './signaturDaten';
import { Abschnitt, Achtung } from '../gemeinsam/FormularTeile';
import { TextFeld } from './SignaturFelder';
import { SignaturFormular } from './SignaturFormular';
import { useDatenVorschau } from './useDatenVorschau';

interface AutomatischeMailsAnsichtProps {
    /** `null`, solange der Firmenstandard lädt oder nicht geladen werden konnte. */
    standard: Firmenstandard | null;
    beispiele: AufbauBeispiel[] | null;
}

/** Signatur unter E-Mails, die das Programm selbst verschickt. */
export function AutomatischeMailsAnsicht(props: AutomatischeMailsAnsichtProps) {
    const toast = useToast();
    const { daten, fehler, neuLaden } = useGeladeneDaten('automatisch', ladeAutomatischeMails, toast.error);
    if (!daten) return <LadenOderFehler text="Signatur für automatische E-Mails wird geladen …" fehler={fehler} onErneut={neuLaden} />;
    return <Formular {...props} geladen={daten} />;
}

function Formular({ standard, beispiele, geladen }: AutomatischeMailsAnsichtProps & { geladen: AutomatischeMails }) {
    const toast = useToast();
    const confirm = useConfirm();
    const [stand, setStand] = useState(geladen);
    const [daten, setDaten] = useState(geladen.daten);
    const [fassung, setFassung] = useState(0);
    const [speichert, setSpeichert] = useState(false);
    const [beschaeftigt, setBeschaeftigt] = useState<string | null>(null);
    const aendere = useCallback((teil: Partial<SignaturDaten>) => setDaten((d) => ({ ...d, ...teil })), []);
    const { gesperrt, ...vorschau } = useDatenVorschau(daten);

    const geaendert = !gleicheDaten(daten, stand.daten);
    /** Ältere Signatur ohne Formulardaten: Sie gilt weiter, bis jemand speichert. */
    const bisherige = stand.eingerichtet && !stand.mitFormular && !geaendert ? stand.html : null;

    const speichern = async () => {
        setSpeichert(true);
        try {
            const neu = await speichereAutomatischeMails(daten);
            setStand(neu);
            setDaten(neu.daten);
            toast.success('Signatur für automatische E-Mails gespeichert.');
        } catch (err) {
            toast.error(fehlerText(err, 'Signatur für automatische E-Mails konnte nicht gespeichert werden.'));
        } finally {
            setSpeichert(false);
        }
    };

    const uebernehmen = async () => {
        if (!standard) return;
        if (geaendert && !await confirm({
            title: 'Eingaben durch den Firmenstandard ersetzen?', message: 'Deine ungespeicherten Änderungen gehen dabei verloren, auch eigenes HTML und die Schritte mit der KI. Die Absenderzeile bleibt.',
            confirmLabel: 'Ersetzen', cancelLabel: 'Abbrechen', variant: 'warning', standardFokus: 'abbrechen',
        })) return;
        setDaten((d) => ({ ...standard.daten, name: d.name }));
        setFassung((n) => n + 1);
        toast.info('Werte aus dem Firmenstandard stehen im Formular. Speichere, damit sie gelten.');
    };

    return (
        <FormularMitVorschau vorschau={<MailVorschau automatisch {...(bisherige ? { html: bisherige, kennzeichen: 'Bisherige Signatur' } : vorschau)} />}>
            <ThemenKarte
                titel="Automatische E-Mails"
                icon={<MailCheck aria-hidden="true" className="h-5 w-5 text-rose-600" />}
                info={<HintergrundInfo titel="Automatische E-Mails"
                    hintergrund="Diese Signatur hängt an E-Mails, die das Programm selbst verschickt, zum Beispiel Mahnungen und Auftragsbestätigungen."
                    wirkung="Sie ist unabhängig vom Firmenstandard. Änderst du den Firmenstandard, bleibt sie gleich. Nur Admins können sie ändern." />}
                satz="Steht unter Mahnungen, Auftragsbestätigungen und anderen E-Mails, die das Programm verschickt."
                aktion={
                    <Button type="button" variant="outline" size="sm" disabled={!standard?.vorhanden || speichert || beschaeftigt !== null} onClick={() => void uebernehmen()}
                        title={standard?.vorhanden ? beschaeftigt ?? undefined : 'Es gibt noch keinen Firmenstandard.'}>
                        <Copy aria-hidden="true" className="h-4 w-4" /> Firmenstandard übernehmen
                    </Button>
                }
                fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void speichern()} was="der Signatur für automatische E-Mails"
                    speicherbar={!stand.eingerichtet || !stand.mitFormular} status={stand.eingerichtet ? (stand.mitFormular ? undefined : 'Bisherige Signatur gilt weiter') : 'Noch nicht gespeichert'}
                    gesperrt={beschaeftigt ?? gesperrt} />}
            >
                {!stand.eingerichtet && <Achtung className="mb-5"><p>Noch nicht eingerichtet. Automatische E-Mails gehen ohne Signatur raus, bis du hier speicherst.</p></Achtung>}
                {stand.eingerichtet && !stand.mitFormular && (
                    <Achtung className="mb-5"><p>Eingerichtet, aber mit einer älteren Signatur. Sie lässt sich hier nicht bearbeiten. Speichern ersetzt die bisherige Signatur durch die Werte im Formular.</p></Achtung>
                )}
                <SignaturFormular daten={daten} fassung={fassung} beispiele={beispiele} aendere={aendere} gesperrt={speichert} onBeschaeftigt={setBeschaeftigt}>
                    <Abschnitt titel="Absender">
                        <TextFeld label="Absenderzeile" wert={daten.name} platzhalter="z. B. Ihr Team von Mustermann Metallbau" hinweis="Steht dort, wo sonst der Name des Mitarbeiters steht."
                            onChange={(name) => aendere({ name })} />
                    </Abschnitt>
                </SignaturFormular>
            </ThemenKarte>
        </FormularMitVorschau>
    );
}
