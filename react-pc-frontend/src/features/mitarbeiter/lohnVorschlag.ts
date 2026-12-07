/**
 * Reine Regeln für den KI-Vorschlag beim Ablegen einer Lohnabrechnungs-PDF:
 * Was die KI liest, kommt nur in Felder, die der Nutzer noch nicht selbst geändert hat.
 */
import type { LohnVorschlag } from './lohnabrechnungApi';
import { bruttolohnEntwurf, jahrOptionenNachtrag, monatOptionenNachtrag, type MonatJahr } from './lohnNachtragen';

/** Felder, die ein KI-Vorschlag füllen kann. */
export type VorschlagFeld = 'bruttolohn' | 'seiten' | 'zeitraum';

/** Bruttolohn (deutsches Format) und Seiten aus dem Vorschlag, nur für unberührte Felder. */
export function werteAusVorschlag(v: LohnVorschlag, beruehrt: readonly VorschlagFeld[]): { bruttolohn?: string; seiten?: string } {
    const werte: { bruttolohn?: string; seiten?: string } = {};
    if (v.bruttolohn != null && !beruehrt.includes('bruttolohn')) werte.bruttolohn = bruttolohnEntwurf(v.bruttolohn);
    if (v.seiten && !beruehrt.includes('seiten')) werte.seiten = v.seiten;
    return werte;
}

interface ZeitraumRegeln {
    zeitraumFest?: boolean;
    jahrFest?: boolean;
    /** Das aktuell gewählte (bei `jahrFest` feste) Jahr. */
    jahr: number;
    heute: Date;
    beruehrt: readonly VorschlagFeld[];
}

/**
 * Monat und Jahr laut PDF, wenn sie übernommen werden dürfen: nicht fest, nicht vom Nutzer gewählt,
 * nicht in der Zukunft und in der Jahresauswahl. Bei festem Jahr nur ein Monat desselben Jahres.
 */
export function zeitraumAusVorschlag(v: Pick<LohnVorschlag, 'monat' | 'jahr'>, r: ZeitraumRegeln): MonatJahr | null {
    if (r.zeitraumFest || r.beruehrt.includes('zeitraum') || v.monat == null || v.jahr == null) return null;
    if (r.jahrFest && v.jahr !== r.jahr) return null;
    if (!jahrOptionenNachtrag(r.heute).some(o => o.value === String(v.jahr))) return null;
    const option = monatOptionenNachtrag(v.jahr, r.heute).find(o => o.value === String(v.monat));
    if (!option || option.disabled) return null;
    return { jahr: v.jahr, monat: v.monat };
}
