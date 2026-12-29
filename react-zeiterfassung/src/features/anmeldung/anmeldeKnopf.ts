const BASIS = 'flex w-full items-center justify-center gap-2 rounded-lg px-3 py-2 font-semibold transition-colors '
    + 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2 '
    + 'disabled:cursor-not-allowed disabled:opacity-50'

/** Die eine Hauptaktion der Anmeldeseite. */
export const KNOPF_GEFUELLT = `${BASIS} min-h-13 bg-rose-600 text-white hover:bg-rose-700 active:bg-rose-800`

/** Dieselbe Aktion, solange gerade eine andere die Hauptaktion ist. */
export const KNOPF_UMRISS = `${BASIS} min-h-13 border border-rose-300 bg-white text-rose-700 hover:bg-rose-50 active:bg-rose-100`

/** Zusätzlicher Weg neben der Hauptaktion. */
export const KNOPF_NEUTRAL = `${BASIS} min-h-11 border border-slate-300 bg-white text-sm text-slate-700 hover:bg-slate-50 active:bg-slate-100`
