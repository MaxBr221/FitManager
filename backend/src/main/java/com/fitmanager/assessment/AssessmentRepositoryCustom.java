package com.fitmanager.assessment;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;

/** Consulta paginada e filtrável de avaliações físicas no escopo da academia (AVA-04, AVA-05). */
public interface AssessmentRepositoryCustom {

    Page<Assessment> findPageByStudentAndAcademy(
            UUID studentId, UUID academyId, AssessmentHistoryQuery query);

    List<Assessment> findRecentChronologicalByStudentAndAcademy(
            UUID studentId, UUID academyId, LocalDate from, LocalDate to, int maxPoints);
}
