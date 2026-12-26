import { useCallback, useEffect, useState } from 'react';
import {
    Pencil,
    Plus,
    RefreshCw,
    Save,
    Trash2,
    User,
    X
} from 'lucide-react';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { Label } from '../components/ui/label';
import { Select } from '../components/ui/select-custom';
import { HintergrundInfo, InfoAbschnitt, InfoButton } from '../components/ui/info-button';
import { PageLayout } from '../components/layout/PageLayout';
import { cn } from '../lib/utils';
import { useToast } from '../components/ui/toast';
import { useConfirm } from '../components/ui/confirm-dialog';
import { formatPostfach, type PostfachDto } from '../features/email/postfach';
import { leseFehlermeldung } from '../lib/apiFehler';

/** Mindestlänge wie im Backend (FrontendUserController). */
const PASSWORT_MINDESTLAENGE = 8;

interface FrontendUser {
    id: number;
    displayName: string;
    username: string | null;
    shortCode: string | null;
    roles: string[];
    active: boolean;
    mitarbeiter: { id: number; vorname: string; nachname: string } | null;
    emailAbsender: { id: number; emailAdresse: string; anzeigename: string | null } | null;
}

interface Mitarbeiter {
    id: number;
    vorname: string;
    nachname: string;
}

// ==================== User List Component ====================
interface UserListProps {
    users: FrontendUser[];
    selectedId: number | null;
    onSelect: (id: number) => void;
    onDelete: (id: number) => void;
}

const UserList: React.FC<UserListProps> = ({
    users,
    selectedId,
    onSelect,
    onDelete,
}) => {
    if (!users.length) {
        return (
            <Card className="p-8 text-center text-slate-500 border-dashed">
                <User className="w-10 h-10 mx-auto mb-2 text-rose-200" />
                Keine Benutzer vorhanden
            </Card>
        );
    }

    return (
        <div className="space-y-2">
            {users.map((user) => {
                const isSelected = selectedId === user.id;
                return (
                    <div
                        key={user.id}
                        className={cn(
                            'group flex items-center justify-between gap-2 rounded-lg border px-3 py-2 cursor-pointer transition',
                            'border-slate-200 bg-white hover:border-rose-200 hover:shadow-sm',
                            isSelected ? 'border-rose-500 bg-rose-50 shadow-sm' : ''
                        )}
                        onClick={() => onSelect(user.id)}
                    >
                        <div className="flex items-center gap-3 min-w-0">
                            <div className="w-8 h-8 rounded-full bg-rose-100 flex items-center justify-center flex-shrink-0">
                                <span className="text-sm font-bold text-rose-600">
                                    {user.shortCode || user.displayName.charAt(0).toUpperCase()}
                                </span>
                            </div>
                            <div className="min-w-0">
                                <p className="text-sm font-semibold text-slate-900 truncate">
                                    {user.displayName}
                                </p>
                                <div className="flex items-center gap-2 text-xs text-slate-500">
                                    <span>{user.username || 'kein Login'}</span>
                                    <span className={cn(
                                        'px-1.5 py-0.5 rounded border',
                                        user.roles?.includes('ADMIN')
                                            ? 'bg-rose-50 text-rose-700 border-rose-200'
                                            : 'bg-slate-100 text-slate-700 border-slate-200'
                                    )}>
                                        {user.roles?.includes('ADMIN') ? 'Admin' : 'User'}
                                    </span>
                                    {!user.active && (
                                        <span className="px-1.5 py-0.5 rounded border bg-amber-50 text-amber-700 border-amber-200">
                                            Inaktiv
                                        </span>
                                    )}
                                </div>
                            </div>
                        </div>
                        <button
                            onClick={(e) => {
                                e.stopPropagation();
                                onDelete(user.id);
                            }}
                            className="p-1 rounded text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors opacity-0 group-hover:opacity-100"
                            title="Benutzer löschen"
                        >
                            <Trash2 className="w-3.5 h-3.5" />
                        </button>
                    </div>
                );
            })}
        </div>
    );
};

