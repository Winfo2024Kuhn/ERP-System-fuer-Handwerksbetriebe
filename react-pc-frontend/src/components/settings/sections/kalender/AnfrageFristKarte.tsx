import { useId, useState } from 'react';
import { Link } from 'react-router-dom';
import { CalendarClock, Check, Copy, ExternalLink, Inbox, Mail } from 'lucide-react';
import { Button } from '../../../ui/button';
import { HintergrundInfo } from '../../../ui/info-button';
import { Input } from '../../../ui/input';
import { Schalter } from '../../../ui/schalter';
import { useToast } from '../../../ui/toast';
import { SaveButton, SettingsCard } from '../../settingsUi';
import { beispielText, fristText, pruefeFrist, type AnfrageFrist, type KalenderEinstellungen } from './kalenderEinstellungen';
import { useFristVorschau } from './useFristVorschau';

const PLATZHALTER = '{{ANTWORTFRIST}}';

interface Entwurf {
    aktiv: boolean;
    von: string;
    bis: string;
}

const entwurfAus = (f: AnfrageFrist): Entwurf => ({ aktiv: f.aktiv, von: String(f.vonWerktage), bis: String(f.bisWerktage) });

interface AnfrageFristKarteProps {
    gespeichert: AnfrageFrist;
    onSpeichern: (teil: Partial<KalenderEinstellungen>, erfolg: string) => Promise<KalenderEinstellungen | null>;
}

/**
 * Karte „Website-Anfragen“: ob zu jeder Anfrage ein Rückmelde-Termin entsteht
 * und mit welcher Frist. Das Beispiel rechnet der Server, damit Feiertage stimmen.
 */
