package org.example.kalkulationsprogramm.dto.dateistaende;

/** Dokument in einer Liste, das zeigt, ob es frühere Stände haben kann und ob sie aufgehoben werden. */
public interface DokumentMitStaenden {

    String getGespeicherterDateiname();

    void setStaendeMoeglich(boolean moeglich);

    void setStaendeAktiv(boolean aktiv);
}
