import { useCallback, useEffect, useMemo, useState } from 'react';
import { Brain, CalendarDays, Clock, FolderOpen, Hash, Mail, Phone, Shield, ShoppingCart } from 'lucide-react';
import { EmailSettingsSection } from './sections/EmailSettingsSection';
import { DateiOrdnerSection } from './sections/DateiOrdnerSection';
import { KiSettingsSection } from './sections/KiSettingsSection';
import { ZeiterfassungSection } from './sections/ZeiterfassungSection';
import { KalenderSettingsSection } from './sections/KalenderSettingsSection';
import { TelefonSettingsSection } from './sections/TelefonSettingsSection';
import { BerechtigungenSection } from './sections/BerechtigungenSection';
import { IdsSettingsSection } from './sections/IdsSettingsSection';
import { NummernSettingsSection } from './sections/NummernSettingsSection';
import type { BereichProps } from './BereichThemen';
import { useReiterInAdresse } from './useReiterInAdresse';
import { UngespeichertBereich } from '../themen/UngespeichertBereich';
import { useUngespeichertWache } from '../themen/useUngespeichert';
import { Reiter, ReiterPanel, type ReiterEintrag } from '../ui/reiter';
import { useOptionalAuth } from '../../auth/AuthContext';

/**
 * Die System-Einstellungen: oben die Reiter, links die Themen des offenen
 * Reiters, rechts genau ein Thema.
 *
 * <p>Jeder Bereich lädt und speichert selbst. Diese Datei kennt nur die
 * Reiter, die Adresse und die eine Rückfrage bei Ungespeichertem. Eine neue
 * Einstellung wird ein Thema im passenden Bereich, nie eine weitere Karte
 * darunter.</p>
 */

type TabId = 'email' | 'dateien' | 'ki' | 'zeiterfassung' | 'kalender' | 'nummern' | 'telefon' | 'ids' | 'berechtigungen';

interface TabDefinition extends ReiterEintrag<TabId> {
    /** Nur für Administratoren sichtbar (zusätzlich zur Sperre der ganzen Seite). */
    nurAdmin?: boolean;
}

const TABS: TabDefinition[] = [
    { id: 'email', label: 'E-Mail', icon: <Mail className="h-4 w-4" aria-hidden="true" /> },
    { id: 'dateien', label: 'Dateien', icon: <FolderOpen className="h-4 w-4" aria-hidden="true" /> },
    { id: 'ki', label: 'KI-Funktionen', icon: <Brain className="h-4 w-4" aria-hidden="true" /> },
    { id: 'zeiterfassung', label: 'Zeiterfassung', icon: <Clock className="h-4 w-4" aria-hidden="true" /> },
    { id: 'kalender', label: 'Kalender', icon: <CalendarDays className="h-4 w-4" aria-hidden="true" />, nurAdmin: true },
    { id: 'nummern', label: 'Nummern für Belege', icon: <Hash className="h-4 w-4" aria-hidden="true" />, nurAdmin: true },
    { id: 'telefon', label: 'Telefon', icon: <Phone className="h-4 w-4" aria-hidden="true" /> },
    { id: 'ids', label: 'Lieferanten-Shops', icon: <ShoppingCart className="h-4 w-4" aria-hidden="true" />, nurAdmin: true },
    { id: 'berechtigungen', label: 'Abteilungen & Rechte', icon: <Shield className="h-4 w-4" aria-hidden="true" /> },
];

/** Welche Bereiche sind fertig eingerichtet — für die Häkchen an den Reitern. */
type SetupStatus = Partial<Record<TabId, boolean>>;

/**
 * Holt nur, was für die Häkchen nötig ist. Die Bereiche laden ihre
 * vollständigen Daten selbst — hier geht es allein um die Frage
 * "steht das schon?", damit bei der Ersteinrichtung sichtbar ist, was
 * noch fehlt.
 *
 * <p>Reine Abfrage ohne eigenen Zustand: So bleibt das Setzen des Zustands
 * im Aufrufer und passiert erst, wenn die Antwort da ist.</p>
 */
