/* eslint-disable react-refresh/only-export-components */
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { vergissDokumentPositionen } from '../features/bestellungen/dokumentPositionen';
import { vergissVerlaeufe } from '../features/email/verlaufVorrat';
import { entferneAltenAnmeldeCode } from '../lib/frontendProfil';

export interface AuthUser {
    id: number;
    displayName: string;
    username: string | null;
    active: boolean;
    roles: string[];
    admin: boolean;
    /** Admin muss noch die Ersteinrichtung abschließen (Mailserver unvollständig). */
    requiresInitialSetup: boolean;
    /**
     * Für irgendeinen KI-Anbieter ist ein Schlüssel hinterlegt. Ohne ihn bleiben
     * die KI-Funktionen aus, alles andere läuft normal. Gilt für alle Nutzer.
     */
    kiAktiv: boolean;
    /**
     * KI-Funktionen, die gerade wirklich laufen (z. B. `PROGRAMM_HILFE`). Fehlt
     * die Liste (älterer Server), gilt `kiAktiv` für alle Funktionen.
     */
    kiFunktionen?: string[];
    /** Verknüpfter Mitarbeiter; den Anmelde-Code der Handy-App liefert der Server hier nicht. */
    mitarbeiter?: {
        id: number;
    } | null;
}

interface LoginResult {
    success: boolean;
    message?: string;
}

interface RegisterResult {
    success: boolean;
    message?: string;
}

interface AuthContextValue {
    user: AuthUser | null;
    loading: boolean;
    isAuthenticated: boolean;
    isAdmin: boolean;
    login: (username: string, password: string) => Promise<LoginResult>;
    logout: () => Promise<void>;
    register: (displayName: string, username: string, password: string) => Promise<RegisterResult>;
    refreshMe: () => Promise<AuthUser | null>;
    /**
     * Der Server hat bei der letzten Anmeldeprüfung nicht geantwortet (Funkloch, Zeitüberschreitung).
     * Dann zeigen die Routen „Server antwortet nicht“ statt auf die Anmeldeseite zu springen.
     */
    verbindungsProblem: boolean;
    /** Anmeldung erneut prüfen – für „Erneut versuchen“. */
    erneutPruefen: () => Promise<void>;
    hasRole: (role: string) => boolean;
}

const FRONTEND_USER_STORAGE_KEY = 'frontendUserSelection';

/**
 * Länger wartet die Anmeldeprüfung nicht auf den Server. Die Antwort ist winzig – kommt sie
 * so lange nicht, hängt die Verbindung, und ein endlos drehender Kreisel hilft niemandem.
 */
export const ANMELDUNG_TIMEOUT_MS = 20_000;

const AuthContext = createContext<AuthContextValue | null>(null);

function syncFrontendUserSelection(user: AuthUser | null) {
    try {
        if (!user) {
            localStorage.removeItem(FRONTEND_USER_STORAGE_KEY);
            return;
        }

        localStorage.setItem(
            FRONTEND_USER_STORAGE_KEY,
            JSON.stringify({
                id: user.id,
                displayName: user.displayName,
                mitarbeiterId: user.mitarbeiter?.id || null,
                roles: user.roles || [],
            })
        );
    } catch {
        // localStorage unavailable (privacy mode, storage quota exceeded, etc.)
    }
}

async function parseResponseMessage(res: Response, fallback: string): Promise<string> {
    try {
        const data = await res.json();
        if (typeof data?.message === 'string' && data.message.trim()) {
            return data.message;
        }
    } catch {
        // ignore
    }
    return fallback;
}

interface Anmeldestand {
    user: AuthUser | null;
    /** Keine Antwort vom Server (Funkloch oder Zeitüberschreitung). */
    verbindungsProblem: boolean;
}

