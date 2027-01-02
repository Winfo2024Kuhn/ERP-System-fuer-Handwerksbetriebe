import { render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import type { OffenerPosten } from '../../../types';
import { ZahlungAnzeige } from './ZahlungAnzeige';

const bezahlt: OffenerPosten = {
    id: 9, rechnungsnummer: 'RE-2027-002', rechnungsbetrag: 1190, offenerBetrag: 1190, bezahlt: true, mahnung: false,
    bezahltAm: '2027-01-11', gezahltBrutto: 1166.2, abzugBrutto: 23.8, abzugArt: 'SKONTO',
};

it('nennt Datum, gezahlten Betrag und Skonto', () => {
    render(<ZahlungAnzeige rechnung={bezahlt} />);
    expect(screen.getByText('bezahlt am 11.01.2027')).toBeVisible();
    expect(screen.getByText(/gezahlt: 1\.166,20\s€/)).toBeVisible();
    expect(screen.getByText(/Skonto −23,80\s€/)).toBeVisible();
});

it('nennt einen erlassenen Rest Nachlass', () => {
    render(<ZahlungAnzeige rechnung={{ ...bezahlt, abzugArt: 'NACHLASS' }} />);
    expect(screen.getByText(/Nachlass −23,80\s€/)).toBeVisible();
});

it('sagt „Datum unbekannt“ bei alten Haken und lässt den vollen Betrag weg', () => {
    render(<ZahlungAnzeige rechnung={{ ...bezahlt, bezahltAm: null, gezahltBrutto: null, abzugBrutto: null, abzugArt: null }} />);
    expect(screen.getByText('Datum unbekannt')).toBeVisible();
    expect(screen.queryByText(/gezahlt/)).not.toBeInTheDocument();
});

it('behauptet nach voller Gutschrift keine Zahlung', () => {
    render(<ZahlungAnzeige rechnung={{ ...bezahlt, bezahltAm: null, gezahltBrutto: null, abzugBrutto: null, abzugArt: null, offenerBetrag: 0, gutgeschrieben: 1190 }} />);
    expect(screen.getByText('durch Gutschrift erledigt')).toBeVisible();
});
