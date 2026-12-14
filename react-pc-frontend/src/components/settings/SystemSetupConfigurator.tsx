import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Brain, CalendarDays, Check, Clock, FolderOpen, Mail, Phone, Shield, ShoppingCart } from 'lucide-react';
import { EmailSettingsSection } from './sections/EmailSettingsSection';
import { DateiOrdnerSection } from './sections/DateiOrdnerSection';
import { KiSettingsSection } from './sections/KiSettingsSection';
import { ZeiterfassungSection } from './sections/ZeiterfassungSection';
import { KalenderSettingsSection } from './sections/KalenderSettingsSection';
import { TelefonSettingsSection } from './sections/TelefonSettingsSection';
import { BerechtigungenSection } from './sections/BerechtigungenSection';
import { IdsSettingsSection } from './sections/IdsSettingsSection';
import { useOptionalAuth } from '../../auth/AuthContext';

/**
 * Die System-Einstellungen als Reiter statt als eine endlose Rolle.
 *
 * <p>Vorher standen acht fachlich unabhängige Blöcke — Postfach, Absender,
 * Rechnungs-Postfach, Server, Datei-Ordner, KI-Key, Webseiten-Anfragen,
 * Zeiterfassung — untereinander in einer einzigen Komponente. Wer ein Feld
 * suchte, musste an allen anderen vorbeiscrollen. Jetzt trägt jeder Reiter
 * genau ein Thema, und ein Häkchen zeigt, was schon eingerichtet ist.</p>
 *
 * <p>Jeder Bereich lädt und speichert selbst. Diese Datei kennt nur die
 * Reiter — dadurch fasst eine Änderung am E-Mail-Bereich die anderen nicht
 * mehr an.</p>
 */

type TabId = 'email' | 'dateien' | 'ki' | 'zeiterfassung' | 'kalender' | 'telefon' | 'ids' | 'berechtigungen';

interface TabDefinition {
    id: TabId;
    label: string;
    icon: React.ReactNode;
    /** Nur für Administratoren sichtbar (zusätzlich zur Sperre der ganzen Seite). */
    nurAdmin?: boolean;
}

const TABS: TabDefinition[] = [
    { id: 'email', label: 'E-Mail', icon: <Mail className="w-4 h-4" /> },
    { id: 'dateien', label: 'Dateien', icon: <FolderOpen className="w-4 h-4" /> },
    { id: 'ki', label: 'KI-Funktionen', icon: <Brain className="w-4 h-4" /> },
    { id: 'zeiterfassung', label: 'Zeiterfassung', icon: <Clock className="w-4 h-4" /> },
    { id: 'kalender', label: 'Kalender', icon: <CalendarDays className="w-4 h-4" />, nurAdmin: true },
    { id: 'telefon', label: 'Telefon', icon: <Phone className="w-4 h-4" /> },
    { id: 'ids', label: 'Lieferanten-Shops', icon: <ShoppingCart className="w-4 h-4" />, nurAdmin: true },
    { id: 'berechtigungen', label: 'Abteilungen & Rechte', icon: <Shield className="w-4 h-4" /> },
];

/** Welche Bereiche sind fertig eingerichtet — für die Häkchen an den Reitern. */
type SetupStatus = Partial<Record<TabId, boolean>>;

function istGueltigerTab(value: string, tabs: TabDefinition[]): value is TabId {
    return tabs.some((tab) => tab.id === value);
}

/**
 * Merkt sich den offenen Reiter in der Adresszeile (z.B. `/einstellungen#ki`).
 *
 * <p>Bewusst `replaceState` statt `pushState`: Sonst müsste man den
 * Zurück-Knopf für jeden angetippten Reiter einmal extra drücken, um die
 * Seite überhaupt zu verlassen. So bleibt die Adresse trotzdem teilbar und
 * ein Lesezeichen landet im richtigen Reiter.</p>
 */
