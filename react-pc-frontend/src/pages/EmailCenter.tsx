import { EmailNavigationGuard } from '../features/email/EmailNavigationGuard';
import { EmailAnhangVorschau, type AnhangVorschau } from '../features/email/EmailAnhangVorschau';
import { EmailDetailSpalte } from '../features/email/EmailDetailSpalte';
import { EmailEntwurfZeile } from '../features/email/EmailEntwurfZeile';
import { EmailListenZeile } from '../features/email/EmailListenZeile';
import { EmailListeLaedt, EmailListeLeer, EmailListenEnde, EmailSuchFehler, type LeerArt } from '../features/email/EmailListenZustand';
import { EmailSammelLeiste } from '../features/email/EmailSammelLeiste';
import { EmailSuchHinweis, EmailSuchleiste } from '../features/email/EmailSuchleiste';
import { EmailSyncLeiste } from '../features/email/EmailSyncLeiste';
import { EmailZiehVorschau } from '../features/email/EmailZiehVorschau';
import { listenFussText } from '../features/email/listenFuss';
import { MAX_SEITE, stillAktualisiert } from '../features/email/stilleAktualisierung';
import { naechsteNachLoeschen, schonImPapierkorbText } from '../features/email/emailLoeschen';
import { VERSCHIEBE_ZIELE, ablageOrdner, type VerschiebeZiel } from '../features/email/emailOrdner';
import { entwurfsVorgaben } from '../features/email/entwurfsVorgaben';
import type { EinordnungsArt } from '../features/email/spamAktionen';
import { useEmailLoeschen } from '../features/email/useEmailLoeschen';
import { useAbsenderSperren } from '../features/email/useAbsenderSperren';
import { useEmailOrdnerZaehler } from '../features/email/useEmailOrdnerZaehler';
import { useEmailSpalten } from '../features/email/useEmailSpalten';
import { useEmailSuche } from '../features/email/useEmailSuche';
import { useLoeschTaste } from '../features/email/useLoeschTaste';
import { useSpamAktionen } from '../features/email/useSpamAktionen';
import { useVerdachtFilter } from '../features/email/useVerdachtFilter';
import { VerdachtFilterKnopf, VerdachtFilterLeiste } from '../features/email/VerdachtFilter';
import { emailCenterPfad, ohneVerdacht } from '../features/email/spamVerdacht';
import { useAbsenderPostfaecher } from '../features/email/useAbsenderPostfaecher';
import { ermittleEmailZuordnung } from '../features/email/emailZuordnung';
import { EmailFolderSidebar } from '../features/email/EmailFolderSidebar';
import { UngelesenKopfzeile } from '../features/email/UngelesenKopfzeile';
import { AssignModal, type ZuordnungsZiel } from '../features/email/EmailAssignmentDialog';
import { OrdnerHinweis } from '../features/email/OrdnerHinweis';
import { useOptionalAuth } from '../auth/AuthContext';
import { useEmailPaneWidth } from '../features/email/useEmailPaneWidth';
import {
    buildEmailListUrl, buildReplyAddressing, emailListCacheKey, filtereEntwuerfe,
    getDisplayName, groupEmailThreads, hasFurtherRecipients, nutztServerFilterUngelesen,
    type DraftItem, type EmailItem, type EmailThreadRow, type FolderType, type ReadFilter, type ReplyMode,
} from '../features/email/emailCenterModel';
import React, { useState, useEffect, useContext, useCallback, useLayoutEffect, useMemo, useRef } from 'react';
import { useParams, useNavigate, useSearchParams, UNSAFE_DataRouterContext } from 'react-router-dom';
import { Mail } from 'lucide-react';
import {
    DndContext,
    DragOverlay,
    PointerSensor,
    useSensor,
    useSensors,
    type DragStartEvent,
    type DragEndEvent
} from '@dnd-kit/core';
import { cn } from '../lib/utils';
import { extractDisplayName, extractEmailAddress, parseRecipientList } from '../lib/emailAddress';
import { EMAILS_REFRESH_EVENT, refreshNotifications } from '../lib/notificationRefresh';
import { EmailComposeForm } from '../components/EmailComposeForm';
import { useToast } from '../components/ui/toast';
import { parseErrorMessage } from '../components/settings/settingsApi';

// Main EmailCenter Component
const VALID_FOLDERS: FolderType[] = ['inbox', 'sent', 'drafts', 'trash', 'spam', 'newsletter', 'starred', 'projects', 'offers', 'suppliers', 'tax-advisors', 'unassigned'];

/** Gemerkte Mail-Liste je Ordner/Filter (stale-while-revalidate). */
type EmailListCacheEintrag = { emails: EmailItem[]; hasMore: boolean; timestamp: number };