async function holeSetupStatus(istAdmin: boolean): Promise<SetupStatus> {
    try {
        const [smtpRes, kiRes, dateiOrdnerRes, telefonRes] = await Promise.all([
            fetch('/api/settings/smtp'),
            fetch('/api/settings/ki'),
            fetch('/api/settings/datei-ordner'),
            fetch('/api/telefon/einstellungen'),
        ]);
        const status: SetupStatus = {};
        if (smtpRes.ok) {
            const data = await smtpRes.json();
            status.email = !!data?.host?.trim() && !!data?.username?.trim() && !!data?.passwordSet;
        }
        if (kiRes.ok) {
            // „KI eingerichtet“ heißt: mindestens eine KI-Funktion läuft wirklich – egal über welchen Anbieter.
            const data = await kiRes.json();
            const funktionen: unknown = data?.funktionen;
            status.ki = Array.isArray(funktionen)
                && funktionen.some((f) => !!f && typeof f === 'object' && (f as { status?: string }).status !== 'AUS');
        }
        if (dateiOrdnerRes.ok) {
            const data = await dateiOrdnerRes.json();
            status.dateien = !!data?.pfad?.trim();
        }
        if (telefonRes?.ok) {
            const data = await telefonRes.json();
            status.telefon = !!data?.aktiv && !!data?.host?.trim() && !!data?.passwortGesetzt;
        }
        if (istAdmin) {
            const idsRes = await fetch('/api/ids/einstellungen');
            if (idsRes?.ok) {
                const data = await idsRes.json();
                status.ids = !!data?.aktiv && Array.isArray(data?.zugaenge)
                    && data.zugaenge.some((z: { aktiv?: boolean }) => !!z?.aktiv);
            }
        }
        return status;
    } catch {
        // Häkchen sind nur ein Hinweis — schlägt der Abruf fehl, bleiben die
        // Reiter eben unmarkiert. Eine Fehlermeldung wäre hier Lärm, denn die
        // Bereiche melden Ladefehler bereits selbst.
        return {};
    }
}

interface SystemSetupConfiguratorProps {
    onSaved?: () => void;
}

export function SystemSetupConfigurator({ onSaved }: SystemSetupConfiguratorProps) {
    // Die Seite ist ohnehin nur für Administratoren; Admin-Reiter bleiben trotzdem ohne Anmeldung unsichtbar.
    const istAdmin = !!useOptionalAuth()?.isAdmin;
    const tabs = useMemo(() => TABS.filter((tab) => !tab.nurAdmin || istAdmin), [istAdmin]);
    const tabIds = useMemo(() => tabs.map((tab) => tab.id), [tabs]);
    const wache = useUngespeichertWache();
    const { aktiv, thema, wechsle } = useReiterInAdresse(tabIds, 'email', wache.darfVerlassen);
    const [status, setStatus] = useState<SetupStatus>({});
    // Hochzählen erzwingt ein erneutes Laden der Häkchen nach dem Speichern.
    const [statusVersion, setStatusVersion] = useState(0);

    useEffect(() => {
        let abgebrochen = false;
        holeSetupStatus(istAdmin).then((neu) => {
            // Nicht mehr setzen, wenn die Seite inzwischen verlassen wurde.
            if (!abgebrochen) setStatus(neu);
        });
        return () => {
            abgebrochen = true;
        };
    }, [statusVersion, istAdmin]);

    /** Nach jedem Speichern die Häkchen nachziehen und die Seite informieren. */
    const handleSaved = useCallback(() => {
        setStatusVersion((version) => version + 1);
        onSaved?.();
    }, [onSaved]);

    const reiter = tabs.map(({ id, label, icon }): ReiterEintrag<TabId> => ({
        id, label, icon, kennzeichen: status[id] ? { art: 'haken', text: 'Eingerichtet' } : undefined,
    }));
    const bereich: BereichProps = { thema, onThema: (neu) => { void wechsle(aktiv, neu); }, onSaved: handleSaved };

    return (
        <UngespeichertBereich wache={wache}>
            <Reiter
                reiter={reiter}
                aktiv={aktiv}
                // Der offene Reiter bleibt beim offenen Thema, statt auf sein erstes zurückzuspringen.
                onWechsel={(ziel) => ziel === aktiv || wechsle(ziel)}
                ariaLabel="Bereiche der Einstellungen"
                idPrefix="einstellungen"
                dicht
            />
            {/* Nur der offene Reiter wird gebaut, damit die Seite nicht alle Einstellungen auf einmal abfragt. */}
            <ReiterPanel idPrefix="einstellungen" id={aktiv}>
                {aktiv === 'email' && <EmailSettingsSection {...bereich} />}
                {aktiv === 'dateien' && <DateiOrdnerSection {...bereich} />}
                {aktiv === 'ki' && <KiSettingsSection {...bereich} />}
                {aktiv === 'zeiterfassung' && <ZeiterfassungSection {...bereich} />}
                {aktiv === 'kalender' && istAdmin && <KalenderSettingsSection {...bereich} />}
                {aktiv === 'nummern' && istAdmin && <NummernSettingsSection {...bereich} />}
                {aktiv === 'telefon' && <TelefonSettingsSection {...bereich} />}
                {aktiv === 'ids' && istAdmin && <IdsSettingsSection {...bereich} />}
                {aktiv === 'berechtigungen' && <BerechtigungenSection {...bereich} />}
            </ReiterPanel>
        </UngespeichertBereich>
    );
}
