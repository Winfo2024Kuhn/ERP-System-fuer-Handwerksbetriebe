import type { BuchungsArt } from '../kasseApi';

/** Bargeld, das ohne Bon wandert: zwischen Kasse, Bank und der eigenen Tasche. */
export type BewegungsArt = Extract<BuchungsArt, 'VON_BANK_GEHOLT' | 'ZUR_BANK_GEBRACHT' | 'EIGENES_GELD_EINGELEGT' | 'GELD_PRIVAT_ENTNOMMEN'>;

export const BEWEGUNGEN: Record<BewegungsArt, { titel: string; untertitel: string; vorzeichen: 1 | -1 }> = {
    VON_BANK_GEHOLT: { titel: 'Geld von der Bank geholt', untertitel: 'Du hast Bargeld abgehoben und in die Kasse gelegt.', vorzeichen: 1 },
    ZUR_BANK_GEBRACHT: { titel: 'Geld zur Bank gebracht', untertitel: 'Du hast Bargeld aus der Kasse auf das Konto eingezahlt.', vorzeichen: -1 },
    EIGENES_GELD_EINGELEGT: { titel: 'Eigenes Geld eingelegt', untertitel: 'Du hast privates Geld in die Kasse gelegt.', vorzeichen: 1 },
    GELD_PRIVAT_ENTNOMMEN: { titel: 'Geld privat entnommen', untertitel: 'Du hast Bargeld für dich privat aus der Kasse genommen.', vorzeichen: -1 },
};
