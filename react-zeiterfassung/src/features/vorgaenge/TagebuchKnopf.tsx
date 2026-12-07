import { ChevronRight, MessageCircle } from 'lucide-react'

/** Knopf „Bau Tagebuch“ in der Detailansicht von Projekt und Anfrage; führt zu den Notizen. */
export function TagebuchKnopf({ untertitel, onClick }: { untertitel: string; onClick: () => void }) {
    return (
        <button
            type="button"
            onClick={onClick}
            className="w-full bg-white rounded-2xl p-4 border border-slate-200 flex items-center gap-3 transition-colors hover:border-rose-200 active:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
        >
            <span className="w-10 h-10 flex-shrink-0 bg-slate-100 rounded-lg flex items-center justify-center">
                <MessageCircle aria-hidden="true" className="w-5 h-5 text-slate-600" />
            </span>
            <span className="flex-1 min-w-0 text-left">
                <span className="block font-medium text-slate-900">Bau Tagebuch</span>
                <span className="block text-xs text-slate-500">{untertitel}</span>
            </span>
            <ChevronRight aria-hidden="true" className="w-5 h-5 flex-shrink-0 text-slate-400" />
        </button>
    )
}
