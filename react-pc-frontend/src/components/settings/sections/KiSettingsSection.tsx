import { useOptionalAuth } from '../../../auth/AuthContext';
import { ladeKiEinstellungen } from '../../../features/ki/kiEinstellungenApi';
import type { KiEinstellungen } from '../../../features/ki/kiEinstellungenApi';
import { useKiModellListe } from '../../../features/ki/useKiModellListe';
import { BereichThemen, type BereichProps } from '../BereichThemen';
import { EinstellungsKarte } from '../EinstellungsKarte';
import { useEinstellung } from '../useEinstellung';
import { KiAnbieterAbschnitt } from './ki/KiAnbieterAbschnitt';
import { KiFunktionenListe } from './ki/KiFunktionenListe';
import { kiThemen } from './ki/kiStand';
import { KiStatusKasten } from './ki/KiStatusKasten';
import { ladeSpamfilter } from './ki/spamfilterApi';
import { WebseitenAnfragenKarte } from './ki/WebseitenAnfragenKarte';

/**
 * Reiter „KI-Funktionen“: Anbieter mit Schlüssel und Modellen, Anbieter und
 * Modell je Funktion, Spam-Filter für Anfragen von der Webseite.
 *
 * <p>Keine Blackbox: Nach jeder Änderung schickt der Server den kompletten
 * neuen Stand zurück, und die Seite zeichnet sich daraus neu. Was in der
 * Funktionsliste steht, passiert also beim nächsten KI-Aufruf wirklich,
 * inklusive Ersatz-Anbieter oder „aus“ mit Grund. Ohne Schlüssel bleiben die
 * KI-Funktionen aus, alles andere läuft normal.</p>
 */
export function KiSettingsSection({ thema, onThema, onSaved }: BereichProps) {
    // Nicht-werfende Variante: Die Einstellungen werden in Tests auch ohne
    // Anmelde-Rahmen gebaut. In der App ist der AuthProvider immer da.
    const auth = useOptionalAuth();
    const ki = useEinstellung('ki', ladeKiEinstellungen, 'KI-Einstellungen konnten nicht geladen werden.');
    const spamfilter = useEinstellung('spamfilter', ladeSpamfilter, 'Der Stand des Spam-Filters konnte nicht geladen werden.');
    // Live-Modellliste der Anbieter, einmal je Seite, geteilt von allen Modellsuchen.
    const modellListe = useKiModellListe();
    const einstellungen = ki.wert;

    /**
     * Übernimmt den neuen Stand vom Server und frischt die Anmeldung auf,
     * damit „kiAktiv“ app-weit sofort stimmt (KI-Hilfe in der Menüleiste,
     * KI-Knöpfe), ohne Neuladen der Seite.
     */
    const uebernehmen = (stand: KiEinstellungen) => {
        // Neuer oder entfernter Schlüssel: Die Modellliste hängt davon ab, also beim nächsten Öffnen neu laden.
        if (schluesselStand(einstellungen) !== schluesselStand(stand)) modellListe.verwerfen();
        ki.setWert(stand);
        void auth?.refreshMe();
        onSaved?.();
    };

    return (
        <BereichThemen reiter="ki" ariaLabel="Themen der KI-Funktionen" gruppen={kiThemen(einstellungen, spamfilter.wert)} thema={thema} onThema={onThema}>
            {(offen) => {
                if (offen === 'webseite') return <WebseitenAnfragenKarte einstellung={spamfilter} />;
                if (!einstellungen) return <EinstellungsKarte titel={offen === 'funktionen' ? 'Welche Funktion nutzt was?' : 'KI-Anbieter'} stand={ki} />;
                return offen === 'funktionen' ? (
                    <>
                        <KiStatusKasten einstellungen={einstellungen} ort="funktionen" />
                        <KiFunktionenListe einstellungen={einstellungen} onAenderung={uebernehmen} modellListe={modellListe} />
                    </>
                ) : (
                    <>
                        <KiStatusKasten einstellungen={einstellungen} ort="anbieter" />
                        <KiAnbieterAbschnitt einstellungen={einstellungen} onAenderung={uebernehmen} modellListe={modellListe} />
                    </>
                );
            }}
        </BereichThemen>
    );
}

/** Welche Anbieter haben gerade einen Schlüssel? Zum Erkennen, ob sich daran etwas geändert hat. */
function schluesselStand(stand: KiEinstellungen | null): string {
    return (stand?.anbieterListe ?? []).filter((a) => a.schluesselGesetzt).map((a) => a.typ).join(',');
}
