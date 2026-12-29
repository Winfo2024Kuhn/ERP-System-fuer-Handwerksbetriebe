import { useCallback, useEffect, useRef, useState } from 'react'
import { X, Search, Building2, ChevronRight, Loader2, RefreshCw } from 'lucide-react'

interface Lieferant {
    id: number
    firmenname: string
}

// Mobile-Endpoint `/api/zeiterfassung/lieferanten` liefert eine flache Liste
// mit `firmenname` (bereits via Map gemappt aus `lieferantenname`).
interface LieferantApiItem {
    id: number
    firmenname: string
}

interface SupplierSelectionModalProps {
    isOpen: boolean
    onClose: () => void
    onSelect: (lieferant: Lieferant | null) => void
}

const DEBOUNCE_MS = 250
const INITIAL_LIMIT = 50

export function SupplierSelectionModal({ isOpen, onClose, onSelect }: SupplierSelectionModalProps) {
    const [searchTerm, setSearchTerm] = useState('')
    const [results, setResults] = useState<Lieferant[]>([])
    const [loading, setLoading] = useState(false)
    const [fehler, setFehler] = useState<string | null>(null)
    const abortRef = useRef<AbortController | null>(null)

    // Beim echten Unmount laufende Requests abbrechen.
    useEffect(() => () => abortRef.current?.abort(), [])

    const loadLieferanten = useCallback((query: string) => {
        abortRef.current?.abort()
        const ctrl = new AbortController()
        abortRef.current = ctrl
        setLoading(true)
        setFehler(null)
        // Mobile-spezifischer Endpoint, gleicher wie `OfflineService.searchLieferanten`.
        const q = query.trim()
        const url = q
            ? `/api/zeiterfassung/lieferanten?search=${encodeURIComponent(q)}`
            : `/api/zeiterfassung/lieferanten?limit=${INITIAL_LIMIT}`
        fetch(url, { signal: ctrl.signal })
            .then(res => {
                if (!res.ok) throw new Error('Lieferanten nicht geladen')
                return res.json() as Promise<LieferantApiItem[]>
            })
            .then(data => {
                if (ctrl.signal.aborted) return
                const list = (Array.isArray(data) ? data : [])
                    .filter(l => l && l.firmenname)
                    .map(l => ({ id: l.id, firmenname: l.firmenname }))
                list.sort((a, b) => a.firmenname.localeCompare(b.firmenname, 'de'))
                setResults(list)
            })
            .catch(err => {
                if (err?.name === 'AbortError') return
                setResults([])
                setFehler('Lieferanten konnten nicht geladen werden.')
            })
            .finally(() => {
                if (!ctrl.signal.aborted) setLoading(false)
            })
    }, [])

    useEffect(() => {
        if (!isOpen) return
        // Leere Query (Initial-Load) sofort, jede Eingabe debounced.
        const delay = searchTerm ? DEBOUNCE_MS : 0
        const handle = setTimeout(() => loadLieferanten(searchTerm), delay)
        return () => clearTimeout(handle)
    }, [searchTerm, isOpen, loadLieferanten])

    const resetAndClose = () => {
        abortRef.current?.abort()
        setSearchTerm('')
        setResults([])
        setLoading(false)
        onClose()
    }
    const pick = (l: Lieferant | null) => {
        abortRef.current?.abort()
        setSearchTerm('')
        setResults([])
        setLoading(false)
        onSelect(l)
    }

    if (!isOpen) return null

    const showInitialLoading = loading && results.length === 0
    const showEmpty = !loading && !fehler && results.length === 0

    return (
        <div role="dialog" aria-modal="true" aria-label="Lieferant auswählen" className="fixed inset-0 bg-slate-50 z-[60] flex flex-col motion-safe:animate-in motion-safe:slide-in-from-bottom motion-safe:duration-200">
            {/* Header */}
            <div className="bg-white border-b border-slate-200 px-4 py-4 safe-area-top flex items-center gap-3 shadow-sm z-10">
                <button
                    onClick={resetAndClose}
                    className="flex h-12 w-12 items-center justify-center hover:bg-slate-100 rounded-full transition-colors"
                    aria-label="Schließen"
                >
                    <X aria-hidden="true" className="w-6 h-6 text-slate-600" />
                </button>
                <div className="flex-1">
                    <h2 className="text-lg font-bold text-slate-900">Lieferant auswählen</h2>
                    <p className="text-sm text-slate-500">Von wem kommt das Dokument?</p>
                </div>
            </div>

            {/* Content */}
            <div className="flex-1 flex flex-col overflow-hidden">
                {/* Search */}
                <div className="p-4 bg-white border-b border-slate-100">
                    <div className="relative">
                        <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-5 h-5 text-slate-400" />
                        <input
                            type="text"
                            value={searchTerm}
                            onChange={(e) => setSearchTerm(e.target.value)}
                            placeholder="Lieferant suchen…"
                            autoFocus
                            className="w-full pl-10 pr-10 py-3 bg-slate-50 border border-slate-200 rounded-xl text-slate-900 placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-rose-500 focus:border-rose-500"
                        />
                        {loading && (
                            <Loader2 className="absolute right-3 top-1/2 -translate-y-1/2 w-5 h-5 text-rose-500 motion-safe:animate-spin" />
                        )}
                    </div>
                </div>

                {/* List */}
                <div className="flex-1 overflow-y-auto p-4 space-y-2">
                    {/* "No Supplier" Option */}
                    <button
                        onClick={() => pick(null)}
                        className="w-full bg-slate-100 border border-slate-200 rounded-xl p-4 flex items-center justify-between hover:bg-slate-200 transition-colors text-left mb-4"
                    >
                        <span className="font-medium text-slate-600">Kein Lieferant</span>
                        <ChevronRight className="w-5 h-5 text-slate-400" />
                    </button>

                    {showInitialLoading && (
                        <div className="text-center py-12 text-slate-600">
                            <Loader2 className="w-8 h-8 mx-auto mb-2 motion-safe:animate-spin opacity-50" />
                            <p>Lieferanten werden geladen…</p>
                        </div>
                    )}

                    {fehler && (
                        <div role="alert" className="text-center py-8 text-slate-700">
                            <p>{fehler}</p>
                            <button
                                type="button"
                                onClick={() => loadLieferanten(searchTerm)}
                                className="mt-3 inline-flex min-h-12 items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 font-semibold text-slate-900 active:bg-slate-100"
                            >
                                <RefreshCw aria-hidden="true" className="h-4 w-4" />
                                Neu laden
                            </button>
                        </div>
                    )}

                    {showEmpty && (
                        <div className="text-center py-12 text-slate-600">
                            {searchTerm.trim() ? 'Keine Lieferanten gefunden' : 'Keine Lieferanten verfügbar'}
                        </div>
                    )}

                    {results.map(lieferant => (
                        <button
                            key={lieferant.id}
                            onClick={() => pick(lieferant)}
                            className="w-full bg-white border border-slate-200 rounded-xl p-4 flex items-center justify-between hover:border-rose-200 hover:shadow-sm active:bg-rose-50 transition-colors text-left group"
                        >
                            <div className="flex items-center gap-3">
                                <div className="w-10 h-10 bg-rose-50 rounded-lg flex items-center justify-center group-hover:bg-rose-100 transition-colors">
                                    <Building2 className="w-5 h-5 text-rose-600" />
                                </div>
                                <span className="font-medium text-slate-900">{lieferant.firmenname}</span>
                            </div>
                            <ChevronRight className="w-5 h-5 text-slate-400 group-hover:text-rose-400" />
                        </button>
                    ))}
                </div>
            </div>
        </div>
    )
}