function useTabInHash(tabs: TabDefinition[]): [TabId, (tab: TabId) => void] {
    const [activeTab, setActiveTab] = useState<TabId>(() => {
        const raw = window.location.hash.replace(/^#/, '');
        return istGueltigerTab(raw, tabs) ? raw : 'email';
    });

    // Links wie „Einstellungen → Abteilungen & Rechte“ (`href="#berechtigungen"`) wechseln den Reiter über die Adresse.
    useEffect(() => {
        const beiHashWechsel = () => {
            const raw = window.location.hash.replace(/^#/, '');
            if (istGueltigerTab(raw, tabs)) setActiveTab(raw);
        };
        window.addEventListener('hashchange', beiHashWechsel);
        return () => window.removeEventListener('hashchange', beiHashWechsel);
    }, [tabs]);

    const wechsleTab = useCallback((tab: TabId) => {
        setActiveTab(tab);
        window.history.replaceState(null, '', `${window.location.pathname}#${tab}`);
    }, []);

    return [activeTab, wechsleTab];
}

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
    const [activeTab, wechsleTab] = useTabInHash(tabs);
    const [status, setStatus] = useState<SetupStatus>({});
    // Hochzählen erzwingt ein erneutes Laden der Häkchen nach dem Speichern.
    const [statusVersion, setStatusVersion] = useState(0);
    const tabRefs = useRef<Partial<Record<TabId, HTMLButtonElement | null>>>({});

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

    /** Pfeiltasten wandern durch die Reiter, wie es bei Reitern üblich ist. */
    const handleTabKeyDown = (event: React.KeyboardEvent, index: number) => {
        if (event.key !== 'ArrowRight' && event.key !== 'ArrowLeft') return;
        event.preventDefault();
        const richtung = event.key === 'ArrowRight' ? 1 : -1;
        const nächster = tabs[(index + richtung + tabs.length) % tabs.length];
        wechsleTab(nächster.id);
        tabRefs.current[nächster.id]?.focus();
    };

    return (
        <div>
            <div role="tablist" aria-label="Bereiche der Einstellungen" className="flex flex-wrap items-center gap-1 border-b border-slate-200 mb-6">
                {tabs.map((tab, index) => {
                    const aktiv = activeTab === tab.id;
                    const eingerichtet = status[tab.id];
                    return (
                        <button
                            key={tab.id}
                            ref={(el) => {
                                tabRefs.current[tab.id] = el;
                            }}
                            role="tab"
                            id={`settings-tab-${tab.id}`}
                            aria-selected={aktiv}
                            aria-controls={`settings-panel-${tab.id}`}
                            tabIndex={aktiv ? 0 : -1}
                            onClick={() => wechsleTab(tab.id)}
                            onKeyDown={(e) => handleTabKeyDown(e, index)}
                            className={`flex items-center gap-2 px-4 py-3 text-sm font-medium border-b-2 transition-colors -mb-px ${
                                aktiv
                                    ? 'border-rose-600 text-rose-700'
                                    : 'border-transparent text-slate-500 hover:text-slate-700 hover:border-slate-200'
                            }`}
                        >
                            {tab.icon}
                            {tab.label}
                            {eingerichtet && (
                                <span
                                    title="Eingerichtet"
                                    className="inline-flex items-center justify-center w-4 h-4 rounded-full bg-emerald-100 text-emerald-700"
                                >
                                    <Check className="w-3 h-3" />
                                    <span className="sr-only">Eingerichtet</span>
                                </span>
                            )}
                        </button>
                    );
                })}
            </div>

            {/*
                Nur der offene Reiter wird gebaut. Dadurch fragt die Seite beim
                Aufruf auch nur dessen Einstellungen ab statt aller acht Bereiche
                auf einmal.
            */}
            <div
                role="tabpanel"
                id={`settings-panel-${activeTab}`}
                aria-labelledby={`settings-tab-${activeTab}`}
            >
                {activeTab === 'email' && <EmailSettingsSection onSaved={handleSaved} />}
                {activeTab === 'dateien' && <DateiOrdnerSection onSaved={handleSaved} />}
                {activeTab === 'ki' && <KiSettingsSection onSaved={handleSaved} />}
                {activeTab === 'zeiterfassung' && <ZeiterfassungSection onSaved={handleSaved} />}
                {activeTab === 'kalender' && istAdmin && <KalenderSettingsSection onSaved={handleSaved} />}
                {activeTab === 'telefon' && <TelefonSettingsSection onSaved={handleSaved} />}
                {activeTab === 'ids' && istAdmin && <IdsSettingsSection onSaved={handleSaved} />}
                {activeTab === 'berechtigungen' && <BerechtigungenSection />}
            </div>
        </div>
    );
}
