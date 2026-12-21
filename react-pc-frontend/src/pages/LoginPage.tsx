import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { KeyRound, LogIn, UserPlus, RefreshCw, ShieldAlert } from 'lucide-react';
import { Card } from '../components/ui/card';
import { Label } from '../components/ui/label';
import { Input } from '../components/ui/input';
import { Button } from '../components/ui/button';
import { useToast } from '../components/ui/toast';
import { useAuth } from '../auth/AuthContext';
import { sichererZielpfad } from '../auth/sichererZielpfad';
import { cn } from '../lib/utils';

type Mode = 'login' | 'register';

export default function LoginPage() {
    const toast = useToast();
    const navigate = useNavigate();
    const location = useLocation();
    const [suchParameter] = useSearchParams();
    const { login, register, isAuthenticated, user, loading } = useAuth();

    const [mode, setMode] = useState<Mode>('login');

    const [username, setUsername] = useState('');
    const [password, setPassword] = useState('');
    const [submitting, setSubmitting] = useState(false);

    const [registerName, setRegisterName] = useState('');
    const [registerUsername, setRegisterUsername] = useState('');
    const [registerPassword, setRegisterPassword] = useState('');
    /**
     * „Konto anlegen“ geht nur, solange es noch keinen Benutzer mit Anmeldung gibt
     * (erster Admin). Bis die Antwort da ist – oder wenn sie ausbleibt –, nur „Anmelden“.
     */
    const [kontoAnlegenMoeglich, setKontoAnlegenMoeglich] = useState(false);

    useEffect(() => {
        let abgebrochen = false;
        fetch('/api/auth/bootstrap-status')
            .then(res => (res.ok ? res.json() : null))
            .then((daten: { hasLoginUsers?: unknown } | null) => {
                if (!abgebrochen) setKontoAnlegenMoeglich(daten?.hasLoginUsers === false);
            })
            .catch(() => { /* Ohne Antwort bleibt es beim Anmelden. */ });
        return () => { abgebrochen = true; };
    }, []);

    /**
     * Wohin es nach dem Anmelden geht: Ziel aus der App (`state.from`, RouteGuards),
     * sonst aus der Adresse (`?weiter=`, setzt der Server bei Lesezeichen), sonst Projekte.
     * Beides nur über `sichererZielpfad`, damit kein Link auf fremde Seiten führt.
     */
    const ziel =
        sichererZielpfad((location.state as { from?: unknown } | null)?.from)
        ?? sichererZielpfad(suchParameter.get('weiter'))
        ?? '/projekte';

    // Einziger Sprung nach dem Anmelden (auch wenn man schon angemeldet ist).
    useEffect(() => {
        if (!loading && isAuthenticated) {
            if (user?.admin && user.requiresInitialSetup) {
                navigate('/onboarding', { replace: true });
            } else {
                navigate(ziel, { replace: true });
            }
        }
    }, [isAuthenticated, loading, navigate, user, ziel]);

    const handleLogin = async (event: FormEvent) => {
        event.preventDefault();
        setSubmitting(true);

        const result = await login(username, password);
        setSubmitting(false);

        if (!result.success) {
            toast.error(result.message || 'Login fehlgeschlagen.');
        }
        // Bei Erfolg springt der Effekt oben, sobald die Anmeldung bestätigt ist.
    };

    const handleRegister = async (event: FormEvent) => {
        event.preventDefault();

        if (registerPassword.length < 8) {
            toast.error('Passwort muss mindestens 8 Zeichen haben.');
            return;
        }

        setSubmitting(true);
        const result = await register(registerName, registerUsername, registerPassword);
        setSubmitting(false);

        if (!result.success) {
            toast.error(result.message || 'Registrierung fehlgeschlagen.');
            return;
        }

        toast.success('Benutzer gespeichert. Bitte jetzt anmelden.');
        setKontoAnlegenMoeglich(false);
        setMode('login');
        setUsername(registerUsername.trim());
        setPassword('');
        setRegisterName('');
        setRegisterUsername('');
        setRegisterPassword('');
    };

    const sessionExpired =
        (location.state as { sessionExpired?: boolean } | null)?.sessionExpired === true;

    return (
        <div className="min-h-screen bg-slate-50 flex items-center justify-center p-4">
            <div className="w-full max-w-md space-y-4">
                <div className="text-center">
                    <p className="text-sm font-semibold text-rose-600 uppercase tracking-wide">ERP Handwerk</p>
                    <h1 className="text-3xl font-bold text-slate-900">ANMELDUNG</h1>
                    <p className="text-slate-500 mt-1">Melde dich mit deinem Benutzer an.</p>
                </div>

                {sessionExpired && (
                    <div className="flex items-start gap-3 px-4 py-3 rounded-xl border border-amber-200 bg-amber-50 text-amber-800">
                        <ShieldAlert className="w-5 h-5 mt-0.5 shrink-0 text-amber-500" />
                        <p className="text-sm font-medium">
                            Deine Sitzung ist abgelaufen. Bitte melde dich neu an.
                        </p>
                    </div>
                )}

                <Card className="p-6 border-rose-100 shadow-lg">
                    {kontoAnlegenMoeglich && (
                    <div className="flex gap-1 bg-slate-100 p-1 rounded-lg mb-5">
                        <button
                            type="button"
                            onClick={() => setMode('login')}
                            className={cn(
                                'flex-1 px-3 py-2 rounded-md text-sm font-medium transition',
                                mode === 'login' ? 'bg-white text-rose-700 shadow-sm' : 'text-slate-600 hover:text-slate-900'
                            )}
                        >
                            <LogIn className="w-4 h-4 inline-block mr-2" />
                            Login
                        </button>
                        <button
                            type="button"
                            onClick={() => setMode('register')}
                            className={cn(
                                'flex-1 px-3 py-2 rounded-md text-sm font-medium transition',
                                mode === 'register' ? 'bg-white text-rose-700 shadow-sm' : 'text-slate-600 hover:text-slate-900'
                            )}
                        >
                            <UserPlus className="w-4 h-4 inline-block mr-2" />
                            Neues Konto
                        </button>
                    </div>
                    )}

                    {mode === 'login' || !kontoAnlegenMoeglich ? (
                        <form className="space-y-4" onSubmit={handleLogin}>
                            <div>
                                <Label>Benutzername</Label>
                                <Input
                                    value={username}
                                    onChange={(e) => setUsername(e.target.value)}
                                    placeholder="z.B. max.mustermann"
                                    autoComplete="username"
                                />
                            </div>
                            <div>
                                <Label>Passwort</Label>
                                <Input
                                    type="password"
                                    value={password}
                                    onChange={(e) => setPassword(e.target.value)}
                                    autoComplete="current-password"
                                />
                            </div>
                            <Button
                                type="submit"
                                className="w-full bg-rose-600 text-white hover:bg-rose-700"
                                disabled={submitting || !username.trim() || !password}
                            >
                                {submitting ? <RefreshCw className="w-4 h-4 mr-2 animate-spin" /> : <KeyRound className="w-4 h-4 mr-2" />}
                                Anmelden
                            </Button>
                        </form>
                    ) : (
                        <form className="space-y-4" onSubmit={handleRegister}>
                            <div>
                                <Label>Anzeigename</Label>
                                <Input
                                    value={registerName}
                                    onChange={(e) => setRegisterName(e.target.value)}
                                    placeholder="z.B. Max Mustermann"
                                />
                            </div>
                            <div>
                                <Label>Benutzername</Label>
                                <Input
                                    value={registerUsername}
                                    onChange={(e) => setRegisterUsername(e.target.value)}
                                    placeholder="z.B. max.mustermann"
                                    autoComplete="username"
                                />
                            </div>
                            <div>
                                <Label>Passwort (mind. 8 Zeichen)</Label>
                                <Input
                                    type="password"
                                    value={registerPassword}
                                    onChange={(e) => setRegisterPassword(e.target.value)}
                                    autoComplete="new-password"
                                />
                            </div>
                            <Button
                                type="submit"
                                className="w-full bg-rose-600 text-white hover:bg-rose-700"
                                disabled={
                                    submitting
                                    || !registerName.trim()
                                    || !registerUsername.trim()
                                    || registerPassword.length < 8
                                }
                            >
                                {submitting ? <RefreshCw className="w-4 h-4 mr-2 animate-spin" /> : <UserPlus className="w-4 h-4 mr-2" />}
                                Konto erstellen
                            </Button>
                        </form>
                    )}
                </Card>
            </div>
        </div>
    );
}
