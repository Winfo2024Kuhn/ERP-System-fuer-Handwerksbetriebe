import { SeitenPanel } from '../../components/ui/seiten-panel';
import { AbwesenheitDetailInhalt, FeiertagDetailInhalt } from './AbwesenheitDetail';
import { AnfrageFristDetailInhalt, AnfrageFristFuss } from './AnfrageFristDetail';
import { GeburtstagDetailInhalt } from './GeburtstagDetail';
import { ArtSymbol } from './detailTeile';
import { KALENDER_ARTEN, terminAnzeigeFarbe } from './kalenderArten';
import { useFristErledigt } from './useFristErledigt';
import type { DetailEintrag, Termin } from './kalenderTypen';
import { TerminDetailFuss, TerminDetailInhalt } from './TerminDetail';
import { useTerminLoeschen } from './useTerminLoeschen';

interface EintragDetailProps {
    eintrag: DetailEintrag;
    onSchliessen: () => void;
    onBearbeiten: (termin: Termin) => void;
    /** Nach erfolgreichem Löschen eines Termins (Panel zu, Kalender neu laden). */
    onGeloescht: () => void;
    /** Neuer Stand nach „Als erledigt markieren“ bzw. „Wieder öffnen“ (Panel aktualisieren, Kalender neu laden). */
    onGeaendert: (termin: Termin) => void;
}

/**
 * Seitenpanel rechts mit den Details zu jedem Eintrag im Kalender: Termin,
 * Website-Anfrage, Geburtstag, Abwesenheit oder Feiertag. Bearbeiten und
 * Löschen gibt es nur bei Terminen, die der Benutzer ändern darf; Website-Anfragen
 * lassen sich als erledigt markieren.
 */
export function EintragDetail({ eintrag, onSchliessen, onBearbeiten, onGeloescht, onGeaendert }: EintragDetailProps) {
    const { loeschen, loescht } = useTerminLoeschen(onGeloescht);
    const { setzeErledigt, speichert } = useFristErledigt(onGeaendert);
    const art = KALENDER_ARTEN[eintrag.art];
    const offenAendern = (offen: boolean) => { if (!offen) onSchliessen(); };

    if (eintrag.art === 'TERMIN') {
        const { termin } = eintrag;
        return (
            <SeitenPanel
                offen
                onOffenChange={offenAendern}
                titel={termin.titel}
                untertitel={art.bezeichnung}
                kopfSymbol={<ArtSymbol Icon={art.Icon} farbe={terminAnzeigeFarbe(termin.farbe)} />}
                fuss={<TerminDetailFuss termin={termin} loescht={loescht} onBearbeiten={() => onBearbeiten(termin)} onLoeschen={() => void loeschen(termin)} />}
            >
                <TerminDetailInhalt termin={termin} />
            </SeitenPanel>
        );
    }

    if (eintrag.art === 'ANFRAGE_FRIST') {
        const { termin } = eintrag;
        return (
            <SeitenPanel
                offen
                onOffenChange={offenAendern}
                titel={termin.titel}
                untertitel={termin.erledigtAm ? `${art.bezeichnung}, erledigt` : art.bezeichnung}
                kopfSymbol={<ArtSymbol Icon={art.Icon} farbe={art.farbe} />}
                fuss={<AnfrageFristFuss termin={termin} speichert={speichert} onErledigt={erledigt => void setzeErledigt(termin, erledigt)} />}
            >
                <AnfrageFristDetailInhalt termin={termin} />
            </SeitenPanel>
        );
    }

    if (eintrag.art === 'GEBURTSTAG') {
        return (
            <SeitenPanel offen onOffenChange={offenAendern} titel={eintrag.geburtstag.name} untertitel={art.bezeichnung}
                kopfSymbol={<ArtSymbol Icon={art.Icon} farbe={art.farbe} />}>
                <GeburtstagDetailInhalt geburtstag={eintrag.geburtstag} />
            </SeitenPanel>
        );
    }

    if (eintrag.art === 'FEIERTAG') {
        return (
            <SeitenPanel offen onOffenChange={offenAendern} titel={eintrag.feiertag.bezeichnung} untertitel={art.bezeichnung}
                kopfSymbol={<ArtSymbol Icon={art.Icon} farbe={art.farbe} />}>
                <FeiertagDetailInhalt feiertag={eintrag.feiertag} />
            </SeitenPanel>
        );
    }

    return (
        <SeitenPanel offen onOffenChange={offenAendern} titel={art.bezeichnung} untertitel={eintrag.block.mitarbeiterName}
            kopfSymbol={<ArtSymbol Icon={art.Icon} farbe={art.farbe} />}>
            <AbwesenheitDetailInhalt block={eintrag.block} />
        </SeitenPanel>
    );
}
