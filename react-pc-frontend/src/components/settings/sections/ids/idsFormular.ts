import { IDS_PROTOKOLLE, type IdsProtokoll, type IdsZugang, type IdsZugangSpeichern } from '../../../ids/api';
import { istErlaubteShopAdresse } from '../../../ids/shopFormular';

export interface IdsFormular {
    /** `true` = vorhandener Zugang wird geändert (Lieferant steht fest). */
    bestehend: boolean;
    lieferantId: number | null;
    lieferantName: string;
    aktiv: boolean;
    protokoll: IdsProtokoll;
    shopUrl: string;
    kundennummer: string;
    benutzername: string;
    passwort: string;
    passwortGesetzt: boolean;
}

export const LEERES_FORMULAR: IdsFormular = {
    bestehend: false,
    lieferantId: null,
    lieferantName: '',
    aktiv: true,
    protokoll: 'IDS_CONNECT_2_5',
    shopUrl: '',
    kundennummer: '',
    benutzername: '',
    passwort: '',
    passwortGesetzt: false,
};

export function formularAus(zugang: IdsZugang): IdsFormular {
    return {
        bestehend: true,
        lieferantId: zugang.lieferantId,
        lieferantName: zugang.lieferantName,
        aktiv: zugang.aktiv,
        protokoll: zugang.protokoll,
        shopUrl: zugang.shopUrl,
        kundennummer: zugang.kundennummer ?? '',
        benutzername: zugang.benutzername ?? '',
        passwort: '',
        passwortGesetzt: zugang.passwortGesetzt,
    };
}

export function protokollText(protokoll: IdsProtokoll): string {
    return IDS_PROTOKOLLE.find((p) => p.wert === protokoll)?.text ?? protokoll;
}

export function formatGeaendert(iso: string | null): string {
    if (!iso) return '–';
    const datum = new Date(iso);
    return Number.isNaN(datum.getTime()) ? '–' : datum.toLocaleString('de-DE', { dateStyle: 'medium', timeStyle: 'short' });
}

/** Was vor dem Speichern noch fehlt, oder `null`. */
export function pruefeFormular(formular: IdsFormular, verschluesselung: boolean): string | null {
    if (formular.lieferantId == null) return 'Wähl zuerst den Lieferanten.';
    const shopUrl = formular.shopUrl.trim();
    if (!shopUrl) return 'Trag die Shop-Adresse ein.';
    // Dieselbe Regel wie beim Öffnen des Shops: https, http nur auf diesem Rechner (Übungs-Shop).
    if (!istErlaubteShopAdresse(shopUrl)) return 'Die Shop-Adresse muss mit https:// beginnen (http:// nur für Tests auf diesem Rechner).';
    if (formular.passwort && !verschluesselung) return 'Das Passwort kann erst gespeichert werden, wenn der Verschlüsselungsschlüssel eingerichtet ist.';
    return null;
}

export function fuerServer(formular: IdsFormular): IdsZugangSpeichern {
    return {
        aktiv: formular.aktiv,
        protokoll: formular.protokoll,
        shopUrl: formular.shopUrl.trim(),
        kundennummer: formular.kundennummer.trim() || null,
        benutzername: formular.benutzername.trim() || null,
        // Leer = bisheriges Passwort bleibt. Sonst UNVERÄNDERT senden, nicht trimmen:
        // Satzzeichen und Leerzeichen am Ende gehören zum Passwort (Würth-Passwörter enden z. B. mit einem Punkt).
        passwort: formular.passwort || null,
    };
}

export const gleichesFormular = (a: IdsFormular, b: IdsFormular) => JSON.stringify(a) === JSON.stringify(b);
