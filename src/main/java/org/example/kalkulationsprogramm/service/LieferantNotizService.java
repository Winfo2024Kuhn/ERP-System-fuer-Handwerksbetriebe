package org.example.kalkulationsprogramm.service;

import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantNotiz;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantNotizDto;
import org.example.kalkulationsprogramm.repository.LieferantNotizRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * Notizen zu einem Lieferanten: suchen, anlegen, löschen. Ob der Lieferant existiert,
 * prüft der Controller vorher.
 */
@Service
@RequiredArgsConstructor
public class LieferantNotizService {

    private final LieferantNotizRepository notizRepository;

    /** Notizen des Lieferanten, neueste zuerst; mit Suchtext nur die passenden. */
    public List<LieferantNotizDto> liste(Long lieferantId, String suchtext) {
        List<LieferantNotiz> notizen = StringUtils.hasText(suchtext)
                ? notizRepository.findByLieferantIdAndTextContainingIgnoreCaseOrderByErstelltAmDesc(lieferantId,
                        suchtext)
                : notizRepository.findByLieferantIdOrderByErstelltAmDesc(lieferantId);
        return notizen.stream().map(LieferantNotizService::zuDto).toList();
    }

    /** Legt eine Notiz mit dem bereinigten Text an; der Text darf nicht leer sein. */
    @Transactional
    public LieferantNotizDto anlegen(Lieferanten lieferant, String text) {
        LieferantNotiz notiz = new LieferantNotiz();
        notiz.setLieferant(lieferant);
        notiz.setText(text.trim());
        return zuDto(notizRepository.save(notiz));
    }

    /**
     * Löscht die Notiz.
     *
     * @return {@code false}, wenn sie fehlt oder zu einem anderen Lieferanten gehört
     */
    @Transactional
    public boolean loesche(Long lieferantId, Long notizId) {
        LieferantNotiz notiz = notizRepository.findById(notizId).orElse(null);
        if (notiz == null || !notiz.getLieferant().getId().equals(lieferantId)) {
            return false;
        }
        notizRepository.delete(notiz);
        return true;
    }

    private static LieferantNotizDto zuDto(LieferantNotiz notiz) {
        LieferantNotizDto dto = new LieferantNotizDto();
        dto.setId(notiz.getId());
        dto.setText(notiz.getText());
        dto.setErstelltAm(notiz.getErstelltAm());
        return dto;
    }
}