export default function EmailCenter() {
    const hasDataRouter = useContext(UNSAFE_DataRouterContext) !== null;
    const toast = useToast();
    // Eigener Name, um fremde Entwürfe (nur Admins sehen sie) mit „von …“ zu kennzeichnen.
    const eigenerName = useOptionalAuth()?.user?.displayName ?? null;
    const { folder: folderParam, emailId: emailIdParam } = useParams<{ folder?: string; emailId?: string }>();
    const [searchParams, setSearchParams] = useSearchParams();
    const navigate = useNavigate();

    const beforeLeaveComposer = useRef<(() => Promise<boolean>) | null>(null);
    const leavingComposer = useRef(false);
    const registerBeforeLeave = useCallback((save: (() => Promise<boolean>) | null) => {
        beforeLeaveComposer.current = save;
    }, []);
    const persistComposer = useCallback(async () => {
        if (!beforeLeaveComposer.current) return true;
        if (leavingComposer.current) return false;
        leavingComposer.current = true;
        try { return await beforeLeaveComposer.current(); }
        finally { leavingComposer.current = false; }
    }, []);
    const [composerVersion, setComposerVersion] = useState(0);

    // Derive activeFolder from URL param
    const activeFolder: FolderType = VALID_FOLDERS.includes(folderParam as FolderType)
        ? (folderParam as FolderType)
        : 'inbox';

    // Filter „Vielleicht Spam“ (nur Posteingang) steht in der Adresse; Ziel der Glocke.
    const verdacht = useVerdachtFilter(activeFolder);

    // Navigate helper: updates URL (which drives activeFolder)
    const setActiveFolder = useCallback(async (folder: FolderType) => {
        if (!await persistComposer()) return;
        navigate(`/emails/${folder}`, { replace: false });
    }, [navigate, persistComposer]);

    // State
    const [emails, setEmails] = useState<EmailItem[]>([]);

    // Eigene Postfach-Adressen laden (verhindert Antworten an mich selbst)
    const absenderPostfaecher = useAbsenderPostfaecher();
    const ownAddresses = useMemo(
        () => absenderPostfaecher.postfaecher.map(postfach => postfach.emailAdresse),
        [absenderPostfaecher.postfaecher],
    );
    useEffect(() => {
        if (absenderPostfaecher.fehler) toast.error('Eigene Absenderadressen konnten nicht geladen werden.');
    }, [absenderPostfaecher.fehler, toast]);

    const isOwnEmail = useCallback((addr?: string) => {
        if (!addr) return false;
        const clean = extractEmailAddress(addr).toLowerCase();
        if (!clean) return false;
        return ownAddresses.some(own => own.toLowerCase() === clean);
    }, [ownAddresses]);

    const { ref: mailLayoutRef, width: availableWidth } = useEmailPaneWidth();

    // Breiten der Ordnerleiste und Mailliste: ziehbar, einklappbar, im Browser gemerkt.
    const spalten = useEmailSpalten(availableWidth);
    // Serverseitige Suche in beiden Modi; unter 2 Zeichen zeigt die Liste den Ordner.
    const suche = useEmailSuche(activeFolder);
    const { aktiv: sucheAktiv, treffer: suchTreffer, aendereTreffer, mehrLaden: sucheMehrLaden,
        neuLaden: sucheNeuLaden, nachladeFehler: sucheNachladeFehler, hatMehr: sucheHatMehr } = suche;
    const [loading, setLoading] = useState(false);
    // Pagination – seitenweise Nachladen pro Ordner (Infinite Scroll)
    const PAGE_SIZE = 50;
    const [hasMore, setHasMore] = useState(false);
    const [loadingMore, setLoadingMore] = useState(false);
    const [selectedEmail, setSelectedEmail] = useState<EmailItem | null>(null);
    const [selectedIds, setSelectedIds] = useState<Set<number>>(new Set());
    const lastSelectedIdRef = useRef<number | null>(null);
    const selectionVersionRef = useRef(0);
    /**
     * Auswahlstand, zu dem ein Klick eine Mail in die URL geschrieben hat. Der URL-Effekt läuft
     * erst nach dem nächsten Rendern – unter Last kann bis dahin schon ein Strg-Klick die Auswahl
     * erweitert haben. Mit dem hier gemerkten Stand erkennt der Effekt das und überschreibt die
     * Mehrfachauswahl nicht mit der verspäteten Detailantwort.
     */
    const klickAuswahlRef = useRef<{ emailId: number; version: number } | null>(null);

    // Folder cache: stale-while-revalidate – show cached data instantly, refresh in background.
    // Schlüssel über emailListCacheKey: die „Ungelesen"-Liste liegt getrennt von der vollen Liste.
    const folderCacheRef = useRef<Map<string, EmailListCacheEintrag>>(new Map());
    // Laufende Nummer je Ladevorgang: Eine früher gestartete Antwort überschreibt keine später gestartete.
    // `schluessel`: zu welchem Ordner/Filter die gezeigte Liste gehört (beim Wechsel steht kurz noch die alte im State).
    const ladeNrRef = useRef({ gestartet: 0, gezeigt: 0, schluessel: '' });
    // IDs die gerade optimistisch entfernt werden (Spam, Löschen, Blockieren) – verhindert
    // dass der Deep-Link-Effect die Email via API-Fetch zurücksetzt bevor die URL gecleart ist
    const pendingRemovalsRef = useRef<Set<number>>(new Set());

    // Sync URL when selectedEmail changes (deselection clears emailId from URL)
    const prevSelectedRef = useRef<number | null>(null);
    useEffect(() => {
        const currentId = selectedEmail?.id ?? null;
        if (prevSelectedRef.current !== currentId) {
            const previousId = prevSelectedRef.current;
            prevSelectedRef.current = currentId;
            if (currentId === null && emailIdParam && Number(emailIdParam) === previousId) {
                navigate(emailCenterPfad(activeFolder, null, verdacht.aktiv), { replace: true });
            }
        }
    }, [selectedEmail, activeFolder, emailIdParam, navigate, verdacht.aktiv]);

    // Composition State
    const [isComposing, setIsComposing] = useState(false);
    const [replyToEmail, setReplyToEmail] = useState<EmailItem | null>(null);
    /** ID der Email, auf die geantwortet wird (für Thread-Verknüpfung im Backend) */
    const [replyToEmailId, setReplyToEmailId] = useState<number | undefined>(undefined);
    const [replyMode, setReplyMode] = useState<ReplyMode>('reply');

    const [showAssignModal, setShowAssignModal] = useState(false);
    const { zaehler: folderCounts, gesamt: folderTotals, laden: loadStats } = useEmailOrdnerZaehler();
    const [previewAttachment, setPreviewAttachment] = useState<AnhangVorschau | null>(null);
    // Sentinel fuer Infinite Scroll am Ende der Email-Liste
    const loadMoreSentinelRef = useRef<HTMLDivElement | null>(null);
    const [sortOrder, setSortOrder] = useState<'desc' | 'asc'>('desc');
    const [readFilter, setReadFilter] = useState<ReadFilter>('all');
    // „Ungelesen" filtert der Server – sonst fehlten ungelesene Mails, die nicht unter
    // den ersten geladenen 50 stehen. Der Listen-Schlüssel (Ordner + Filter) schützt
    // vor verspäteten Antworten nach einem Ordner- oder Filterwechsel.
    const nurUngelesen = !verdacht.aktiv && nutztServerFilterUngelesen(activeFolder, readFilter);
    const listKey = emailListCacheKey(activeFolder, nurUngelesen, verdacht.aktiv);
    // Neuester Listen-Schlüssel für späte Antworten; schon beim Commit (Layout-Effekt)
    // nachgezogen, damit keine Antwort dazwischen den alten Schlüssel sieht.
    const listKeyRef = useRef(listKey);
    useLayoutEffect(() => { listKeyRef.current = listKey; }, [listKey]);
    // Der stille Abruf liest die Liste hierüber, damit 30-s-Takt und Listener nicht bei jeder Änderung neu starten.
    const emailsRef = useRef(emails);
    useLayoutEffect(() => { emailsRef.current = emails; }, [emails]);
    const [forwardEmail, setForwardEmail] = useState<EmailItem | null>(null);

    // Drafts
    const [drafts, setDrafts] = useState<DraftItem[]>([]);
    const [activeDraftId, setActiveDraftId] = useState<number | undefined>(undefined);
    const [activeDraft, setActiveDraft] = useState<DraftItem | null>(null);

    // Action Handlers
    const handleComposeNew = async () => {
        if (!await persistComposer()) return;
        setComposerVersion(value => value + 1);
        setSelectedEmail(null);
        setReplyToEmail(null);
        setReplyToEmailId(undefined);
        setForwardEmail(null);
        setActiveDraftId(undefined);
        setActiveDraft(null);
        setIsComposing(true);
    };

    const handleReply = async (email: EmailItem, replyId?: number, mode: ReplyMode = 'reply') => {
        if (!await persistComposer()) return;
        setComposerVersion(value => value + 1);
        // List DTO has truncated body/no htmlBody – fetch full email for quote
        let fullEmail = email;
        if (!email.htmlBody) {
            try {
                const res = await fetch(`/api/emails/${email.id}`);
                if (res.ok) fullEmail = await res.json();
            } catch { /* use truncated version as fallback */ }
        }

        if (!buildReplyAddressing(fullEmail, mode, isOwnEmail).to) {
            toast.info('Kein externer Empfänger gefunden – bitte Empfänger manuell eingeben.');
        }

        setReplyToEmail(fullEmail);
        setReplyToEmailId(replyId ?? email.id);
        setReplyMode(mode);
        setForwardEmail(null);
        setActiveDraftId(undefined);
        setActiveDraft(null);
        setIsComposing(true);
    };

    const handleForward = async (email: EmailItem) => {
        if (!await persistComposer()) return;
        setComposerVersion(value => value + 1);
        let fullEmail = email;
        if (!email.htmlBody) {
            try {
                const res = await fetch(`/api/emails/${email.id}`);
                if (res.ok) fullEmail = await res.json();
            } catch { /* use truncated version as fallback */ }
        }
        setReplyToEmail(null);
        setReplyToEmailId(undefined);
        setForwardEmail(fullEmail);
        setActiveDraftId(undefined);
        setActiveDraft(null);
        setIsComposing(true);
    };

    const handleToggleStar = async (emailId: number) => {
        const umschalten = (liste: EmailItem[]) => liste.map(em => em.id === emailId ? { ...em, isStarred: !em.isStarred } : em);
        // Optimistic update
        setEmails(umschalten);
        aendereTreffer(umschalten);
        if (selectedEmail?.id === emailId) {
            setSelectedEmail(prev => prev ? { ...prev, isStarred: !prev.isStarred } : prev);
        }
        try {
            const res = await fetch(`/api/emails/${emailId}/toggle-star`, { method: 'POST' });
            if (!res.ok) throw new Error();
            loadStats();
        } catch {
            // Revert on error
            setEmails(umschalten);
            aendereTreffer(umschalten);
            if (selectedEmail?.id === emailId) {
                setSelectedEmail(prev => prev ? { ...prev, isStarred: !prev.isStarred } : prev);
            }
            toast.error('Stern konnte nicht gesetzt werden');
        }
    };

    // Drafts laden
    // Ergebnisse erst in den Promise-Callbacks übernehmen (auch beim Aufruf aus Effekten).
    const loadDrafts = useCallback(() =>
        fetch('/api/emails/drafts')
            .then(async (res) => {
                if (res.ok) {
                    setDrafts(await res.json());
                }
            })
            .catch((err: unknown) => {
                console.error('Failed to load drafts', err);
            }),
    []);

    // Draft öffnen = Compose-Form mit Draft-Daten
    const handleOpenDraft = async (draft: DraftItem) => {
        if (!await persistComposer()) return;
        setComposerVersion(value => value + 1);
        setSelectedEmail(null);
        setReplyToEmail(null);
        setReplyToEmailId(draft.replyEmailId || undefined);
        setForwardEmail(null);
        setActiveDraftId(draft.id);
        setActiveDraft(draft);
        setIsComposing(true);
    };

    // Draft löschen
    const handleDeleteDraft = async (draftId: number, e?: React.MouseEvent) => {
        if (e) { e.stopPropagation(); e.preventDefault(); }
        try {
            const res = await fetch(`/api/emails/drafts/${draftId}`, { method: 'DELETE' });
            if (!res.ok) {
                toast.error(await parseErrorMessage(res, 'Der Entwurf konnte nicht gelöscht werden.'));
                return;
            }
            setDrafts(prev => prev.filter(d => d.id !== draftId));
            loadStats();
        } catch {
            toast.error('Der Entwurf konnte nicht gelöscht werden.');
        }
    };

    // Load emails based on folder and filter – stale-while-revalidate.
    // Schritt 1 (synchron beim Ordner-/Filterwechsel): gemerkte Liste sofort zeigen.
    // Bewusst synchron im Effekt (wie vor dem Umbau): Die Liste kommt aus dem Zwischenspeicher
    // (Ref, also ein externer Speicher). Die Regel schweigt hier, weil die Funktion ein Ref liest –
    // das gilt auch für die Ladeanzeige ohne Treffer, die nicht aus dem Ref stammt.
    // Liefert den Zwischenspeicher-Eintrag zurück, den Schritt 2 für die Fehlerbehandlung braucht.
    const zeigeGemerkteListe = useCallback((keyAtCallTime: string) => {
        const cached = folderCacheRef.current.get(keyAtCallTime);
        if (cached) {
            setEmails(cached.emails);
            ladeNrRef.current.schluessel = keyAtCallTime;
            setHasMore(cached.hasMore);
            // Only show loading spinner if cache is older than 2 minutes
            const isStale = Date.now() - cached.timestamp > 120_000;
            if (!isStale) {
                // Fresh enough – still revalidate silently
                setLoading(false);
            } else {
                setLoading(true);
            }
        } else {
            setLoading(true);
            setHasMore(false);
        }
        return cached;
    }, []);

    // Schritt 2: frisch vom Server holen – Ergebnisse erst in den Promise-Callbacks übernehmen.
    const ladeEmails = useCallback((keyAtCallTime: string, cached: EmailListCacheEintrag | undefined) => {
        const endpoint = buildEmailListUrl(activeFolder, 0, PAGE_SIZE, nurUngelesen, verdacht.aktiv);
        const nr = ++ladeNrRef.current.gestartet;
        // Ordner/Filter gewechselt oder schon etwas Frischeres gezeigt: alte Antwort verwerfen
        const veraltet = () => listKeyRef.current !== keyAtCallTime || ladeNrRef.current.gezeigt > nr;
        return fetch(endpoint)
            .then(async (res) => {
                let data = res.ok ? await res.json() : null;
                if (veraltet()) return;
                if (res.ok) {
                    if (!Array.isArray(data)) data = [];
                    ladeNrRef.current = { ...ladeNrRef.current, gezeigt: nr, schluessel: keyAtCallTime };

                    const more = data.length >= PAGE_SIZE;
                    setEmails(data);
                    setHasMore(more);
                    folderCacheRef.current.set(keyAtCallTime, { emails: data, hasMore: more, timestamp: Date.now() });
                } else {
                    if (!cached) { setEmails([]); setHasMore(false); }
                }
            })
            .catch((err: unknown) => {
                console.error('Failed to load emails', err);
                if (!cached && !veraltet()) { setEmails([]); setHasMore(false); }
            })
            .finally(() => {
                // Ein verlassener Ordner beendet nicht die Ladeanzeige des neuen.
                if (listKeyRef.current === keyAtCallTime) setLoading(false);
            });
    }, [activeFolder, nurUngelesen, verdacht.aktiv]);

    // Entwürfe-Ordner hat keine Mail-Liste: beim Wechsel dorthin sofort leeren.
    const [vorherigerListKey, setVorherigerListKey] = useState<string | null>(null);
    if (vorherigerListKey !== listKey) {
        setVorherigerListKey(listKey);
        if (activeFolder === 'drafts') {
            setEmails([]);
            setHasMore(false);
            setLoading(false);
        }
    }

    // Naechste Seite asynchron nachladen (Infinite Scroll)
    const loadMoreEmails = useCallback(async () => {
        if (activeFolder === 'drafts') return;
        if (loadingMore || loading || !hasMore) return;

        const keyAtCallTime = listKey;
        const offset = emails.length;
        const endpoint = buildEmailListUrl(activeFolder, offset, PAGE_SIZE, nurUngelesen, verdacht.aktiv);

        setLoadingMore(true);
        try {
            const res = await fetch(endpoint);
            let data = res.ok ? await res.json() : null;
            if (listKeyRef.current !== keyAtCallTime) return;
            if (!res.ok) { setHasMore(false); return; }

            if (!Array.isArray(data)) data = [];

            // Duplikate vermeiden (Race-Condition mit silent-refresh)
            setEmails(prev => {
                const existing = new Set(prev.map(e => e.id));
                const fresh = data.filter((e: EmailItem) => !existing.has(e.id));
                const merged = [...prev, ...fresh];
                const more = data.length >= PAGE_SIZE;
                folderCacheRef.current.set(keyAtCallTime, { emails: merged, hasMore: more, timestamp: Date.now() });
                setHasMore(more);
                return merged;
            });
        } catch (err) {
            console.error('Failed to load more emails', err);
        } finally {
            setLoadingMore(false);
        }
    }, [activeFolder, emails.length, hasMore, listKey, loading, loadingMore, nurUngelesen, verdacht.aktiv]);

    // Silent refresh: holt das sichtbare Stück neu (bisherige Anzahl, mind. PAGE_SIZE, höchstens MAX_SEITE);
    // was darüber hinaus nachgeladen war, bleibt stehen.
    const refreshEmailsSilently = useCallback(async () => {
        try {
            if (activeFolder === 'drafts') {
                await loadDrafts();
                return;
            }
            const keyAtCallTime = listKey;
            const bisher = () => (ladeNrRef.current.schluessel === keyAtCallTime ? emailsRef.current : []);
            const refreshLimit = Math.min(Math.max(bisher().length, PAGE_SIZE), MAX_SEITE);
            const endpoint = buildEmailListUrl(activeFolder, 0, refreshLimit, nurUngelesen, verdacht.aktiv);
            const nr = ++ladeNrRef.current.gestartet;
            const res = await fetch(endpoint);
            if (res.ok) {
                const daten: unknown = await res.json();
                // Ordner/Filter gewechselt oder schon etwas Frischeres gezeigt: alte Antwort verwerfen
                if (listKeyRef.current !== keyAtCallTime || ladeNrRef.current.gezeigt > nr) return;
                const neu = Array.isArray(daten) ? (daten as EmailItem[]) : [];
                const ergebnis = stillAktualisiert(bisher(), neu, refreshLimit);
                ladeNrRef.current = { ...ladeNrRef.current, gezeigt: nr, schluessel: keyAtCallTime };
                setEmails(ergebnis.emails);
                setHasMore(ergebnis.hasMore);
                folderCacheRef.current.set(keyAtCallTime, { ...ergebnis, timestamp: Date.now() });
            }
        } catch (err) {
            console.error('Silent refresh failed', err);
        }
    }, [activeFolder, listKey, loadDrafts, nurUngelesen, verdacht.aktiv]);

    // Steht hinter refreshEmailsSilently/loadDrafts/loadStats, die es aufruft.
    const handleComposeClose = () => {
        setIsComposing(false);
        setReplyToEmail(null);
        setReplyToEmailId(undefined);
        setForwardEmail(null);
        setActiveDraftId(undefined);
        setActiveDraft(null);
        // Refresh drafts and stats so draft count updates
        loadDrafts();
        loadStats();
    };

    const handleComposeSuccess = () => {
        setIsComposing(false);
        setReplyToEmail(null);
        setReplyToEmailId(undefined);
        setForwardEmail(null);
        setActiveDraftId(undefined);
        setActiveDraft(null);
        // Reload in background without resetting scroll/selection
        refreshEmailsSilently();
        loadDrafts();
        loadStats();
    };

    // Load emails + stats when folder changes (single effect, no duplicates)
    // Drafts werden immer geladen, damit das Entwurf-Badge in allen Ordnern sichtbar ist
    useEffect(() => {
        if (activeFolder !== 'drafts') {
            // Stale-while-revalidate: gemerkte Liste (Ref-Zwischenspeicher) sofort zeigen, dann frisch laden.
            const cached = zeigeGemerkteListe(listKey);
            void ladeEmails(listKey, cached);
        }
        void loadStats();
        void loadDrafts();
    }, [zeigeGemerkteListe, ladeEmails, listKey, loadStats, loadDrafts, activeFolder]);

    // Auto-poll for new emails every 30 seconds
    useEffect(() => {
        const interval = setInterval(() => {
            refreshEmailsSilently();
            loadStats();
            loadDrafts();
        }, 30000);
        return () => clearInterval(interval);
    }, [refreshEmailsSilently, loadStats, loadDrafts]);

    // Die Glocke hat ganze E-Mail-Ordner als gelesen markiert: Zwischenspeicher
    // verwerfen, Ordnerzahlen und aktuelle Liste still neu laden.
    useEffect(() => {
        const handleEmailsRefresh = () => {
            folderCacheRef.current.clear();
            loadStats();
            refreshEmailsSilently();
        };
        window.addEventListener(EMAILS_REFRESH_EVENT, handleEmailsRefresh);
        return () => window.removeEventListener(EMAILS_REFRESH_EVENT, handleEmailsRefresh);
    }, [refreshEmailsSilently, loadStats]);

    // Nach „Synchronisieren“: aktuelle Liste (auch Suchtreffer), Ordnerzahlen und Glocke still neu laden.
    const nachSynchronisierung = () => {
        folderCacheRef.current.clear();
        void refreshEmailsSilently();
        void loadStats();
        suche.stillNeuLaden();
        refreshNotifications();
    };

    // Deep-link: auto-open draft from query param ?draft=<id> (e.g. from ProjektEditor)
    useEffect(() => {
        const draftParam = searchParams.get('draft');
        if (!draftParam) return;
        const draftIdToOpen = Number(draftParam);
        if (isNaN(draftIdToOpen)) return;

        // Clear the query param so it doesn't re-trigger
        setSearchParams({}, { replace: true });

        // Load draft and open compose
        (async () => {
            try {
                const res = await fetch('/api/emails/drafts');
                if (!res.ok) return;
                const allDrafts: DraftItem[] = await res.json();
                setDrafts(allDrafts);
                const found = allDrafts.find(d => d.id === draftIdToOpen);
                if (found) {
                    setSelectedEmail(null);
                    setReplyToEmail(null);
                    setReplyToEmailId(found.replyEmailId || undefined);
                    setForwardEmail(null);
                    setActiveDraftId(found.id);
                    setActiveDraft(found);
                    setIsComposing(true);
                }
            } catch { /* ignore */ }
        })();
    // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    // The route identifies the view and the selected message independently.
    // Loading a message must never replace a virtual folder or a search context.
    useEffect(() => {
        if (!emailIdParam) return;
        const emailId = Number(emailIdParam);
        if (!Number.isSafeInteger(emailId) || emailId <= 0 || pendingRemovalsRef.current.has(emailId)) return;
        const controller = new AbortController();
        // Per Klick geöffnet: der Stand des Klicks. Direktlink oder Zurück: der aktuelle Stand.
        const ausKlick = klickAuswahlRef.current?.emailId === emailId ? klickAuswahlRef.current : null;
        klickAuswahlRef.current = null;
        const selectionVersion = ausKlick ? ausKlick.version : selectionVersionRef.current;
        fetch(`/api/emails/${emailId}`, { signal: controller.signal })
            .then(res => { if (res.ok) return res.json(); throw new Error('not found'); })
            .then((email: EmailItem) => {
                if (controller.signal.aborted || pendingRemovalsRef.current.has(emailId)
                    || selectionVersionRef.current !== selectionVersion) return;
                setSelectedEmail(email);
                setSelectedIds(new Set([email.id]));
                if (!email.isRead) {
                    fetch(`/api/emails/${email.id}/mark-read`, { method: 'POST' })
                        .then(res => {
                            if (!res.ok) return;
                            setEmails(prev => prev.map(item => item.id === email.id ? { ...item, isRead: true } : item));
                            aendereTreffer(prev => prev.map(item => item.id === email.id ? { ...item, isRead: true } : item));
                            loadStats();
                            refreshNotifications();
                        })
                        .catch(err => console.error('Failed to mark as read:', err));
                }
            })
            .catch(() => { /* keep an already selected list entry if detail loading fails */ });
        return () => controller.abort();
    }, [emailIdParam, activeFolder, loadStats, aendereTreffer]);

    // Ordnerwechsel ohne offenen Editor und ohne gewählte Mail in der Adresse: Auswahl leeren.
    const [auswahlOrdner, setAuswahlOrdner] = useState(activeFolder);
    if (auswahlOrdner !== activeFolder) {
        setAuswahlOrdner(activeFolder);
        if (!isComposing && !emailIdParam) {
            setSelectedEmail(null);
            setSelectedIds(new Set());
        }
    }
    // Der Anker für die Umschalt-Auswahl ist ein Ref – den setzt der Effekt zurück.
    useEffect(() => {
        if (!isComposing && !emailIdParam) lastSelectedIdRef.current = null;
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [activeFolder]);

    // Steht vor den Handlern, die diese Werte lesen.
    // Eine Zeile pro Verlauf (wie Gmail): Die jüngste geladene Nachricht steht stellvertretend
    // in der Liste; Sortierung und "Ungelesen" richten sich nach dem ganzen Verlauf, damit neue
    // Antworten den Verlauf nach oben holen. Suchtreffer stehen einzeln da (der Nutzer sucht gezielt
    // nach einer bestimmten Nachricht).
    const threadRows = useMemo(() => groupEmailThreads(emails), [emails]);
    const threadRowByEmailId = useMemo(() => {
        const byId = new Map<number, EmailThreadRow>();
        for (const row of threadRows) for (const member of row.members) byId.set(member.id, row);
        return byId;
    }, [threadRows]);

    /** Alle geladenen Nachrichten der Verläufe zu den gewählten Listenzeilen. */
    const expandToThreadMembers = (ids: number[]): number[] => {
        if (sucheAktiv) return ids;
        const expanded = new Set<number>();
        for (const id of ids) {
            const members = threadRowByEmailId.get(id)?.members;
            if (members) members.forEach(member => expanded.add(member.id));
            else expanded.add(id);
        }
        return Array.from(expanded);
    };

    // Gegenstelle pro Verlauf: der externe Kunde/Partner – auch wenn die jüngste Nachricht
    // eine eigene Folgenachricht oder Selbst-Antwort ist.
    const threadCounterparts = useMemo(() => {
        const counterparts = new Map<number, string>();
        for (const row of threadRows) {
            for (const e of row.members) {
                let name: string | undefined;
                if (e.kundeName) {
                    name = e.kundeName;
                } else if (e.lieferantName) {
                    name = e.lieferantName;
                } else if (e.direction === 'IN' && e.fromAddress && !isOwnEmail(e.fromAddress)) {
                    name = extractDisplayName(e.fromAddress);
                } else if (e.direction === 'OUT' && e.recipient && !isOwnEmail(e.recipient)) {
                    const external = parseRecipientList(e.recipient).filter(p => !isOwnEmail(p.email));
                    name = external.length > 0 ? external[0].displayName : extractDisplayName(e.recipient);
                }
                if (name) {
                    counterparts.set(row.email.id, name);
                    break;
                }
            }
        }
        return counterparts;
    }, [threadRows, isOwnEmail]);

    // Suchtreffer kommen fertig sortiert vom Server; Sortierung und Lese-Filter gelten nur für die Ordnerliste.
    const filteredEmails = useMemo(() => {
        if (sucheAktiv) return suchTreffer;
        let rows = threadRows;
        // Gesendet hat kein sinnvolles Lese-Konzept.
        // Ein Verlauf gilt als ungelesen, sobald eine seiner Nachrichten ungelesen ist.
        if (readFilter !== 'all' && activeFolder !== 'sent') {
            rows = rows.filter(row => readFilter === 'unread' ? row.anyUnread : !row.anyUnread);
        }
        return [...rows]
            .sort((a, b) => sortOrder === 'desc' ? b.latestActivity - a.latestActivity : a.latestActivity - b.latestActivity)
            .map(row => row.email);
    }, [threadRows, sucheAktiv, suchTreffer, sortOrder, readFilter, activeFolder]);

    /** Wo eine Mail liegt: bei der Suche in allen Ordnern allein ihr eigener Ordner (unbekannt = `null`). */
    const ordnerDerMail = (email: EmailItem) => ablageOrdner(email, sucheAktiv && suche.modus === 'alle', activeFolder);
    const liegtImPapierkorb = (email: EmailItem) => ordnerDerMail(email) === 'trash';

    // Handlers
    const handleEmailClick = async (e: React.MouseEvent, email: EmailItem) => {
        if (!await persistComposer()) return;
        selectionVersionRef.current += 1;
        if (isComposing) {
            // Entwurf wird automatisch gespeichert – kein Bestätigungsdialog nötig
            setIsComposing(false);
            setReplyToEmail(null);
        }

        if (e.ctrlKey || e.metaKey || e.shiftKey) {
            e.preventDefault();
            window.getSelection()?.removeAllRanges();
        }

        const id = email.id;
        let newSelected = new Set(selectedIds);

        if (e.ctrlKey || e.metaKey) {
            if (newSelected.has(id)) {
                newSelected.delete(id);
                if (newSelected.size === 0) lastSelectedIdRef.current = null;
            } else {
                newSelected.add(id);
                lastSelectedIdRef.current = id;
            }
        } else if (e.shiftKey && lastSelectedIdRef.current) {
            const startId = lastSelectedIdRef.current;
            const currentList = filteredEmails;
            const startIndex = currentList.findIndex(x => x.id === startId);
            const endIndex = currentList.findIndex(x => x.id === id);

            if (startIndex !== -1 && endIndex !== -1) {
                const min = Math.min(startIndex, endIndex);
                const max = Math.max(startIndex, endIndex);
                newSelected = new Set();
                for (let i = min; i <= max; i++) {
                    newSelected.add(currentList[i].id);
                }
            } else {
                newSelected.add(id);
            }
        } else {
            newSelected = new Set([id]);
            lastSelectedIdRef.current = id;
        }

        setSelectedIds(newSelected);

        if (newSelected.has(id)) {
            zeigeEmail(email, newSelected.size === 1);
        } else {
            if (selectedEmail?.id === id) setSelectedEmail(null);
        }
    };

    /** Zeigt eine Mail rechts an, lädt sie vollständig und markiert ihren Verlauf als gelesen. */
    const zeigeEmail = (email: EmailItem, inAdresse: boolean) => {
        const id = email.id;
        setSelectedEmail(email);
        // Update URL to reflect selected email (single-select only)
        if (inAdresse) {
            // Nur wenn sich die URL ändert – sonst läuft der Effekt nicht und der Stand bliebe liegen.
            if (emailIdParam !== String(id)) klickAuswahlRef.current = { emailId: id, version: selectionVersionRef.current };
            navigate(emailCenterPfad(activeFolder, id, verdacht.aktiv), { replace: true });
        }
        // Fetch full email detail (list DTO has truncated body/no htmlBody)
        fetch(`/api/emails/${id}`)
            .then(r => { if (r.ok) return r.json(); throw new Error(); })
            .then((full: EmailItem) => setSelectedEmail(prev => prev?.id === id ? full : prev))
            .catch(() => { /* keep list version as fallback */ });
        // Der ganze Verlauf ist jetzt sichtbar – alle ungelesenen Nachrichten darin als gelesen markieren.
        const unreadIds = sucheAktiv
            ? (email.isRead ? [] : [id])
            : (threadRowByEmailId.get(id)?.members ?? [email]).filter(member => !member.isRead).map(member => member.id);
        if (unreadIds.length > 0) {
            // allSettled: Was auf dem Server gelesen ist, wird auch lokal gelesen – auch wenn
            // einzelne Aufrufe scheitern.
            void Promise.allSettled(unreadIds.map(unreadId => fetch(`/api/emails/${unreadId}/mark-read`, { method: 'POST' })
                .then(res => { if (!res.ok) throw new Error(`HTTP ${res.status}`); return unreadId; })))
                .then(results => {
                    const marked = new Set(results.flatMap(result => result.status === 'fulfilled' ? [result.value] : []));
                    if (marked.size > 0) {
                        setEmails(prev => prev.map(e => marked.has(e.id) ? { ...e, isRead: true } : e));
                        aendereTreffer(prev => prev.map(e => marked.has(e.id) ? { ...e, isRead: true } : e));
                        // Refresh stats + Glocke (entfernt diese E-Mails aus dem Notification-Center)
                        loadStats();
                        refreshNotifications();
                    }
                    if (marked.size < results.length) {
                        console.error('Failed to mark as read:', results.filter(result => result.status === 'rejected'));
                        toast.error('E-Mail konnte nicht als gelesen markiert werden.');
                    }
                });
        }
    };

    /** Nimmt Mails aus Ordnerliste, Suchtreffern und Auswahl; die Detail-Abfrage für sie bleibt gesperrt. */
    const entferneAusListen = (ids: number[]) => {
        const weg = new Set(ids);
        ids.forEach(id => pendingRemovalsRef.current.add(id));
        setEmails(prev => prev.filter(e => !weg.has(e.id)));
        aendereTreffer(prev => prev.filter(e => !weg.has(e.id)));
        setSelectedIds(prev => new Set([...prev].filter(id => !weg.has(id))));
        return weg;
    };

    /** Beim Löschen wie Outlook/Gmail: Die nächste Mail der Liste öffnet sich, sonst bleibt rechts der leere Hinweis. */
    const ausListeNehmen = (ids: number[]) => {
        const betroffen = (selectedEmail !== null && ids.includes(selectedEmail.id)) || [...selectedIds].some(id => ids.includes(id));
        const naechste = betroffen && !isComposing ? naechsteNachLoeschen(filteredEmails, new Set(ids)) : null;
        entferneAusListen(ids);
        if (!betroffen) return;
        if (naechste) {
            selectionVersionRef.current += 1;
            lastSelectedIdRef.current = naechste.id;
            setSelectedIds(new Set([naechste.id]));
            zeigeEmail(naechste, true);
        } else {
            setSelectedEmail(null);
        }
    };

    const { loeschen, wiederherstellen } = useEmailLoeschen({
        ausblenden: ausListeNehmen,
        neuLaden: (ids) => {
            ids.forEach(id => pendingRemovalsRef.current.delete(id));
            folderCacheRef.current.clear();
            void refreshEmailsSilently();
            void loadStats();
            if (sucheAktiv) sucheNeuLaden();
        },
        geaendert: () => {
            folderCacheRef.current.clear();
            void loadStats();
            refreshNotifications();
        },
    });

    /**
     * Legt Listenzeilen samt ihrem Verlauf ohne Rückfrage mit „Rückgängig“ in den Papierkorb. Endgültig
     * gelöscht wird nie: Was schon im Papierkorb liegt, bleibt dort (gemischte Auswahl in allen Ordnern).
     */
    const loescheZeilen = (zeilen: EmailItem[]) => {
        const auswahl = zeilen.filter(zeile => !liegtImPapierkorb(zeile));
        // Entf auf Papierkorb-Zeilen (Suche): sagen, warum nichts passiert.
        if (auswahl.length === 0 && zeilen.length > 0) {
            toast.info(schonImPapierkorbText(zeilen.length));
            return Promise.resolve();
        }
        return loeschen(expandToThreadMembers(auswahl.map(zeile => zeile.id)));
    };

    /** „Wiederherstellen“ im Papierkorb: Zeilen samt Verlauf zurück in ihren Ursprungsordner. */
    const stelleZeilenWiederHer = (zeilen: EmailItem[]) =>
        wiederherstellen(expandToThreadMembers(zeilen.map(zeile => zeile.id)));

    /** Markierte Zeilen bzw. die geöffnete Mail. */
    const ausgewaehlteZeilen = (): EmailItem[] => {
        const markiert = filteredEmails.filter(email => selectedIds.has(email.id));
        if (markiert.length > 0) return markiert;
        return selectedEmail ? [selectedEmail] : [];
    };

    const handleAssign = async (type: ZuordnungsZiel, targetId: number) => {
        // Eine Listenzeile steht für den ganzen Verlauf – er landet beim Projekt/bei der Anfrage/beim Lieferanten.
        // Bewusst anders zugeordnete Mitglieder (z. B. Lieferanten-Rechnung im Kunden-Verlauf) bleiben, wo sie sind.
        const chosenIds = selectedIds.size > 1 ? Array.from(selectedIds) : (selectedEmail ? [selectedEmail.id] : []);
        const chosen = new Set(chosenIds);
        const idsToAssign = expandToThreadMembers(chosenIds).filter(id => {
            if (chosen.has(id)) return true;
            const typ = threadRowByEmailId.get(id)?.members.find(member => member.id === id)?.zuordnungTyp;
            return !typ || typ === 'KEINE';
        });
        if (idsToAssign.length === 0) return;

        for (const emailId of idsToAssign) {
            const url = `/api/emails/${emailId}/assign/${type}/${targetId}`;
            const res = await fetch(url, { method: 'POST' });
            if (!res.ok) throw new Error('Failed to assign');
        }

        const assignedSet = new Set(idsToAssign);
        setEmails(prev => prev.filter(e => !assignedSet.has(e.id)));
        setSelectedIds(new Set());
        setSelectedEmail(null);
        folderCacheRef.current.clear();
        loadStats();
    };

    /** Hebt die Zuordnung der geöffneten Mail auf – sie gilt danach wieder als nicht zugeordnet. */
    const handleUnassign = async () => {
        const email = selectedEmail;
        if (!email) return;
        const res = await fetch(`/api/emails/${email.id}/unassign`, { method: 'POST' });
        if (!res.ok) throw new Error('Zuordnung aufheben fehlgeschlagen');
        const aktualisiert = await res.json().catch(() => null) as Partial<EmailItem> | null;
        const ohneZuordnung: Partial<EmailItem> = {
            zuordnungTyp: 'KEINE',
            projektId: undefined, projektName: undefined, projektAuftragsnummer: undefined,
            anfrageId: undefined, anfrageName: undefined,
            lieferantId: undefined, lieferantName: undefined,
            ...(aktualisiert ?? {}),
        };
        setSelectedEmail(prev => (prev && prev.id === email.id ? { ...prev, ...ohneZuordnung } : prev));
        setEmails(prev => prev.map(e => (e.id === email.id ? { ...e, ...ohneZuordnung } : e)));
        folderCacheRef.current.clear();
        loadStats();
        refreshEmailsSilently();
    };

    // Sperren löscht nichts: Die Mails kommen im Programm in den Spam-Ordner (auf dem Mail-Server nur, wenn der
    // Spam-Abgleich am Postfach an ist); danach Liste und Zähler neu holen.
    const { sperren: sperreAbsender } = useAbsenderSperren({
        fertig: () => {
            folderCacheRef.current.clear();
            void refreshEmailsSilently();
            void loadStats();
            if (sucheAktiv) sucheNeuLaden();
        },
    });

    // Spam- und Newsletter-Knöpfe und „Verschieben nach“: sofort ausblenden, danach Liste, Zähler und Glocke neu.
    const spamAktionen = useSpamAktionen({
        ausblenden: (ids) => {
            entferneAusListen(ids);
            setSelectedIds(new Set());
            setSelectedEmail(null);
        },
        fertig: ({ freigeben, neuLaden }) => {
            freigeben.forEach(id => pendingRemovalsRef.current.delete(id));
            folderCacheRef.current.clear();
            void loadStats();
            refreshNotifications();
            // Nur wenn etwas schiefging oder übergangen wurde: der Server sagt, wo die Mails jetzt liegen.
            if (!neuLaden) return;
            void refreshEmailsSilently();
            if (sucheAktiv) sucheNeuLaden();
        },
        // „Kein Spam“ am Hinweis „Vielleicht Spam“: Die Mail bleibt, nur der Hinweis verschwindet.
        hinweisWeg: (ids) => {
            setEmails(prev => ohneVerdacht(prev, ids));
            aendereTreffer(prev => ohneVerdacht(prev, ids));
            setSelectedEmail(prev => (prev ? ohneVerdacht([prev], ids)[0] : prev));
        },
    });

    /** Einordnungs-Knopf für die übergebenen bzw. die geöffnete Mail. */
    const einordnen = (art: EinordnungsArt, emailIds?: number[]) =>
        spamAktionen.einordnen(art, emailIds ?? (selectedEmail ? [selectedEmail.id] : []));

    /** Listenzeilen zu IDs; die geöffnete Mail zählt auch, wenn sie (Direktlink) nicht in der Liste steht. */
    const zeilenZu = (ids: number[]): EmailItem[] => ids.flatMap(id => {
        const zeile = filteredEmails.find(email => email.id === id) ?? (selectedEmail?.id === id ? selectedEmail : undefined);
        return zeile ? [zeile] : [];
    });

    /**
     * Verschieben per Menü, Mehrfachauswahl oder Ziehen. Mails, die schon im Ziel liegen, bleiben, wo
     * sie sind. Der Papierkorb als Ziel nimmt denselben Weg wie Löschen – mit „Rückgängig“.
     */
    const handleMoveToFolder = async (target: VerschiebeZiel, emailIds?: number[]) => {
        const zeilenIds = emailIds && emailIds.length > 0
            ? emailIds
            : (selectedIds.size > 0 ? Array.from(selectedIds) : (selectedEmail ? [selectedEmail.id] : []));
        const zeilen = zeilenZu(zeilenIds).filter(zeile => ordnerDerMail(zeile) !== target);
        if (zeilen.length === 0) return;
        if (target === 'trash') return loescheZeilen(zeilen);
        await spamAktionen.verschieben(target, expandToThreadMembers(zeilen.map(zeile => zeile.id)));
    };

    // ─────────────────────────────────────────────────────────
    // Drag & Drop – Setup
    // ─────────────────────────────────────────────────────────
    const sensors = useSensors(
        useSensor(PointerSensor, { activationConstraint: { distance: 8 } })
    );
    const [dragActiveEmail, setDragActiveEmail] = useState<EmailItem | null>(null);
    const [dragCount, setDragCount] = useState(0);

    const handleDragStart = (e: DragStartEvent) => {
        const data = e.active.data.current as { emailId?: number } | undefined;
        const id = data?.emailId;
        if (id == null) return;
        const email = filteredEmails.find(x => x.id === id) ?? emails.find(x => x.id === id) ?? null;
        setDragActiveEmail(email);
        const count = selectedIds.has(id) && selectedIds.size > 1 ? selectedIds.size : 1;
        setDragCount(count);
    };

    const handleDragEnd = (e: DragEndEvent) => {
        const startedId = (e.active.data.current as { emailId?: number } | undefined)?.emailId ?? null;
        setDragActiveEmail(null);
        setDragCount(0);

        const over = e.over;
        if (!over) return;
        const targetData = over.data.current as { folderId?: FolderType } | undefined;
        const targetFolder = targetData?.folderId;
        if (!targetFolder) return;
        const ziel = VERSCHIEBE_ZIELE.find(z => z.id === targetFolder);
        if (!ziel) return;
        if (startedId == null) return;

        const ids = (selectedIds.has(startedId) && selectedIds.size > 1)
            ? Array.from(selectedIds)
            : [startedId];
        handleMoveToFolder(ziel.id, ids);
    };

    const handleMarkAllRead = async () => {
        const unreadCount = emails.filter(e => !e.isRead).length;
        if (unreadCount === 0) { toast.info("Alle E-Mails bereits gelesen"); return; }

        // Optimistic: alle lokal auf gelesen setzen
        setEmails(prev => prev.map(e => ({ ...e, isRead: true })));

        try {
            const res = await fetch(`/api/emails/mark-all-read?folder=${encodeURIComponent(activeFolder)}`, { method: 'POST' });
            if (res.ok) {
                const data = await res.json();
                toast.success(`${data.updated} E-Mail${data.updated !== 1 ? 's' : ''} als gelesen markiert`);
                folderCacheRef.current.delete(emailListCacheKey(activeFolder, false));
                folderCacheRef.current.delete(emailListCacheKey(activeFolder, true));
                loadStats();
            } else {
                throw new Error('Fehler');
            }
        } catch {
            toast.error("Fehler beim Markieren als gelesen");
            refreshEmailsSilently();
        }
    };

    // IntersectionObserver: lädt nach, sobald das Listenende in Sicht kommt.
    // Nach einem gescheiterten Nachladen der Suche nur noch per Knopf, sonst liefe es in einer Schleife.
    useEffect(() => {
        const node = loadMoreSentinelRef.current;
        if (!node) return;
        const observer = new IntersectionObserver(
            (entries) => {
                if (!entries[0]?.isIntersecting) return;
                if (!sucheAktiv) loadMoreEmails();
                else if (!sucheNachladeFehler) sucheMehrLaden();
            },
            { rootMargin: '200px 0px' } // Vorlaufzeit, damit's "ganz am Ende" gefuehlt asynchron startet
        );
        observer.observe(node);
        return () => observer.disconnect();
    }, [sucheAktiv, sucheNachladeFehler, sucheMehrLaden, loadMoreEmails, hasMore, sucheHatMehr, emails.length, suchTreffer.length]);

    // Entf/⌫ löschen die geöffnete bzw. markierten Mails – nicht beim Schreiben, in Entwürfen, im Papierkorb oder in Dialogen.
    useLoeschTaste(!isComposing && !previewAttachment && !((activeFolder === 'drafts' || activeFolder === 'trash') && !sucheAktiv),
        () => { void loescheZeilen(ausgewaehlteZeilen()); });

    /** Fett/markiert, solange irgendeine Nachricht des Verlaufs ungelesen ist. */
    const isRowUnread = (email: EmailItem) => sucheAktiv
        ? !email.isRead
        : (threadRowByEmailId.get(email.id)?.anyUnread ?? !email.isRead);

    const filteredDrafts = useMemo(() => {
        return [...filtereEntwuerfe(drafts, suche.begriff)].sort((a, b) => {
            const dateA = a.updatedAt ? new Date(a.updatedAt).getTime() : 0;
            const dateB = b.updatedAt ? new Date(b.updatedAt).getTime() : 0;
            return sortOrder === 'desc' ? dateB - dateA : dateA - dateB;
        });
    }, [drafts, suche.begriff, sortOrder]);

    // Set von E-Mail-IDs, zu denen ein Entwurf existiert (replyEmailId → draftId)
    const draftsByEmailId = useMemo(() => {
        const map = new Map<number, DraftItem>();
        for (const d of drafts) {
            if (d.replyEmailId) map.set(d.replyEmailId, d);
        }
        return map;
    }, [drafts]);

    const isDraftFolderView = activeFolder === 'drafts' && !sucheAktiv;
    const visibleItemCount = isDraftFolderView ? filteredDrafts.length : filteredEmails.length;
    const leerArt: LeerArt = sucheAktiv ? 'suche'
        : isDraftFolderView ? 'entwuerfe'
            : verdacht.aktiv ? 'verdacht' : readFilter === 'unread' && activeFolder !== 'sent' ? 'ungelesen' : 'ordner';

    // Right Pane Content Logic
    const renderRightPane = () => {
        if (isComposing) {
            const vorgaben = entwurfsVorgaben({
                entwurf: activeDraft, antwortAuf: replyToEmail, weiterleiten: forwardEmail, modus: replyMode, eigeneAdresse: isOwnEmail,
            });
            return (
                <EmailComposeForm
                    // Neu mounten, wenn ein anderer Entwurf/eine andere Antwort geöffnet wird –
                    // sonst bleiben Empfänger, Betreff und Zuordnung des vorherigen stehen.
                    key={`${composerVersion}-${activeDraftId ?? replyToEmailId ?? forwardEmail?.id ?? 'neu'}-${replyMode}`}
                    onBeforeLeave={registerBeforeLeave}
                    onClose={handleComposeClose}
                    onSuccess={handleComposeSuccess}
                    initialRecipient={vorgaben.empfaenger}
                    initialCc={vorgaben.cc}
                    initialSubject={vorgaben.betreff}
                    initialBody={vorgaben.text}
                    replyQuote={vorgaben.zitat}
                    draftId={activeDraftId}
                    replyEmailId={replyToEmailId}
                    // Weiterleitungs-Entwurf: fester Absender wie bei der Weiterleitung selbst.
                    weitergeleitetVonEmailId={forwardEmail?.id ?? activeDraft?.weitergeleitetVonEmailId ?? undefined}
                    // Anhänge der Original-Mail zum Mitsenden – nur aus der vollständig geladenen Mail.
                    // Sonst (Entwurf, Listen-Eintrag) lädt das Formular sie selbst.
                    weiterleitungsAnhaenge={forwardEmail?.htmlBody ? forwardEmail.attachments ?? [] : undefined}
                    // Antwort-Postfach nur übergeben, wenn es zur beantworteten Mail gehört;
                    // sonst holt das Formular es selbst (z. B. Antwort auf eine ältere Mail im Verlauf).
                    antwortPostfach={forwardEmail
                        ? forwardEmail.antwortPostfach
                        : replyToEmail && replyToEmail.id === replyToEmailId ? replyToEmail.antwortPostfach : undefined}
                    projektId={activeDraft?.projektId ?? (replyToEmail ?? forwardEmail)?.projektId}
                    anfrageId={activeDraft?.anfrageId ?? (replyToEmail ?? forwardEmail)?.anfrageId}
                    // Im E-Mail-Center ist der Vorgang nicht durch die Seite vorgegeben –
                    // hier darf (und soll) der User Projekt/Anfrage selbst verknüpfen.
                    zuordnungWaehlbar
                />
            );
        }

        // Mehrfachauswahl: Sammelleiste mit denselben Einordnungs-Knöpfen wie der Kopf einer Mail.
        if (selectedIds.size > 1) {
            const bulkIds = Array.from(selectedIds);
            const zeilen = ausgewaehlteZeilen();
            const imPapierkorb = zeilen.filter(liegtImPapierkorb);
            const nochNichtImPapierkorb = zeilen.filter(zeile => !liegtImPapierkorb(zeile));
            // Zugeordnete Mails (Projekt, Anfrage, Lieferant, Steuerberater) kommen nie in den Spam.
            const spamFaehigeIds = zeilen.filter(zeile => !ermittleEmailZuordnung(zeile)).map(zeile => zeile.id);
            return (
                <EmailSammelLeiste
                    anzahl={selectedIds.size}
                    ordner={activeFolder}
                    wiederherstellbar={imPapierkorb.length}
                    loeschbar={nochNichtImPapierkorb.length}
                    spamFaehig={spamFaehigeIds.length}
                    onZuordnen={() => setShowAssignModal(true)}
                    onWiederherstellen={() => { void stelleZeilenWiederHer(imPapierkorb); }}
                    onVerschieben={(ziel) => { void handleMoveToFolder(ziel, bulkIds); }}
                    onEinordnen={(art) => { void einordnen(art, art === 'spam' ? spamFaehigeIds : bulkIds); }}
                    onSperren={() => { void sperreAbsender(zeilen); }}
                    onLoeschen={() => { void loescheZeilen(nochNichtImPapierkorb); }}
                    onAuswahlAufheben={() => { setSelectedIds(new Set()); setSelectedEmail(null); lastSelectedIdRef.current = null; }}
                />
            );
        }

        if (selectedEmail) {
            return (
                <EmailDetailSpalte
                    email={selectedEmail}
                    ordner={ordnerDerMail(selectedEmail)}
                    kopf={{
                        onReply: () => handleReply(selectedEmail),
                        onReplyAll: hasFurtherRecipients(selectedEmail, isOwnEmail)
                            ? () => handleReply(selectedEmail, undefined, 'replyAll') : undefined,
                        onForward: () => handleForward(selectedEmail),
                        onAssign: () => setShowAssignModal(true),
                        onStar: () => handleToggleStar(selectedEmail.id),
                        onDelete: () => loescheZeilen([selectedEmail]),
                        onRestore: () => stelleZeilenWiederHer([selectedEmail]),
                        onMove: (target) => handleMoveToFolder(target, [selectedEmail.id]),
                        onEinordnen: (art) => einordnen(art),
                        onBlock: () => sperreAbsender([selectedEmail]),
                    }}
                    entwuerfe={drafts}
                    istEigeneAdresse={isOwnEmail}
                    onAntworten={(email, antwortAufId, modus) => { void handleReply(email, antwortAufId, modus); }}
                    onEntwurfOeffnen={(entwurf) => { void handleOpenDraft(entwurf); }}
                    onEntwurfLoeschen={handleDeleteDraft}
                    onVorschau={(url, type, name) => setPreviewAttachment({ url, type, name })}
                />
            );
        }

        return (
            <div className="flex-1 flex flex-col items-center justify-center text-slate-400 gap-3">
                <div className="w-20 h-20 rounded-2xl bg-slate-100 flex items-center justify-center">
                    <Mail className="w-10 h-10 text-slate-300" />
                </div>
                <div className="text-center">
                    <p className="text-base font-medium text-slate-500">Keine E-Mail ausgewählt</p>
                    <p className="text-sm text-slate-500 mt-1">Wähle eine E-Mail aus der Liste.</p>
                </div>
            </div>
        );
    };

    const ungeleseneAnzahl = emails.filter(e => !e.isRead).length;

    return (
        <>
        {hasDataRouter && <EmailNavigationGuard active={isComposing} persist={persistComposer} />}
        <DndContext sensors={sensors} onDragStart={handleDragStart} onDragEnd={handleDragEnd}>
        <div ref={mailLayoutRef} className="flex h-full min-h-0 w-full min-w-0 bg-slate-100 overflow-hidden">
            <EmailFolderSidebar
                width={spalten.ordnerBreite}
                collapsed={spalten.eingeklappt}
                resizing={spalten.ziehtOrdner}
                activeFolder={activeFolder}
                counts={folderCounts}
                dragActive={dragActiveEmail !== null}
                onToggle={spalten.ordnerUmschalten}
                onCompose={handleComposeNew}
                onSelect={setActiveFolder}
            />

            {/* Splitter 1: Sidebar Resizer */}
            {!spalten.eingeklappt && (
                <div
                    onPointerDown={spalten.ordnerZiehen}
                    className={cn(
                        "w-1 hover:w-1.5 bg-slate-200/80 hover:bg-rose-400 active:bg-rose-600 cursor-col-resize transition-all select-none relative shrink-0 z-20 group",
                        spalten.ziehtOrdner && "bg-rose-500 w-1.5"
                    )}
                    title="Ordnerspalte verschieben"
                >
                    <div className="absolute inset-y-0 -left-1.5 -right-1.5 cursor-col-resize" />
                </div>
            )}

            {/* Middle List - Email List */}
            <div
                style={{ width: spalten.listenBreite }}
                className="bg-white border-r border-slate-200 flex flex-col shrink-0 min-w-[280px]"
            >
                <EmailSyncLeiste onSynchronisiert={nachSynchronisierung} />
                {/* Besonderheiten des Ordners: nichts wird gelöscht (Spam, Newsletter, Papierkorb), eigene Entwürfe, „Nicht zugeordnet“ */}
                {!(sucheAktiv && suche.modus === 'alle') && <OrdnerHinweis ordner={activeFolder} />}
                {verdacht.aktiv && !sucheAktiv && <VerdachtFilterLeiste onAus={() => verdacht.setzen(false)} />}
                {/* Ordner-Header mit "Alle gelesen"-Button */}
                {!sucheAktiv && activeFolder !== 'sent' && ungeleseneAnzahl > 0 && (
                    <UngelesenKopfzeile
                        anzahl={ungeleseneAnzahl}
                        onAlleGelesen={handleMarkAllRead}
                    />
                )}
                <EmailSuchleiste begriff={suche.begriff} onBegriff={suche.setBegriff} modus={suche.modus} onModus={suche.setModus}
                    sucheAktiv={sucheAktiv} sortierung={sortOrder} onSortierung={setSortOrder}
                    leseFilter={readFilter} onLeseFilter={setReadFilter} zeigeLeseFilter={activeFolder !== 'sent' && !isDraftFolderView && !verdacht.aktiv}
                    filterZusatz={activeFolder === 'inbox' && <VerdachtFilterKnopf onAn={() => { setReadFilter('all'); verdacht.setzen(true); }} />} />
                <EmailSuchHinweis modus={suche.modus} begriff={suche.begriff} aktiv={sucheAktiv} laedt={suche.laedt}
                    fehler={suche.fehler} anzahl={suchTreffer.length} hatMehr={sucheHatMehr}
                    serverSuche={!(activeFolder === 'drafts' && suche.modus === 'ordner')} />

                {/* List */}
                <div className="flex-1 overflow-y-auto">
                    {(sucheAktiv ? suche.laedt : loading) ? (
                        <EmailListeLaedt />
                    ) : sucheAktiv && suche.fehler ? (
                        <EmailSuchFehler onErneut={sucheNeuLaden} />
                    ) : visibleItemCount === 0 ? (
                        <EmailListeLeer art={leerArt} begriff={suche.begriff} modus={suche.modus} onAlleOrdner={() => suche.setModus('alle')} />
                    ) : (
                        <div className="divide-y divide-slate-100">
                            {isDraftFolderView ? filteredDrafts.map(draft => (
                                <EmailEntwurfZeile key={draft.id} entwurf={draft} eigenerName={eigenerName}
                                    onOeffnen={handleOpenDraft} onLoeschen={handleDeleteDraft} />
                            )) : filteredEmails.map(email => (
                                <EmailListenZeile key={email.id} email={email}
                                    name={threadCounterparts.get(email.id) || getDisplayName(email, isOwnEmail)}
                                    ausgewaehlt={selectedIds.has(email.id)} ungelesen={isRowUnread(email)}
                                    zeigeOrdner={sucheAktiv && suche.modus === 'alle'} imPapierkorb={liegtImPapierkorb(email)}
                                    ziehbar={activeFolder !== 'sent'} entwurf={draftsByEmailId.get(email.id)}
                                    onOeffnen={handleEmailClick} onStern={(zeile) => handleToggleStar(zeile.id)}
                                    onLoeschen={(zeile) => { void loescheZeilen([zeile]); }} onEntwurf={handleOpenDraft} />
                            ))}
                            {/* Listenende: lädt beim Hinscrollen nach oder per Knopf */}
                            {!isDraftFolderView && (
                                <EmailListenEnde ref={loadMoreSentinelRef}
                                    laedtMehr={sucheAktiv ? suche.laedtMehr : loadingMore}
                                    hatMehr={sucheAktiv ? sucheHatMehr : hasMore}
                                    onMehr={sucheAktiv ? sucheMehrLaden : () => { void loadMoreEmails(); }} />
                            )}
                        </div>
                    )}
                </div>

                {/* Footer Status */}
                <div className="px-4 py-2.5 border-t border-slate-200 text-xs text-slate-500 flex items-center justify-between gap-2">
                    <span>{listenFussText({
                        sichtbar: visibleItemCount,
                        // Bei „Ungelesen“ und bei Suchtreffern wäre die Gesamtzahl des Ordners irreführend.
                        gesamt: sucheAktiv || nurUngelesen || verdacht.aktiv ? null : (folderTotals[activeFolder] ?? null),
                        art: sucheAktiv ? 'treffer' : isDraftFolderView ? 'entwuerfe' : 'mails',
                    })}</span>
                    <div className="flex items-center gap-2">
                        {!isDraftFolderView && selectedIds.size > 0 && (
                            <span className="text-rose-600 font-medium">{selectedIds.size} ausgewählt</span>
                        )}
                    </div>
                </div>
            </div>

            {/* Splitter 2: List Resizer */}
            <div
                onPointerDown={spalten.listeZiehen}
                className={cn(
                    "w-1 hover:w-1.5 bg-slate-200/80 hover:bg-rose-400 active:bg-rose-600 cursor-col-resize transition-all select-none relative shrink-0 z-20 group",
                    spalten.ziehtListe && "bg-rose-500 w-1.5"
                )}
                title="Listenbreite verschieben"
            >
                <div className="absolute inset-y-0 -left-1.5 -right-1.5 cursor-col-resize" />
            </div>

            {/* Right Pane - Preview/Compose */}
            <div role="region" aria-label="E-Mail lesen und schreiben" className="flex-1 bg-slate-50 flex flex-col min-h-0 min-w-0 overflow-hidden">
                {renderRightPane()}
            </div>

            {/* Assignment Modal */}
            <AssignModal
                isOpen={showAssignModal}
                onClose={() => setShowAssignModal(false)}
                onAssign={handleAssign}
                emailSubject={selectedEmail?.subject || ''}
                emailId={selectedEmail?.id}
                // Aufheben nur für die eine geöffnete Mail – nicht bei Mehrfachauswahl.
                aktuelleZuordnung={selectedIds.size > 1 || !selectedEmail ? null : ermittleEmailZuordnung(selectedEmail)?.label ?? null}
                onUnassign={handleUnassign}
            />

            {/* Anhang-Vorschau: Bilder als Galerie, PDFs in der Dokumentvorschau */}
            <EmailAnhangVorschau email={selectedEmail} vorschau={previewAttachment} onSchliessen={() => setPreviewAttachment(null)} />
        </div>
        <DragOverlay dropAnimation={null}>
            {dragActiveEmail ? <EmailZiehVorschau email={dragActiveEmail} anzahl={dragCount} /> : null}
        </DragOverlay>
        </DndContext>
        </>
    );
}
