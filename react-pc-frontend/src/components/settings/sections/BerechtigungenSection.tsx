import { BereichThemen, type BereichProps } from '../BereichThemen';
import { EinstellungsKarte } from '../EinstellungsKarte';
import { useEinstellung } from '../useEinstellung';
import { AbteilungenVerwaltenKarte } from './berechtigungen/AbteilungenVerwaltenKarte';
import { abteilungsThema, ladeRechte, rechteThemen } from './berechtigungen/abteilungsRechte';
import { AbteilungsRechteKarte } from './berechtigungen/AbteilungsRechteKarte';
import { ladePostfaecher, POSTFACH_LADEFEHLER } from './berechtigungen/postfachRechte';
import { PostfachSichtbarkeitKarte } from './berechtigungen/PostfachSichtbarkeitKarte';

/**
 * Reiter „Abteilungen & Rechte“: Abteilungen anlegen, umbenennen und löschen,
 * je Abteilung ihre Rechte, und wer welches E-Mail-Postfach sieht.
 */
export function BerechtigungenSection({ thema, onThema }: BereichProps) {
    const rechte = useEinstellung('abteilungsrechte', ladeRechte, 'Berechtigungen konnten nicht geladen werden.');
    const postfaecher = useEinstellung('postfaecher', ladePostfaecher, POSTFACH_LADEFEHLER);
    const abteilungen = rechte.wert;

    /** Nach Hinzufügen, Umbenennen oder Löschen: Verzeichnis, Rechte und Freigaben der Postfächer ziehen nach. */
    const abteilungenGeaendert = () => {
        rechte.neuLaden();
        postfaecher.neuLaden();
    };

    return (
        <BereichThemen reiter="berechtigungen" ariaLabel="Themen der Abteilungen und Rechte" thema={thema} onThema={onThema}
            gruppen={rechteThemen(abteilungen, rechte.fehler, postfaecher.wert, thema)}>
            {(offen) => {
                if (offen === 'abteilungen') return <AbteilungenVerwaltenKarte onGeaendert={abteilungenGeaendert} />;
                if (offen === 'postfaecher') return <PostfachSichtbarkeitKarte einstellung={postfaecher} />;
                const abteilung = abteilungen?.find((abt) => abteilungsThema(abt.abteilungId) === offen);
                if (!abteilungen || !abteilung) {
                    return (
                        <EinstellungsKarte titel="Rechte je Abteilung" stand={{ ...rechte, laedt: rechte.laedt && !abteilungen }}>
                            <p className="max-w-[75ch] text-sm text-slate-600">
                                Noch keine Abteilungen. Füg unter „Abteilungen“ die erste hinzu, danach erscheint sie hier mit ihren Rechten.
                                Beim Mitarbeiter weist du die Abteilung anschließend nur noch zu.
                            </p>
                        </EinstellungsKarte>
                    );
                }
                return (
                    <AbteilungsRechteKarte
                        key={abteilung.abteilungId}
                        abteilung={abteilung}
                        onGespeichert={(neu) => rechte.setWert((bisher) => bisher.map((abt) => (abt.abteilungId === neu.abteilungId ? neu : abt)))}
                    />
                );
            }}
        </BereichThemen>
    );
}
