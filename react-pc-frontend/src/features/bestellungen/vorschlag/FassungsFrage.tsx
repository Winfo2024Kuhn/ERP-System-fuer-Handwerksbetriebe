import { Button } from '../../../components/ui/button';
import { NeueVersionInfo } from '../bestellungenInfos';
import type { DokumentenKette, KetteDokument } from '../ketteTypen';
import { BelegLink } from '../teile/BelegLink';
import type { BestellungsAktionen } from '../umfeld';
import { Vorschlag } from './Vorschlag';
import { belegKurz, unterschiedeText } from './vorschlagTexte';

interface Props {
    kette: DokumentenKette;
    aktionen: BestellungsAktionen;
    gesperrt: boolean;
}

/** „AB 1201 ist vermutlich die neue Version von AB 1184.“ Mehrere Fragen kommen nacheinander. */
export function FassungsFrage({ kette, aktionen, gesperrt }: Props) {
    const [frage, ...weitere] = kette.fassungsVorschlaege ?? [];
    if (!frage) return null;
    const { neu, alt, unterschiede, gruende } = frage;
    const link = (dokument: KetteDokument) => (
        <BelegLink dokument={dokument} onOeffnen={aktionen.oeffnePdf} text={belegKurz(dokument)} className="inline max-w-full whitespace-normal break-words text-left font-medium" />
    );
    return (
        <Vorschlag
            titel="Neue Version?"
            info={<NeueVersionInfo />}
            gruende={gruende.join(' · ')}
            knoepfe={(
                <>
                    <Button size="sm" variant="outline" disabled={gesperrt} onClick={() => aktionen.fassungVergleichen(kette, frage)}>Vergleichen</Button>
                    {/* Die beiden Antworten bleiben auch auf schmalen Karten nebeneinander */}
                    <div className="flex flex-wrap gap-2">
                        <Button size="sm" variant="outline" disabled={gesperrt} onClick={() => aktionen.fassungEntscheiden(kette, neu, alt, 'NEUE_VERSION')}>Ja, neue Version</Button>
                        <Button size="sm" variant="outline" disabled={gesperrt} onClick={() => aktionen.fassungEntscheiden(kette, neu, alt, 'BEIDE_GELTEN')}>Nein, beide gelten</Button>
                    </div>
                </>
            )}
        >
            <p className="break-words">{link(neu)} ist vermutlich die neue Version von {link(alt)}{unterschiedeText(unterschiede)}</p>
            {weitere.length > 0 && <p className="text-[13px] leading-5 text-slate-500">Danach {weitere.length === 1 ? 'kommt noch 1 Frage' : `kommen noch ${weitere.length} Fragen`}.</p>}
        </Vorschlag>
    );
}
