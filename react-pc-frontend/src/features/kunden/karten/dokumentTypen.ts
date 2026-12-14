/** Farben und Klartext-Namen der Geschäftsdokument-Arten in der Kundenakte (gleiche Logik wie im ProjektEditor). */
export const DOK_TYP_COLORS: Record<string, string> = {
    ANGEBOT: 'bg-blue-50 text-blue-700 border-blue-200',
    NACHTRAGSANGEBOT: 'bg-slate-100 text-slate-700 border-slate-300',
    AUFTRAGSBESTAETIGUNG: 'bg-purple-50 text-purple-700 border-purple-200',
    RECHNUNG: 'bg-rose-50 text-rose-700 border-rose-200',
    TEILRECHNUNG: 'bg-rose-50 text-rose-600 border-rose-200',
    ABSCHLAGSRECHNUNG: 'bg-orange-50 text-orange-700 border-orange-200',
    SCHLUSSRECHNUNG: 'bg-rose-100 text-rose-800 border-rose-300',
    GUTSCHRIFT: 'bg-green-50 text-green-700 border-green-200',
    STORNO: 'bg-red-50 text-red-700 border-red-200',
    ZAHLUNGSERINNERUNG: 'bg-yellow-50 text-yellow-800 border-yellow-200',
    ERSTE_MAHNUNG: 'bg-amber-100 text-amber-800 border-amber-300',
    ZWEITE_MAHNUNG: 'bg-red-100 text-red-800 border-red-300',
};

export const DOK_TYP_LABELS: Record<string, string> = {
    ANGEBOT: 'Angebot',
    NACHTRAGSANGEBOT: 'Nachtragsangebot',
    AUFTRAGSBESTAETIGUNG: 'Auftragsbestätigung',
    RECHNUNG: 'Rechnung',
    TEILRECHNUNG: 'Teilrechnung',
    ABSCHLAGSRECHNUNG: 'Abschlagsrechnung',
    SCHLUSSRECHNUNG: 'Schlussrechnung',
    GUTSCHRIFT: 'Gutschrift',
    STORNO: 'Storno',
    ZAHLUNGSERINNERUNG: 'Zahlungserinnerung',
    ERSTE_MAHNUNG: '1. Mahnung',
    ZWEITE_MAHNUNG: '2. Mahnung',
};
