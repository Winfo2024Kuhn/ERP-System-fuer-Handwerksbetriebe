package org.example.kalkulationsprogramm.service.lohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.MinijobGrenze;
import org.example.kalkulationsprogramm.dto.MinijobGrenzeDto;
import org.example.kalkulationsprogramm.repository.MinijobGrenzeRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Minijob-Grenzen pflegen (Lohn-Stammdaten) und die am Stichtag gültige Grenze nachschlagen.
 *
 * <p>Die Liste ist bewusst nicht seitenweise: Es kommt höchstens ein Eintrag je Gesetzesänderung
 * dazu (etwa einer im Jahr), die Tabelle bleibt also dauerhaft winzig.</p>
 */
@Service
@RequiredArgsConstructor
public class MinijobGrenzeService {

    /** Obergrenze gegen Tippfehler (Spalte NUMERIC(10,2) hätte mehr Platz). */
    private static final BigDecimal HOECHSTBETRAG = new BigDecimal("99999.99");
    private static final String DOPPELT = "Für dieses Datum gibt es schon eine Minijob-Grenze.";

    private final MinijobGrenzeRepository repository;

    /** Grenze am Stichtag: jüngster Eintrag mit gültig ab &lt;= Stichtag, sonst leer. */
    @Transactional(readOnly = true)
    public Optional<BigDecimal> betragAm(LocalDate stichtag) {
        return repository.findFirstByGueltigAbLessThanEqualOrderByGueltigAbDesc(stichtag)
                .map(MinijobGrenze::getBetragMonat);
    }

    @Transactional(readOnly = true)
    public List<MinijobGrenzeDto> liste() {
        return repository.findAllByOrderByGueltigAbDesc().stream().map(MinijobGrenzeService::alsDto).toList();
    }

    @Transactional
    public MinijobGrenzeDto erstelle(MinijobGrenzeDto eingabe) {
        return speichere(new MinijobGrenze(), eingabe);
    }

    @Transactional
    public MinijobGrenzeDto aendere(Long id, MinijobGrenzeDto eingabe) {
        return speichere(lade(id), eingabe);
    }

    @Transactional
    public void loesche(Long id) {
        repository.delete(lade(id));
    }

    private MinijobGrenzeDto speichere(MinijobGrenze grenze, MinijobGrenzeDto eingabe) {
        pruefe(eingabe);
        repository.findByGueltigAb(eingabe.gueltigAb())
                .filter(andere -> !andere.getId().equals(grenze.getId()))
                .ifPresent(andere -> {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, DOPPELT);
                });
        grenze.setGueltigAb(eingabe.gueltigAb());
        grenze.setBetragMonat(eingabe.betragMonat());
        try {
            return alsDto(repository.saveAndFlush(grenze));
        } catch (DataIntegrityViolationException e) {
            // Gleichzeitig dasselbe Datum angelegt: die UNIQUE-Spalte fängt es ab.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, DOPPELT);
        }
    }

    private static void pruefe(MinijobGrenzeDto eingabe) {
        if (eingabe == null || eingabe.gueltigAb() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte ein Datum angeben.");
        }
        if (eingabe.betragMonat() == null || eingabe.betragMonat().signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Betrag muss über 0 € liegen.");
        }
        if (eingabe.betragMonat().compareTo(HOECHSTBETRAG) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Betrag ist zu hoch.");
        }
    }

    private MinijobGrenze lade(Long id) {
        return Optional.ofNullable(id).flatMap(repository::findById)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Minijob-Grenze gibt es nicht."));
    }

    private static MinijobGrenzeDto alsDto(MinijobGrenze g) {
        return new MinijobGrenzeDto(g.getId(), g.getGueltigAb(), g.getBetragMonat());
    }
}