// ==================== Main Component ====================
export default function BenutzerEditor() {
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [users, setUsers] = useState<FrontendUser[]>([]);
    const [mitarbeiterList, setMitarbeiterList] = useState<Mitarbeiter[]>([]);
    const [postfaecher, setPostfaecher] = useState<PostfachDto[]>([]);
    const [selectedUserId, setSelectedUserId] = useState<number | null>(null);
    const [loading, setLoading] = useState(true);
    const [saving, setSaving] = useState(false);

    // Form State
    const [formData, setFormData] = useState({
        id: null as number | null,
        displayName: '',
        username: '',
        password: '',
        role: 'USER' as 'ADMIN' | 'USER',
        active: true,
        shortCode: '',
        mitarbeiterId: null as number | null,
        emailAbsenderId: null as number | null,
    });

    const selectedUser = users.find(u => u.id === selectedUserId) || null;

    // Load data – Ergebnisse erst in den Promise-Callbacks übernehmen, nicht synchron im Effekt.
    const ladeDaten = useCallback(() =>
        Promise.all([
            fetch('/api/frontend-users'),
            fetch('/api/mitarbeiter'),
            fetch('/api/postfaecher'),
        ])
            .then(async ([usersRes, mitarbeiterRes, postfaecherRes]) => {
                if (usersRes.ok) {
                    const data = await usersRes.json();
                    setUsers(Array.isArray(data) ? data : []);
                }
                if (mitarbeiterRes.ok) {
                    const data = await mitarbeiterRes.json();
                    setMitarbeiterList(Array.isArray(data) ? data : []);
                }
                if (postfaecherRes.ok) {
                    const data = await postfaecherRes.json();
                    setPostfaecher(Array.isArray(data) ? data : []);
                } else {
                    toast.error('Postfächer konnten nicht geladen werden.');
                }
            })
            .catch((err: unknown) => {
                console.error('Fehler beim Laden:', err);
                toast.error('Benutzer konnten nicht geladen werden.');
            })
            .finally(() => {
                setLoading(false);
            }),
    [toast]);

    /** Neu laden (Knopf, nach dem Speichern/Löschen) – mit Ladehinweis. */
    const loadData = useCallback(() => {
        setLoading(true);
        return ladeDaten();
    }, [ladeDaten]);

    useEffect(() => {
        void ladeDaten();
    }, [ladeDaten]);

    // Sync form with selected user (andere Auswahl oder neu geladene Daten)
    const [vorherSelectedUser, setVorherSelectedUser] = useState(selectedUser);
    if (vorherSelectedUser !== selectedUser) {
        setVorherSelectedUser(selectedUser);
        if (selectedUser) {
            setFormData({
                id: selectedUser.id,
                displayName: selectedUser.displayName,
                username: selectedUser.username || '',
                password: '',
                role: selectedUser.roles?.includes('ADMIN') ? 'ADMIN' : 'USER',
                active: selectedUser.active !== false,
                shortCode: selectedUser.shortCode || '',
                mitarbeiterId: selectedUser.mitarbeiter?.id || null,
                emailAbsenderId: selectedUser.emailAbsender?.id || null,
            });
        }
    }

    // Reset form for new user
    const handleNewUser = () => {
        setSelectedUserId(null);
        setFormData({
            id: null,
            displayName: '',
            username: '',
            password: '',
            role: 'USER',
            active: true,
            shortCode: '',
            mitarbeiterId: null,
            emailAbsenderId: null,
        });
    };

    // Neue Benutzer brauchen ein Passwort; beim Ändern gilt die Mindestlänge, sobald etwas eingetragen ist.
    const passwortFehler = (!formData.id || formData.password.length > 0) && formData.password.length < PASSWORT_MINDESTLAENGE
        ? `Das Passwort muss mindestens ${PASSWORT_MINDESTLAENGE} Zeichen lang sein.`
        : null;
    const speichernGesperrtGrund = !formData.displayName.trim() || !formData.username.trim()
        ? 'Bitte Anzeigename und Benutzername eintragen.'
        : passwortFehler;

    // Save user
    const handleSave = async () => {
        if (!formData.displayName.trim() || !formData.username.trim()) return;
        if (passwortFehler) {
            toast.error(passwortFehler);
            return;
        }
        setSaving(true);
        try {
            const res = await fetch('/api/frontend-users', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    id: formData.id,
                    displayName: formData.displayName.trim(),
                    username: formData.username.trim(),
                    password: formData.password || null,
                    roles: [formData.role],
                    active: formData.active,
                    shortCode: formData.shortCode.trim() || null,
                    mitarbeiterId: formData.mitarbeiterId,
                    emailAbsenderId: formData.emailAbsenderId,
                }),
            });
            if (res.ok) {
                toast.success(formData.id ? 'Benutzer gespeichert.' : 'Benutzer gespeichert.');
                await loadData();
                setFormData(prev => ({ ...prev, password: '' }));
                if (!formData.id) {
                    // Reset form after creating new user
                    handleNewUser();
                }
            } else {
                // Das Backend nennt den Grund, z. B. „Benutzername ist bereits vergeben.“
                toast.error(await leseFehlermeldung(res, 'Benutzer konnte nicht gespeichert werden.'));
            }
        } catch {
            toast.error('Benutzer konnte nicht gespeichert werden. Bitte die Verbindung prüfen.');
        } finally {
            setSaving(false);
        }
    };

    // Delete user
    const handleDelete = async (id: number) => {
        if (!await confirmDialog({ title: 'Benutzer löschen', message: 'Benutzer wirklich löschen?', variant: 'danger', confirmLabel: 'Löschen' })) return;

        try {
            const res = await fetch(`/api/frontend-users/${id}`, {
                method: 'DELETE',
            });
            if (res.ok) {
                toast.success('Benutzer gelöscht.');
                await loadData();
                handleNewUser();
            } else {
                toast.error(await leseFehlermeldung(res, 'Benutzer konnte nicht gelöscht werden.'));
            }
        } catch {
            toast.error('Benutzer konnte nicht gelöscht werden. Bitte die Verbindung prüfen.');
        }
    };

    return (
        <PageLayout
            ribbonCategory="Systemeinstellungen"
            title="Benutzerverwaltung"
            subtitle="Benutzerprofile für die Anmeldung verwalten."
            actions={
                <Button variant="outline" size="sm" onClick={loadData} disabled={loading}>
                    <RefreshCw className={cn("w-4 h-4 mr-2", loading && "animate-spin")} />
                    Neu laden
                </Button>
            }
        >
            {/* 2-Column Grid */}
            <div className="grid grid-cols-1 lg:grid-cols-[1fr_2fr] gap-6">
                {/* Column 1: User List */}
                <Card className="p-6 border-rose-100 shadow-lg">
                    <div className="flex items-center justify-between mb-4">
                        <div>
                            <p className="text-xs uppercase tracking-wide text-slate-500">Benutzer</p>
                            <h4 className="text-lg font-semibold text-slate-900">Profile</h4>
                        </div>
                        <Button
                            size="sm"
                            onClick={handleNewUser}
                            className="bg-rose-600 text-white border border-rose-600 hover:bg-rose-700"
                        >
                            <Plus className="w-4 h-4" />
                        </Button>
                    </div>

                    {loading ? (
                        <div className="text-slate-500 text-sm py-6">Wird geladen...</div>
                    ) : (
                        <UserList
                            users={users}
                            selectedId={selectedUserId}
                            onSelect={setSelectedUserId}
                            onDelete={handleDelete}
                        />
                    )}
                </Card>

                {/* Column 2: Edit Form */}
                <Card className="p-6 border-rose-100 shadow-lg">
                    <div className="flex items-center justify-between mb-6">
                        <div>
                            <p className="text-xs uppercase tracking-wide text-slate-500">
                                {formData.id ? 'Bearbeiten' : 'Neuanlage'}
                            </p>
                            <h3 className="text-xl font-semibold text-slate-900">
                                {formData.id ? 'Benutzer bearbeiten' : 'Neuer Benutzer'}
                            </h3>
                        </div>
                        {formData.id && (
                            <span className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-rose-50 text-rose-700 border border-rose-100 text-sm">
                                <Pencil className="w-3 h-3" />
                                Bearbeitung
                            </span>
                        )}
                    </div>

                    <div className="space-y-4">
                        {/* Display Name */}
                        <div className="space-y-2">
                            <Label htmlFor="displayName">Anzeigename *</Label>
                            <Input
                                id="displayName"
                                value={formData.displayName}
                                onChange={(e) => setFormData(prev => ({ ...prev, displayName: e.target.value }))}
                                placeholder="z.B. Max Mustermann"
                            />
                        </div>

                        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                            <div className="space-y-2">
                                <Label htmlFor="username">Benutzername *</Label>
                                <Input
                                    id="username"
                                    value={formData.username}
                                    onChange={(e) => setFormData(prev => ({ ...prev, username: e.target.value }))}
                                    placeholder="z.B. max.mustermann"
                                />
                            </div>

                            <div className="space-y-2">
                                <Label htmlFor="password">
                                    Passwort {formData.id ? '(optional ändern)' : '*'}
                                </Label>
                                <Input
                                    id="password"
                                    type="password"
                                    value={formData.password}
                                    onChange={(e) => setFormData(prev => ({ ...prev, password: e.target.value }))}
                                    placeholder={formData.id ? 'leer lassen = unverändert' : 'mindestens 8 Zeichen'}
                                    aria-invalid={formData.password.length > 0 && !!passwortFehler}
                                    aria-describedby="password-hinweis"
                                />
                                <p id="password-hinweis" className={cn('text-xs', formData.password.length > 0 && passwortFehler ? 'text-red-600' : 'text-slate-500')}>
                                    {formData.password.length > 0 && passwortFehler
                                        ? passwortFehler
                                        : `Mindestens ${PASSWORT_MINDESTLAENGE} Zeichen.`}
                                </p>
                            </div>
                        </div>

                        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                            <div className="space-y-2">
                                <Label>Rolle *</Label>
                                <Select
                                    value={formData.role}
                                    onChange={(value) => setFormData(prev => ({
                                        ...prev,
                                        role: value === 'ADMIN' ? 'ADMIN' : 'USER'
                                    }))}
                                    options={[
                                        { value: 'USER', label: 'User' },
                                        { value: 'ADMIN', label: 'Admin' },
                                    ]}
                                />
                            </div>

                            <div className="space-y-2">
                                <Label>Kontostatus</Label>
                                <div className="h-10 px-3 rounded-md border border-slate-200 flex items-center">
                                    <label className="flex items-center gap-2 text-sm text-slate-700">
                                        <input
                                            type="checkbox"
                                            checked={formData.active}
                                            onChange={(e) => setFormData(prev => ({ ...prev, active: e.target.checked }))}
                                            className="rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                                        />
                                        Aktiv
                                    </label>
                                </div>
                            </div>
                        </div>

                        {/* Short Code */}
                        <div className="space-y-2">
                            <Label htmlFor="shortCode">Kürzel (optional)</Label>
                            <Input
                                id="shortCode"
                                value={formData.shortCode}
                                onChange={(e) => setFormData(prev => ({ ...prev, shortCode: e.target.value }))}
                                placeholder="z.B. MM"
                                maxLength={10}
                            />
                            <p className="text-xs text-slate-500">
                                Wird als Initialen im Avatar angezeigt.
                            </p>
                        </div>

                        {/* Mitarbeiter Zuordnung */}
                        <div className="space-y-2">
                            <div className="flex items-center gap-1.5">
                                <Label htmlFor="mitarbeiter">Mitarbeiter zuordnen</Label>
                                <MitarbeiterZuordnungInfo />
                            </div>
                            <Select
                                value={formData.mitarbeiterId?.toString() || ''}
                                onChange={(value) => setFormData(prev => ({
                                    ...prev,
                                    mitarbeiterId: value ? Number(value) : null
                                }))}
                                options={[
                                    { value: '', label: 'Kein Mitarbeiter' },
                                    ...mitarbeiterList.map((m) => ({ value: m.id.toString(), label: `${m.vorname} ${m.nachname}` }))
                                ]}
                                placeholder="Mitarbeiter wählen"
                            />
                            <p className="text-xs text-slate-500">
                                Nötig für Arbeitszeiten, Zeitkonto-Korrekturen und Notizen – und damit Uploads mit diesem Namen protokolliert werden.
                            </p>
                            <div className="flex items-center gap-1.5 text-xs text-slate-600">
                                <p>Name und Kontakt der E-Mail-Signatur kommen auch von hier.</p>
                                <HintergrundInfo titel="E-Mail-Signatur"
                                    hintergrund="Sobald ein Mitarbeiter zugewiesen und der Firmenstandard gespeichert ist, erstellt das Programm die E-Mail-Signatur für diesen Benutzer."
                                    wirkung="Sie steht unter jeder neuen E-Mail, die er schreibt. Ohne Mitarbeiter steht dort nur der Anzeigename." />
                            </div>
                        </div>

                        {/* Eigenes Postfach */}
                        <div className="space-y-2">
                            <Label htmlFor="eigenes-postfach">Eigenes Postfach</Label>
                            <Select
                                id="eigenes-postfach"
                                value={formData.emailAbsenderId?.toString() || ''}
                                onChange={(value) => setFormData(prev => ({
                                    ...prev,
                                    emailAbsenderId: value ? Number(value) : null
                                }))}
                                options={[
                                    { value: '', label: 'Kein eigenes Postfach (Hauptpostfach)' },
                                    ...postfaecher.map((p) => ({
                                        value: p.id.toString(),
                                        label: p.aktiv ? formatPostfach(p) : `${formatPostfach(p)} (ausgeschaltet)`,
                                    }))
                                ]}
                                placeholder="Postfach wählen"
                                aria-label="Eigenes Postfach"
                            />
                            <p className="text-xs text-slate-500">
                                Bei neuen E-Mails dieses Benutzers steht dieses Postfach bei „Senden von“ vorne.
                                Postfächer richtest du unter <strong>Einstellungen → E-Mail</strong> ein.
                            </p>
                        </div>

                        {/* Info Box */}
                        <div className="rounded-2xl border border-dashed border-slate-300 p-4 bg-slate-50">
                            <h4 className="text-sm font-semibold text-slate-900 mb-2">Hinweis</h4>
                            <p className="text-sm text-slate-600 leading-relaxed">
                                Benutzerprofile steuern Login, Rollen und die Personalisierung von E-Mails/Dokumenten.
                                Über die Mitarbeiter-Zuordnung steht im Protokoll, wer Dokumente hochgeladen, Notizen
                                geschrieben und Arbeitszeiten oder Zeitkonto-Korrekturen erfasst oder geändert hat.
                            </p>
                        </div>

                        {/* Actions */}
                        <div className="flex gap-3 pt-4">
                            <Button
                                className="bg-rose-600 text-white border border-rose-600 hover:bg-rose-700"
                                size="sm"
                                onClick={handleSave}
                                disabled={!!speichernGesperrtGrund || saving}
                                title={speichernGesperrtGrund ?? undefined}
                            >
                                <Save className="w-4 h-4" />
                                {saving ? 'Speichert...' : 'Speichern'}
                            </Button>
                            <Button
                                variant="outline"
                                size="sm"
                                onClick={handleNewUser}
                            >
                                <X className="w-4 h-4" /> Abbrechen
                            </Button>
                        </div>
                    </div>
                </Card>
            </div>
        </PageLayout>
    );
}

/** Info-Knopf neben „Mitarbeiter zuordnen“. */
function MitarbeiterZuordnungInfo() {
    return (
        <InfoButton titel="Mitarbeiter zuordnen">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Erfasst, ändert oder löscht dieser Benutzer Arbeitszeiten im Kalender oder legt er
                    Zeitkonto-Korrekturen an bzw. storniert sie, schreibt das ERP den zugeordneten Mitarbeiter als
                    Bearbeiter ins Protokoll für die Steuerprüfung. Bei Notizen und hochgeladenen Dokumenten steht
                    dieser Name als Verfasser bzw. Hochlader.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Ohne Zuordnung kann dieser Benutzer keine Arbeitszeiten erfassen, ändern oder löschen, keine
                    Zeitkonto-Korrekturen anlegen oder stornieren und keine Notizen schreiben, bearbeiten oder löschen – das
                    ERP lehnt das mit einem Hinweis ab, statt jemand anderen einzutragen. Hochladen geht weiter, dann
                    aber ohne Namen. Urlaub und Krankheit, Login, Rollen und alle übrigen Funktionen bleiben
                    unverändert.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
