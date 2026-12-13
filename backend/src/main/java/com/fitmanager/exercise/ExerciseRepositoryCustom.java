package com.fitmanager.exercise;

import java.util.UUID;
import org.springframework.data.domain.Page;

/** Consultas dinâmicas e paginadas do catálogo de exercícios visíveis à academia. */
public interface ExerciseRepositoryCustom {

    Page<Exercise> searchActiveCatalog(UUID academyId, ExerciseCatalogQuery query);
}
