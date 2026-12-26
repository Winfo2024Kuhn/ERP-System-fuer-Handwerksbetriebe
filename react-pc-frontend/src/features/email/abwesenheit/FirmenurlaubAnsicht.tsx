import { useState } from 'react';
import { LadenOderFehler } from '../../../components/ui/laden-oder-fehler';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { betriebLoeschUrl, ladeBetrieb, speichereBetrieb, type BetriebsAbwesenheit, type BetriebVorgaben, type Postfach } from './abwesenheitApi';
import { ausBetriebsEintrag, betriebAnfrage, entwurfMitText, neuerEntwurf, type AbwesenheitEntwurf } from './abwesenheitEntwurf';
import { AbwesenheitFormular, type FormularStart } from './AbwesenheitFormular';
import { AbwesenheitUebersicht } from './AbwesenheitUebersicht';
import { AntwortVorschau } from './AntwortVorschau';
import { VorbeiListe } from './FruehereAbwesenheiten';
import { PostfachAuswahl } from './PostfachAuswahl';
import { useAbwesenheitLoeschen } from './useAbwesenheitLoeschen';
import { useAntwortSchalter } from './useAntwortSchalter';

const BETRIEB = { art: 'betrieb' } as const;

function werAntwortet({ allePostfaecher, postfaecher, status }: BetriebsAbwesenheit): string {
    if (allePostfaecher) return status === 'AUS' ? 'Für alle Postfächer' : 'Alle Postfächer antworten';
    return `${status === 'AUS' ? 'Für' : 'Es antwortet:'} ${postfaecher.map((p) => p.emailAdresse).join(', ') || 'Standard-Konto'}`;
}

const absenderAus = (alle: boolean, postfaecher: Postfach[]) => (!alle && postfaecher.length > 0
    ? { name: postfaecher[0].anzeigename || postfaecher[0].emailAdresse, adresse: postfaecher[0].emailAdresse }
    : { name: 'Dein Betrieb', adresse: 'aus dem Postfach, an das geschrieben wurde' });

/** Postfächer am Eintrag bleiben wählbar, auch wenn sie inzwischen jemandem gehören. */
const waehlbar = (vorgaben: BetriebVorgaben, vorhandene: Postfach[]) =>
    [...vorgaben.postfaecher, ...vorhandene.filter((p) => !vorgaben.postfaecher.some((v) => v.id === p.id))];

/** Firmenurlaub für alle Postfächer oder einzelne allgemeine, mit denselben Bausteinen wie die eigene Abwesenheit. */
export function FirmenurlaubAnsicht({ vorgaben }: { vorgaben: BetriebVorgaben }) {
    const toast = useToast();
    const alleErlaubt = vorgaben.allePostfaecherErlaubt;
    const liste = useNachladeListe<BetriebsAbwesenheit>('betrieb', ladeBetrieb, toast.error);
    const [formular, setFormular] = useState<(FormularStart & { vorhandene: Postfach[] }) | null>(null);
    const schalter = useAntwortSchalter<BetriebsAbwesenheit>((e) => speichereBetrieb(betriebAnfrage(ausBetriebsEintrag(e))), liste.ersetze);
    const { istSichtbar, loesche } = useAbwesenheitLoeschen(betriebLoeschUrl, liste.neuLaden);

    const sache = alleErlaubt ? 'Firmenurlaub' : 'Abwesenheit';
    const vorauswahl: Partial<AbwesenheitEntwurf> = {
        allePostfaecher: alleErlaubt, postfachIds: !alleErlaubt && vorgaben.postfaecher.length === 1 ? [vorgaben.postfaecher[0].id] : [],
    };
    const bearbeite = (e: BetriebsAbwesenheit) => setFormular({ entwurf: ausBetriebsEintrag(e), vorhandene: e.postfaecher });

    const speichern = async (entwurf: AbwesenheitEntwurf) => {
        const neu = await speichereBetrieb(betriebAnfrage(entwurf));
        if (entwurf.id === null) liste.neuLaden(); else liste.ersetze(neu);
        toast.success(`${sache} gespeichert.`);
        setFormular(null);
    };

    if (formular) {
        const postfaecher = waehlbar(vorgaben, formular.vorhandene);
        const neuerTitel = alleErlaubt ? 'Neuer Firmenurlaub' : 'Neue Abwesenheit';
        return (
            <AbwesenheitFormular
                titel={formular.entwurf.id === null ? neuerTitel : `${sache} bearbeiten`}
                start={formular} wer={BETRIEB} signaturHtml={vorgaben.signaturHtml}
                absender={(e) => absenderAus(e.allePostfaecher, postfaecher.filter((p) => e.postfachIds.includes(p.id)))}
                postfachWahl={(entwurf, onChange) => <PostfachAuswahl entwurf={entwurf} alleErlaubt={alleErlaubt} postfaecher={postfaecher} onChange={onChange} />}
                onSpeichern={speichern} onSchliessen={() => setFormular(null)}
            />
        );
    }
    if (liste.eintraege.length === 0 && (liste.laedt || liste.fehler)) {
        return <LadenOderFehler text="Firmenurlaub wird geladen …" fehler={liste.fehler} onErneut={liste.neuLaden} />;
    }
    const sichtbar = liste.eintraege.filter(istSichtbar);
    // Der Server liefert das Späteste zuerst; oben soll stehen, was als Nächstes dran ist.
    const aktuelle = sichtbar.filter((e) => e.status !== 'ABGELAUFEN').reverse();
    const vorbei = sichtbar.filter((e) => e.status === 'ABGELAUFEN');
    return (
        <AbwesenheitUebersicht
            titel={alleErlaubt ? 'Firmenurlaub' : 'Allgemeine Postfächer'}
            eintraege={aktuelle}
            wer={BETRIEB}
            schalter={schalter}
            leerTitel={alleErlaubt ? 'Kein Firmenurlaub eingestellt' : 'Keine Abwesenheit eingestellt'}
            leerText={alleErlaubt ? 'Sag, wann ihr zu habt. Alle Postfächer geben dann automatisch Bescheid.' : 'Sag, wann ihr nicht erreichbar seid. Das Postfach gibt dann automatisch Bescheid.'}
            neuText={alleErlaubt ? 'Neuer Firmenurlaub' : 'Neue Abwesenheit'}
            onNeu={() => setFormular({ entwurf: neuerEntwurf(vorgaben.vorschlag, vorauswahl), vorhandene: [] })}
            onBearbeiten={bearbeite}
            onLoeschen={loesche}
            oben={(e) => e.titel}
            postfach={werAntwortet}
            vorschau={(e) => <AntwortVorschau absender={absenderAus(e.allePostfaecher, e.postfaecher)} antwort={e} signaturHtml={vorgaben.signaturHtml} />}
        >
            {vorbei.length > 0 && (
                <section aria-label="Vorbei" className="space-y-2">
                    <h4 className="text-sm font-semibold text-slate-900">Vorbei</h4>
                    <VorbeiListe eintraege={vorbei} zusatz={(e) => e.titel} onText={(e) => setFormular({ entwurf: entwurfMitText(e, vorauswahl), vorhandene: [] })} />
                </section>
            )}
            {liste.gesamt > liste.eintraege.length && <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />}
        </AbwesenheitUebersicht>
    );
}
