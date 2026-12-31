package org.example.kalkulationsprogramm.domain;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostUpdate;

/**
 * Entity-Listener an {@link LieferantDokument}: meldet jedes gespeicherte Werkstoffzeugnis, egal über welchen der
 * vielen Schreibwege. So bekommt auch eines seinen Teil, bei dem nichts ausgelesen oder nur die Art umgestellt wurde.
 * Vorbild {@link AnfrageAntwortBeobachter}; ohne Spring bleibt er stumm.
 */
public class ZeugnisDokumentBeobachter {

    private final ApplicationEventPublisher ereignisse;

    public ZeugnisDokumentBeobachter() {
        this(null);
    }

    @Autowired
    public ZeugnisDokumentBeobachter(ApplicationEventPublisher ereignisse) {
        this.ereignisse = ereignisse;
    }

    @PostPersist
    @PostUpdate
    void gespeichert(LieferantDokument dokument) {
        if (ereignisse != null && dokument.getTyp() == LieferantDokumentTyp.WERKSTOFFZEUGNIS) {
            ereignisse.publishEvent(new ZeugnisDokumentGespeichert(dokument.getId()));
        }
    }
}
