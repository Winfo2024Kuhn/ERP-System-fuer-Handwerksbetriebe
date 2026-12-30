import { useState } from 'react';
import { Button } from '../../../components/ui/button';
import type { DokumentenKette } from '../ketteTypen';
import type { BestellungsAktionen } from '../umfeld';
import { FassungsFrage } from './FassungsFrage';
import { GutschriftVorschlag } from './GutschriftVorschlag';

/** So viele Gutschriften zuerst, damit eine Karte nicht endlos wird. */
const GUTSCHRIFTEN_ZUERST = 2;

interface Props {
    kette: DokumentenKette;
    aktionen: BestellungsAktionen;
    gesperrt: boolean;
}

/** Was das Programm zu einer Bestellung wissen will oder vorschlägt. In Karte und Liste dasselbe. */
export function BestellungsVorschlaege({ kette, aktionen, gesperrt }: Props) {
    const [alle, setAlle] = useState(false);
    const vorschlaege = (kette.gutschriftVorschlaege ?? []).flatMap(vorschlag => {
        const gutschrift = kette.dokumente.find(d => d.id === vorschlag.gutschriftId);
        return gutschrift ? [{ vorschlag, gutschrift }] : [];
    });
    const sichtbar = alle ? vorschlaege : vorschlaege.slice(0, GUTSCHRIFTEN_ZUERST);
    return (
        <div className="max-w-3xl space-y-5">
            <FassungsFrage kette={kette} aktionen={aktionen} gesperrt={gesperrt} />
            {sichtbar.map(({ vorschlag, gutschrift }) => (
                <GutschriftVorschlag key={gutschrift.id} vorschlag={vorschlag} gutschrift={gutschrift} kette={kette} aktionen={aktionen} gesperrt={gesperrt} />
            ))}
            {vorschlaege.length > sichtbar.length && <Button size="sm" variant="outline" onClick={() => setAlle(true)}>Alle {vorschlaege.length} Gutschriften anzeigen</Button>}
        </div>
    );
}
