import { SeitenPanel } from '../../components/ui/seiten-panel';
import { AbwesenheitDetailInhalt, FeiertagDetailInhalt } from './AbwesenheitDetail';
import { ArtSymbol } from './detailTeile';
import { KALENDER_ARTEN, terminAnzeigeFarbe } from './kalenderArten';
import type { DetailEintrag, Termin } from './kalenderTypen';
import { TerminDetailFuss, TerminDetailInhalt } from './TerminDetail';
import { useTerminLoeschen } from './useTerminLoeschen';

interface EintragDetailProps {
    eintrag: DetailEintrag;
    onSchliessen: () => void;
    onBearbeiten: (termin: Termin) => void;
    /** Nach erfolgreichem Löschen eines Termins (Panel zu, Kalender neu laden). */
    onGeloescht: () => void;
}

/**
 * Seitenpanel rechts mit den Details zu jedem Eintrag im Kalender: Termin,
 * Abwesenheit oder Feiertag. Bearbeiten und Löschen gibt es nur bei Terminen,
 * die der Benutzer ändern darf.
 */
export function EintragDetail({ eintrag, onSchliessen, onBearbeiten, onGeloescht }: EintragDetailProps) {
    const { loeschen, loescht } = useTerminLoeschen(onGeloescht);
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
