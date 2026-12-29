import { apiJson } from '../../../lib/apiFehler';
import { ladeDateiHerunter } from '../../../lib/dateiDownload';
import type { DateiStaende } from './dateiStaende';

const pfad = (dateiname: string) => `/api/datei-staende/${encodeURIComponent(dateiname)}`;

export const ladeStaende = (dateiname: string): Promise<DateiStaende> =>
    apiJson(pfad(dateiname), undefined, 'Die früheren Stände konnten nicht geladen werden.');

export const schalteStaende = (dateiname: string, aktiv: boolean): Promise<DateiStaende> =>
    apiJson(pfad(dateiname), {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ aktiv }),
    }, aktiv ? 'Die Stände konnten nicht eingeschaltet werden.' : 'Die Stände konnten nicht gelöscht werden.');

export const stelleStandWiederHer = (dateiname: string, standId: number): Promise<DateiStaende> =>
    apiJson(`${pfad(dateiname)}/${standId}/wiederherstellen`, { method: 'POST' }, 'Der Stand konnte nicht wiederhergestellt werden.');

export const ladeStandHerunter = (dateiname: string, standId: number, ersatzName: string): Promise<void> =>
    ladeDateiHerunter(`${pfad(dateiname)}/${standId}/download`, ersatzName, 'Der Stand konnte nicht heruntergeladen werden.');
