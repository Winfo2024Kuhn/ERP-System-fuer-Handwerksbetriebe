import { useId, useState } from 'react';
import { AlertTriangle, Plus } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import { LohnabrechnungNachtragenDialog } from '../mitarbeiter/LohnabrechnungNachtragenDialog';
import type { FehlendeLohnabrechnung } from './erfolgsanalyseTypen';
import {
    eintragSchluessel, keineImJahrText, keinLohnLabel, kopfText, nachtragenLabel, nachMonatGruppiert, sichtbareEintraege, zeilenText,
} from './lohnLueckenRegeln';
import { useKeinLohn } from './useKeinLohn';

interface Props {
    /** `null`: der Benutzer darf keine Löhne sehen. */
    eintraege: FehlendeLohnabrechnung[] | null | undefined;
    /** Abgelaufenes Jahr ganz ohne Lohnabrechnungen. */
    keineImJahr: boolean | null | undefined;
    jahr: number;
    /** Nachtragen und „Kein Lohn“ nur Admins; alle anderen mit Lohn-Recht sehen nur, was fehlt. */
    darfAendern: boolean;
    /** Nach Nachtragen oder Vermerk: Zahlen neu laden. */
    onGeaendert: () => void;
}

type Nachtrag = { eintrag: FehlendeLohnabrechnung } | { freiImJahr: true };

const HINTERGRUND = {
    grund: 'Für jeden aktiven Mitarbeiter wird ab seinem Eintritt für jeden abgelaufenen Monat eine Lohnabrechnung mit Bruttolohn erwartet. Normalerweise kommen sie automatisch aus den E-Mails des Steuerberaters. Fehlt bei einem Mitarbeiter das Eintrittsdatum, wird er ab Januar erwartet.',
    admin: ' Trag das Eintrittsdatum beim Mitarbeiter ein, dann verschwinden die Monate davor.',
    inhaber: ' Der Inhaber wird nicht erwartet.',
};
const WIRKUNG = {
    grund: 'Solange eine Abrechnung fehlt, fehlt dieser Lohn in den Ausgaben und „Bleibt übrig“ ist zu hoch.',
    admin: ' Mit „Nachtragen“ trägst du den Bruttolohn selbst ein, die PDF kannst du dazulegen. „Kein Lohn in diesem Monat“ nimmt den Eintrag aus der Liste, zum Beispiel bei unbezahltem Urlaub.',
};

/** Hinweis unter den Kennzahlen: welche Lohnabrechnungen fehlen, für Admins mit Nachtragen und „Kein Lohn“. */
export function FehlendeLohnabrechnungen({ eintraege, keineImJahr, jahr, darfAendern, onGeaendert }: Props) {
    const id = useId();
    const [alleZeigen, setAlleZeigen] = useState(false);
    const [nachtrag, setNachtrag] = useState<Nachtrag | null>(null);
    const { ausgeblendet, vermerken } = useKeinLohn(onGeaendert);

    if (eintraege == null) return null;
    const { zeilen, anzahl, gekuerzt } = sichtbareEintraege(eintraege, ausgeblendet, alleZeigen);
    if (anzahl === 0 && keineImJahr !== true) return null;

    return (
        <section aria-labelledby={`${id}-kopf`} className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-amber-900">
            <div className="flex items-start gap-2">
                <AlertTriangle aria-hidden className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
                <div className="min-w-0 flex-1">
                    {anzahl > 0 ? (
                        <>
                            <div className="flex items-start gap-1">
                                <p id={`${id}-kopf`} className="text-sm font-medium">{kopfText(anzahl)}</p>
                                <HintergrundInfo titel="Fehlende Lohnabrechnungen"
                                    hintergrund={`${HINTERGRUND.grund}${darfAendern ? HINTERGRUND.admin : ''}${HINTERGRUND.inhaber}`}
                                    wirkung={`${WIRKUNG.grund}${darfAendern ? WIRKUNG.admin : ''}`} />
                            </div>
                            <Zeilen zeilen={zeilen} darfAendern={darfAendern} onNachtragen={e => setNachtrag({ eintrag: e })} onKeinLohn={vermerken} />
                            {anzahl > 5 && (
                                <Button variant="ghost" size="sm" aria-expanded={!gekuerzt} className="mt-2 -ml-3"
                                    onClick={() => setAlleZeigen(a => !a)}>
                                    {gekuerzt ? `Alle ${anzahl} anzeigen` : 'Weniger anzeigen'}
                                </Button>
                            )}
                        </>
                    ) : (
                        <>
                            <p id={`${id}-kopf`} className="text-sm font-medium">{keineImJahrText(jahr)}</p>
                            {darfAendern && (
                                <Button variant="outline" size="sm" className="mt-3" onClick={() => setNachtrag({ freiImJahr: true })}>
                                    <Plus aria-hidden className="h-4 w-4" />
                                    Lohnabrechnung nachtragen
                                </Button>
                            )}
                        </>
                    )}
                    {!darfAendern && <p className="mt-2 text-sm">Lohnabrechnungen nachtragen können nur Admins.</p>}
                </div>
            </div>
            {nachtrag && (
                <LohnabrechnungNachtragenDialog
                    {...('eintrag' in nachtrag
                        ? {
                            mitarbeiter: { id: nachtrag.eintrag.mitarbeiterId, name: nachtrag.eintrag.mitarbeiterName },
                            vorgabe: { jahr: nachtrag.eintrag.jahr, monat: nachtrag.eintrag.monat },
                            zeitraumFest: true,
                        }
                        : { vorgabe: { jahr, monat: 1 }, jahrFest: true })}
                    onGespeichert={onGeaendert}
                    onSchliessen={() => setNachtrag(null)}
                />
            )}
        </section>
    );
}

interface ZeilenProps {
    zeilen: FehlendeLohnabrechnung[];
    darfAendern: boolean;
    onNachtragen: (e: FehlendeLohnabrechnung) => void;
    onKeinLohn: (e: FehlendeLohnabrechnung) => void;
}

function Zeilen({ zeilen, darfAendern, onNachtragen, onKeinLohn }: ZeilenProps) {
    return (
        <div className="mt-3 space-y-3">
            {nachMonatGruppiert(zeilen).map(gruppe => (
                <ul key={gruppe.titel} aria-label={gruppe.titel} className="divide-y divide-amber-200/70 rounded-lg border border-amber-200 bg-white/60">
                    {gruppe.eintraege.map(e => (
                        <li key={eintragSchluessel(e)} className="flex flex-wrap items-center gap-x-3 gap-y-2 px-3 py-2">
                            <span className="min-w-0 flex-1 break-words text-sm text-slate-800">{zeilenText(e)}</span>
                            {darfAendern && (
                                <div className="flex shrink-0 items-center gap-1">
                                    <Button variant="outline" size="sm" aria-label={nachtragenLabel(e)} onClick={() => onNachtragen(e)}>Nachtragen</Button>
                                    <Button variant="ghost" size="sm" aria-label={keinLohnLabel(e)} className="text-slate-600 hover:bg-amber-100 hover:text-slate-900"
                                        onClick={() => onKeinLohn(e)}>
                                        Kein Lohn in diesem Monat
                                    </Button>
                                </div>
                            )}
                        </li>
                    ))}
                </ul>
            ))}
        </div>
    );
}