/** Fragt beim Server nach, wer angemeldet ist – ohne Zustand zu ändern. */
async function frageAnmeldungAb(): Promise<Anmeldestand> {
    const abbruch = new AbortController();
    const timer = setTimeout(() => abbruch.abort(), ANMELDUNG_TIMEOUT_MS);
    let res: Response;
    try {
        res = await fetch('/api/auth/me', {
            credentials: 'same-origin',
            signal: abbruch.signal,
        });
    } catch {
        // Keine Antwort (Funkloch oder Zeitüberschreitung): Ob die Sitzung noch gilt, wissen wir nicht.
        clearTimeout(timer);
        return { user: null, verbindungsProblem: true };
    }

    try {
        if (!res.ok) {
            return { user: null, verbindungsProblem: false };
        }
        const data: AuthUser = await res.json();
        return { user: data, verbindungsProblem: false };
    } catch {
        // Der Server hat geantwortet, aber unbrauchbar (z. B. Fehlerseite statt JSON): wie abgemeldet.
        return { user: null, verbindungsProblem: false };
    } finally {
        clearTimeout(timer);
    }
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
    const [user, setUser] = useState<AuthUser | null>(null);
    const [loading, setLoading] = useState(true);
    const [verbindungsProblem, setVerbindungsProblem] = useState(false);

    const letzterBenutzer = useRef<number | null>(null);

    /** Übernimmt das Ergebnis der Anmeldeprüfung in den Zustand. */
    const uebernehmeAnmeldung = useCallback((ergebnis: Anmeldestand): AuthUser | null => {
        // Gemerkte E-Mail-Verläufe gehören genau einem Benutzer
        if (letzterBenutzer.current !== (ergebnis.user?.id ?? null)) vergissVerlaeufe();
        letzterBenutzer.current = ergebnis.user?.id ?? null;
        setVerbindungsProblem(ergebnis.verbindungsProblem);
        setUser(ergebnis.user);
        syncFrontendUserSelection(ergebnis.user);
        return ergebnis.user;
    }, []);

    const refreshMe = useCallback(
        async (): Promise<AuthUser | null> => uebernehmeAnmeldung(await frageAnmeldungAb()),
        [uebernehmeAnmeldung],
    );

    useEffect(() => {
        entferneAltenAnmeldeCode();
        frageAnmeldungAb()
            .then(uebernehmeAnmeldung)
            .finally(() => setLoading(false));
    }, [uebernehmeAnmeldung]);

    const erneutPruefen = useCallback(async () => {
        setLoading(true);
        try {
            await refreshMe();
        } finally {
            setLoading(false);
        }
    }, [refreshMe]);

    const login = useCallback(async (username: string, password: string): Promise<LoginResult> => {
        const body = new URLSearchParams();
        body.set('username', username.trim());
        body.set('password', password);

        try {
            const res = await fetch('/api/auth/login', {
                method: 'POST',
                headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
                body: body.toString(),
                credentials: 'same-origin',
            });

            if (!res.ok) {
                const message = await parseResponseMessage(res, 'Benutzername oder Passwort ist ungültig.');
                return { success: false, message };
            }

            const me = await refreshMe();
            if (!me) {
                return { success: false, message: 'Login konnte nicht bestätigt werden.' };
            }

            return { success: true };
        } catch {
            return { success: false, message: 'Verbindung zum Server fehlgeschlagen.' };
        }
    }, [refreshMe]);

    const logout = useCallback(async () => {
        try {
            await fetch('/api/auth/logout', {
                method: 'POST',
                credentials: 'same-origin',
            });
        } catch {
            // ignore
        } finally {
            setUser(null);
            syncFrontendUserSelection(null);
            // Gemerkte Artikelpositionen und E-Mail-Verläufe gehören zur Sitzung des abgemeldeten Benutzers
            vergissDokumentPositionen();
            vergissVerlaeufe();
        }
    }, []);

    const register = useCallback(async (displayName: string, username: string, password: string): Promise<RegisterResult> => {
        try {
            const res = await fetch('/api/auth/register', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                credentials: 'same-origin',
                body: JSON.stringify({
                    displayName: displayName.trim(),
                    username: username.trim(),
                    password,
                }),
            });

            if (!res.ok) {
                const message = await parseResponseMessage(res, 'Registrierung fehlgeschlagen.');
                return { success: false, message };
            }

            return { success: true };
        } catch {
            return { success: false, message: 'Verbindung zum Server fehlgeschlagen.' };
        }
    }, []);

    const hasRole = useCallback((role: string) => {
        if (!user?.roles?.length) return false;
        return user.roles.includes(role.toUpperCase());
    }, [user]);

    const value = useMemo<AuthContextValue>(() => ({
        user,
        loading,
        isAuthenticated: !!user,
        isAdmin: !!user?.admin || hasRole('ADMIN'),
        login,
        logout,
        register,
        refreshMe,
        verbindungsProblem,
        erneutPruefen,
        hasRole,
    }), [user, loading, hasRole, login, logout, register, refreshMe, verbindungsProblem, erneutPruefen]);

    return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
    const context = useContext(AuthContext);
    if (!context) {
        throw new Error('useAuth must be used within an AuthProvider');
    }
    return context;
}

/**
 * Wie {@link useAuth}, wirft aber nicht ohne {@link AuthProvider}, sondern
 * liefert dann `null`. Für gemeinsame Bausteine (z. B. den KI-Knopf), die
 * auch allein – etwa in Komponententests – funktionieren sollen.
 */
export function useOptionalAuth(): AuthContextValue | null {
    return useContext(AuthContext);
}