export function AnfrageFristKarte({ gespeichert, onSpeichern }: AnfrageFristKarteProps) {
    const id = useId();
    const [entwurf, setEntwurf] = useState<Entwurf>(() => entwurfAus(gespeichert));
    const [basis, setBasis] = useState<Entwurf>(() => entwurfAus(gespeichert));
    const [speichert, setSpeichert] = useState(false);
    const fehler = pruefeFrist(entwurf.von, entwurf.bis);
    const vorschau = useFristVorschau(fehler ? null : Number(entwurf.bis));
    const geaendert = entwurf.aktiv !== basis.aktiv || entwurf.von.trim() !== basis.von || entwurf.bis.trim() !== basis.bis;
    const sperrGrund = fehler ?? (!geaendert ? 'Keine Änderung zum Speichern.' : undefined);

    const setze = (teil: Partial<Entwurf>) => setEntwurf(alt => ({ ...alt, ...teil }));

    const speichern = async () => {
        if (sperrGrund || speichert) return;
        setSpeichert(true);
        const neu = await onSpeichern({
            anfrageFrist: { aktiv: entwurf.aktiv, vonWerktage: Number(entwurf.von), bisWerktage: Number(entwurf.bis) },
        }, 'Frist für Website-Anfragen gespeichert.');
        if (neu) {
            setEntwurf(entwurfAus(neu.anfrageFrist));
            setBasis(entwurfAus(neu.anfrageFrist));
        }
        setSpeichert(false);
    };

    const zahlFeld = (feld: 'von' | 'bis', beschriftung: string) => (
        <Input
            id={`${id}-${feld}`}
            aria-label={beschriftung}
            aria-invalid={fehler ? true : undefined}
            aria-describedby={fehler ? `${id}-fehler` : undefined}
            inputMode="numeric"
            maxLength={2}
            value={entwurf[feld]}
            onChange={e => setze({ [feld]: e.target.value })}
            className="h-9 w-14 text-center tabular-nums"
        />
    );

    return (
        <SettingsCard
            icon={<Inbox aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            title="Website-Anfragen"
            info={<FristInfo />}
            description={<p>Zu jeder Anfrage über die Website steht im Kalender ein Termin, bis wann sich jemand beim Kunden melden sollte.</p>}
        >
            <fieldset disabled={speichert} aria-label="Frist für Website-Anfragen" className="min-w-0 max-w-3xl space-y-4">
                <Schalter an={entwurf.aktiv} onChange={aktiv => setze({ aktiv })} beschriftung="Rückmelde-Termin automatisch eintragen" />

                <div className="space-y-2">
                    <p className="flex flex-wrap items-center gap-2 text-sm text-slate-800">
                        Antwort innerhalb von {zahlFeld('von', 'Frist von (Werktage)')} bis {zahlFeld('bis', 'Frist bis (Werktage)')} Werktagen
                    </p>
                    {fehler ? (
                        <p id={`${id}-fehler`} role="alert" className="text-sm text-red-700">{fehler}</p>
                    ) : (
                        <p className="flex items-center gap-2 text-sm text-slate-600" aria-live="polite">
                            <CalendarClock aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-400" />
                            {vorschau?.stand === 'da' ? beispielText(vorschau.datum)
                                : vorschau?.stand === 'fehlt' ? 'Für diese Frist gibt es gerade kein Beispiel.'
                                    : 'Beispiel wird berechnet …'}
                        </p>
                    )}
                </div>

                <PlatzhalterHinweis frist={fehler ? null : fristText(Number(entwurf.von), Number(entwurf.bis))} />

                <SaveButton onClick={() => void speichern()} saving={speichert} disabled={!!sperrGrund} title={sperrGrund}>
                    Frist speichern
                </SaveButton>
            </fieldset>
        </SettingsCard>
    );
}

/** Hinweis mit Kopierknopf: Platzhalter für die Bestätigungsmail. */
function PlatzhalterHinweis({ frist }: { frist: string | null }) {
    const toast = useToast();
    const [kopiert, setKopiert] = useState(false);
    const kopieren = () => {
        navigator.clipboard.writeText(PLATZHALTER)
            .then(() => {
                setKopiert(true);
                toast.success(`Platzhalter ${PLATZHALTER} kopiert.`);
            })
            .catch(() => toast.error(`Kopieren hat nicht geklappt. Bitte ${PLATZHALTER} von Hand eintragen.`));
    };
    return (
        <div className="flex items-start gap-3 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
            <Mail aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
            <div className="min-w-0 flex-1 space-y-2">
                <p>
                    Damit die Frist auch in der Bestätigungsmail steht, trag im Mailtext{' '}
                    <code className="rounded bg-white px-1.5 py-0.5 font-mono text-xs text-slate-800 ring-1 ring-slate-200">{PLATZHALTER}</code> ein.
                    {frist && <> Dort steht dann „{frist}“.</>}
                </p>
                <div className="flex flex-wrap items-center gap-3">
                    <Button type="button" variant="outline" size="sm" onClick={kopieren} aria-label="Platzhalter kopieren">
                        {kopiert ? <Check aria-hidden="true" className="h-4 w-4 text-emerald-600" /> : <Copy aria-hidden="true" className="h-4 w-4" />}
                        {kopiert ? 'Kopiert' : 'Kopieren'}
                    </Button>
                    <Link to="/email-textvorlagen" className="inline-flex items-center gap-1.5 rounded font-medium text-rose-700 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                        <ExternalLink aria-hidden="true" className="h-4 w-4" />
                        Mailtexte für Dokumente öffnen
                    </Link>
                </div>
            </div>
        </div>
    );
}

function FristInfo() {
    return (
        <HintergrundInfo
            titel="Website-Anfragen"
            hintergrund="Kommt eine Anfrage über die Website, legt das Programm einen ganztägigen Termin „Rückmeldung“ an. Datum ist der letzte Tag der Frist. Werktage sind Montag bis Freitag ohne Feiertage. Den Termin bekommen alle, deren Abteilung „Webseiten-Anfragen“ bekommt; gibt es niemanden, sieht ihn die ganze Firma."
            wirkung="Der Termin erscheint pink im Kalender und verlinkt die Anfrage. Sobald jemand dem Kunden selbst eine Mail schreibt oder ein Dokument schickt, die Anfrage auf ‚Beendet‘ gesetzt oder zum Projekt wird, wird er automatisch als erledigt durchgestrichen. Ändert man die Frist, gilt sie nur für neue Anfragen; bestehende Termine bleiben."
        />
    );
}
