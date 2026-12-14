import React from 'react';

/** Leer-Zustand eines Reiters in der Kundenakte (z. B. „Keine Projekte vorhanden.“). */
export const KartenLeerzustand: React.FC<{ icon: React.ReactNode; text: string }> = ({ icon, text }) => (
    <div className="text-center py-12 text-slate-500">
        <div className="w-12 h-12 mx-auto mb-3 text-slate-300 flex items-center justify-center">{icon}</div>
        <p className="text-sm">{text}</p>
    </div>
);
