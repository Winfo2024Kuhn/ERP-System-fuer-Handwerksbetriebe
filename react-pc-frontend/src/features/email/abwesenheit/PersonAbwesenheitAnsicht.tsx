import { useState } from 'react';
import { ArrowLeft, Building2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext';
import { Button } from '../../../components/ui/button';
import { LadenOderFehler } from '../../../components/ui/laden-oder-fehler';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { refreshNotifications } from '../../../lib/notificationRefresh';
import { Achtung } from '../gemeinsam/FormularTeile';
import { ladePerson, personLoeschUrl, speicherePerson, type Abwesenheit, type AbwesenheitZiel, type PersonAbwesenheit, type Zeitraum } from './abwesenheitApi';
import { ausEintrag, entwurfMitText, findeUeberschneidung, neuerEntwurf, personAnfrage, type AbwesenheitEntwurf } from './abwesenheitEntwurf';
import { AbwesenheitFormular, type FormularStart } from './AbwesenheitFormular';
import { zeitraumText, type Wer } from './abwesenheitTexte';
import { AbwesenheitUebersicht } from './AbwesenheitUebersicht';
import { AntwortVorschau } from './AntwortVorschau';
import { FruehereAbwesenheiten } from './FruehereAbwesenheiten';
import { useAbwesenheitLoeschen } from './useAbwesenheitLoeschen';
import { useAntwortSchalter } from './useAntwortSchalter';
import { useVerlassen } from './useVerlassen';

interface PersonAbwesenheitAnsichtProps {
    ziel: AbwesenheitZiel;
    /** Zeitraum aus der Glocke: öffnet gleich das ausgefüllte Formular. */
    vorbelegung?: Zeitraum | null;
    onZurueck?: () => void;
    onGespeichert?: () => void;
}

/** Abwesenheit einer Person, für „Meine Abwesenheit“ und für jeden Benutzer in der Liste. */
export function PersonAbwesenheitAnsicht(props: PersonAbwesenheitAnsichtProps) {
    const { ziel, onZurueck } = props;
    const toast = useToast();
    const verlassen = useVerlassen();
    const { daten, fehler, neuLaden } = useGeladeneDaten(`abwesenheit-${ziel}`, (signal) => ladePerson(ziel, signal), toast.error);
    return (
        <div className="space-y-4">
            {onZurueck && <Button type="button" variant="ghost" size="sm" onClick={() => verlassen(onZurueck)}><ArrowLeft aria-hidden="true" className="h-4 w-4" /> Zurück zur Liste</Button>}
            {daten ? <Inhalt {...props} daten={daten} /> : <LadenOderFehler text="Abwesenheit wird geladen …" fehler={fehler} onErneut={neuLaden} />}
        </div>
    );
}

function startAus(daten: PersonAbwesenheit, vorbelegung?: Zeitraum | null): FormularStart | null {
    if (!vorbelegung || daten.postfachHinweis) return null;
    const vorhandene = findeUeberschneidung(daten.eintraege, vorbelegung);
    return vorhandene
        ? { entwurf: ausEintrag(vorhandene), herkunft: 'Für diese Tage gibt es schon eine Abwesenheit. Hier kannst du sie ändern.' }
        : { entwurf: neuerEntwurf(daten.vorschlag, vorbelegung), herkunft: 'Aus deinem genehmigten Urlaub übernommen' };
}

const nachBeginn = (a: Abwesenheit, b: Abwesenheit) => a.von.localeCompare(b.von) || a.id - b.id;

function Inhalt({ ziel, vorbelegung, onGespeichert, daten }: PersonAbwesenheitAnsichtProps & { daten: PersonAbwesenheit }) {
    const toast = useToast();
    const [eintraege, setEintraege] = useState(daten.eintraege);
    const [formular, setFormular] = useState<FormularStart | null>(() => startAus(daten, vorbelegung));
    const uebernimm = (neu: Abwesenheit) => {
        setEintraege((alt) => [...alt.filter((e) => e.id !== neu.id), ...(neu.status === 'ABGELAUFEN' ? [] : [neu])].sort(nachBeginn));
        onGespeichert?.();
    };
    const schalter = useAntwortSchalter<Abwesenheit>((e) => speicherePerson(ziel, personAnfrage(e)), uebernimm);
    const { istSichtbar, loesche } = useAbwesenheitLoeschen((id) => personLoeschUrl(ziel, id), onGespeichert);
    const sichtbar = eintraege.filter(istSichtbar);

    const wer: Wer = ziel === 'meine' ? { art: 'du' } : { art: 'person', name: daten.name };
    const absender = { name: daten.postfach?.anzeigename || daten.name, adresse: daten.postfach?.emailAdresse ?? '' };
    const kannNeu = !daten.postfachHinweis;

    const speichern = async (entwurf: AbwesenheitEntwurf) => {
        uebernimm(await speicherePerson(ziel, personAnfrage(entwurf)));
        refreshNotifications();
        toast.success('Abwesenheit gespeichert.');
        setFormular(null);
    };

    if (formular) {
        return <AbwesenheitFormular titel={formular.entwurf.id === null ? 'Neue Abwesenheit' : 'Abwesenheit bearbeiten'} start={formular} wer={wer} andere={sichtbar} absender={() => absender} signaturHtml={daten.signaturHtml} onSpeichern={speichern} onSchliessen={() => setFormular(null)} />;
    }
    return (
        <AbwesenheitUebersicht
            titel={wer.art === 'person' ? `Abwesenheit von ${wer.name}` : 'Meine Abwesenheit'}
            eintraege={sichtbar}
            wer={wer}
            schalter={schalter}
            leerTitel="Keine Abwesenheit eingestellt"
            leerText={wer.art === 'person' ? `Stell ein, wann ${wer.name} weg ist. Wer schreibt, bekommt dann automatisch Bescheid.` : 'Sag, wann du weg bist. Wer dir schreibt, bekommt dann automatisch Bescheid.'}
            neuText="Neue Abwesenheit"
            onNeu={kannNeu ? () => setFormular({ entwurf: neuerEntwurf(daten.vorschlag) }) : undefined}
            onBearbeiten={(e) => setFormular({ entwurf: ausEintrag(e) })}
            onLoeschen={loesche}
            postfach={(e) => (daten.postfach ? `${e.status === 'AUS' ? 'Postfach' : 'Antwortet aus'} ${daten.postfach.emailAdresse}` : 'Kein Postfach')}
            gesperrt={(e) => (kannNeu || e.aktiv ? undefined : 'Aus diesem Postfach geht gerade keine automatische Antwort raus.')}
            vorschau={(e) => <AntwortVorschau absender={absender} antwort={e} signaturHtml={daten.signaturHtml} />}
            hinweise={<Hinweise daten={daten} wer={wer} />}
        >
            <FruehereAbwesenheiten ziel={ziel} anzahl={daten.vergangeneAnzahl} onText={kannNeu ? (e) => setFormular({ entwurf: entwurfMitText(e) }) : undefined} />
        </AbwesenheitUebersicht>
    );
}

function Hinweise({ daten, wer }: { daten: PersonAbwesenheit; wer: Wer }) {
    const { isAdmin } = useAuth();
    const { firmenurlaub, mitbenutzer, postfachHinweis } = daten;
    const eigene = wer.art === 'du';
    return (
        <>
            {postfachHinweis === 'KEIN_POSTFACH' && (
                <Achtung>
                    <p>{eigene ? 'Dir ist noch kein Postfach zugeordnet. Das macht ein Admin in der Benutzerverwaltung.' : 'Diesem Benutzer ist noch kein Postfach zugeordnet.'}</p>
                    {isAdmin && <Link to="/benutzer" className="inline-block font-medium text-rose-700 underline underline-offset-2 hover:text-rose-800">Zur Benutzerverwaltung</Link>}
                </Achtung>
            )}
            {postfachHinweis === 'ANTWORTET_NICHT' && (
                <Achtung><p>Das Postfach {daten.postfach?.emailAdresse} verschickt keine automatischen Antworten. Es ist ausgeschaltet, läuft aus oder ist nur für Rechnungen da.{!isAdmin && ' Frag einen Admin, wenn sich das ändern soll.'}</p></Achtung>
            )}
            {mitbenutzer.length > 0 && (
                <Achtung><p>{eigene ? 'Du teilst dir' : `${daten.name} teilt sich`} dieses Postfach. Auch Mails an {mitbenutzer.join(', ')} werden beantwortet.</p></Achtung>
            )}
            {firmenurlaub && (
                <div className="flex items-start gap-2 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-800">
                    <Building2 aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                    <p><span className="font-medium">Firmenurlaub {zeitraumText(firmenurlaub.von, firmenurlaub.bis)}:</span> {eigene
                        ? 'Dein Postfach antwortet mit der Nachricht des Betriebs. Stellst du selbst etwas ein, geht deine Nachricht vor.'
                        : 'Das Postfach antwortet mit der Nachricht des Betriebs. Eine eigene Nachricht geht vor.'}</p>
                </div>
            )}
        </>
    );
}
