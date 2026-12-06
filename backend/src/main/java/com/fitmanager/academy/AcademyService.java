package com.fitmanager.academy;

import com.fitmanager.common.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Caso de uso administrativo para cadastro, consulta, atualização e estado de academias. */
@Service
@Transactional
public class AcademyService {

    private final AcademyRepository academyRepository;
    private final Clock clock;

    public AcademyService(AcademyRepository academyRepository, Clock clock) {
        this.academyRepository = academyRepository;
        this.clock = clock;
    }

    public AcademyResponse create(SaveAcademyCommand command) {
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Academy academy =
                Academy.create(
                        command.name(),
                        command.email(),
                        command.phone(),
                        command.address(),
                        Instant.now(clock));
        return AcademyResponse.from(academyRepository.save(academy));
    }

    @Transactional(readOnly = true)
    public List<AcademyResponse> list(Boolean active) {
        List<Academy> academies =
                active == null
                        ? academyRepository.findAllByOrderByNameAscIdAsc()
                        : academyRepository.findAllByActiveOrderByNameAscIdAsc(active);
        return academies.stream().map(AcademyResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AcademyResponse getById(UUID academyId) {
        return AcademyResponse.from(findAcademyOrThrow(academyId));
    }

    public AcademyResponse update(UUID academyId, SaveAcademyCommand command) {
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Academy academy = findAcademyOrThrow(academyId);
        academy.updateDetails(
                command.name(),
                command.email(),
                command.phone(),
                command.address(),
                Instant.now(clock));
        return AcademyResponse.from(academyRepository.save(academy));
    }

    public AcademyResponse deactivate(UUID academyId) {
        Academy academy = findAcademyOrThrow(academyId);
        academy.deactivate(Instant.now(clock));
        return AcademyResponse.from(academyRepository.save(academy));
    }

    public AcademyResponse reactivate(UUID academyId) {
        Academy academy = findAcademyOrThrow(academyId);
        academy.reactivate(Instant.now(clock));
        return AcademyResponse.from(academyRepository.save(academy));
    }

    private Academy findAcademyOrThrow(UUID academyId) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        return academyRepository
                .findById(academyId)
                .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
    }
}
