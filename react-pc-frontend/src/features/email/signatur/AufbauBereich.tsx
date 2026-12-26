import { useEffect, useState } from 'react';
import { AufbauAuswahl } from './AufbauAuswahl';
import { EigenesHtmlFeld, type HtmlLaden } from './EigenesHtmlFeld';
import { KiGestalten } from './KiGestalten';
import type { AufbauBeispiel } from './signaturApi';
import { AUFBAUTEN, EIGENES_HTML, nutztEigenesHtml, type AufbauId, type SignaturDaten } from './signaturDaten';
import { Abschnitt } from '../gemeinsam/FormularTeile';
import { useHtmlHinweise } from './useHtmlHinweise';
import { useKiGestalten } from './useKiGestalten';

interface AufbauBereichProps {
    daten: SignaturDaten;
    fassung: number;
    beispiele: AufbauBeispiel[] | null;
    aendere: (teil: Partial<SignaturDaten>) => void;
    gesperrt: boolean;
    onBeschaeftigt: (grund: string | null) => void;
}

/** Aufbau wählen, eigenes HTML pflegen und mit der KI gestalten. Alle drei ändern dieselben zwei Werte. */
export function AufbauBereich({ daten, fassung, beispiele, aendere, gesperrt, onBeschaeftigt }: AufbauBereichProps) {
    const eigenes = nutztEigenesHtml(daten);
    const [letzterAufbau, setLetzterAufbau] = useState<AufbauId>(eigenes ? AUFBAUTEN[0].id : daten.vorlage);
    const pruefung = useHtmlHinweise(eigenes ? daten.eigenesHtml : '');
    const [laden, setLaden] = useState<HtmlLaden>(null);
    const ki = useKiGestalten({ daten, fassung, aendere, merkeHinweise: pruefung.merke });

    // Datei, fertiger Aufbau, KI und Tippen ändern dasselbe HTML: Es läuft immer nur eins davon.
    const grund = ki.laedt ? 'Die KI arbeitet noch.' : laden ? 'Das HTML wird noch geladen.' : null;
    useEffect(() => {
        onBeschaeftigt(grund);
        return () => onBeschaeftigt(null);
    }, [grund, onBeschaeftigt]);
    const zu = gesperrt || grund !== null;

    return (
        <>
            <Abschnitt titel="Aufbau">
                <AufbauAuswahl wert={daten.vorlage} beispiele={beispiele} gesperrt={zu} onChange={(vorlage) => {
                    if (vorlage !== EIGENES_HTML) setLetzterAufbau(vorlage);
                    aendere({ vorlage });
                }} />
                {eigenes && (
                    <EigenesHtmlFeld daten={daten} letzterAufbau={letzterAufbau} gesperrt={zu} laden={laden} onLaden={setLaden} pruefung={pruefung} onChange={(eigenesHtml) => aendere({ eigenesHtml })} />
                )}
            </Abschnitt>
            <KiGestalten ki={ki} gesperrt={gesperrt || laden !== null} />
        </>
    );
}
