/** Klassen für die großen Knöpfe der Handy-App. Ein Hauptknopf je Seite, alles andere als Zweitknopf. */
export const HAUPTKNOPF = 'flex min-h-14 w-full items-center justify-center gap-2 rounded-xl bg-rose-600 px-4 text-lg font-bold text-white active:bg-rose-700 disabled:bg-slate-200 disabled:text-slate-500 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2'
const UMRANDET = 'flex min-h-12 w-full items-center justify-center gap-2 rounded-xl border bg-white px-4 font-semibold disabled:opacity-60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500'
export const ZWEITKNOPF = `${UMRANDET} border-slate-300 text-slate-900 active:bg-slate-100`
/** Löschen und Entfernen. Eine zweite Schriftfarbe hinter `ZWEITKNOPF` würde nicht greifen. */
export const GEFAHRKNOPF = `${UMRANDET} border-red-300 text-red-700 active:bg-red-100`
