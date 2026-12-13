package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BadRequestException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

@Tag("unit")
class ExerciseCatalogQueryTest {

    @Test
    void appliesDefaultsAndNormalizesBlankOrPaddedSearchTerms() {
        ExerciseCatalogQuery defaults = ExerciseCatalogQuery.defaults();
        assertThat(defaults.q()).isNull();
        assertThat(defaults.muscleGroup()).isNull();
        assertThat(defaults.equipment()).isNull();
        assertThat(defaults.origin()).isEqualTo(ExerciseOriginFilter.ALL);
        assertThat(defaults.page()).isZero();
        assertThat(defaults.size()).isEqualTo(20);
        assertThat(defaults.toPageable()).isEqualTo(PageRequest.of(0, 20));

        ExerciseCatalogQuery blankQuery =
                ExerciseCatalogQuery.of("   \t \u2003  ", null, null, null, null, null);
        assertThat(blankQuery.q()).isNull();
        assertThat(blankQuery.origin()).isEqualTo(ExerciseOriginFilter.ALL);
        assertThat(blankQuery.page()).isZero();
        assertThat(blankQuery.size()).isEqualTo(20);

        ExerciseCatalogQuery filtered =
                ExerciseCatalogQuery.of(
                        "  Supino Reto  ",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        ExerciseOriginFilter.GLOBAL,
                        2,
                        15);
        assertThat(filtered.q()).isEqualTo("Supino Reto");
        assertThat(filtered.muscleGroup()).isEqualTo(MuscleGroup.CHEST);
        assertThat(filtered.equipment()).isEqualTo(Equipment.BARBELL);
        assertThat(filtered.origin()).isEqualTo(ExerciseOriginFilter.GLOBAL);
        assertThat(filtered.page()).isEqualTo(2);
        assertThat(filtered.size()).isEqualTo(15);
        assertThat(filtered.toPageable()).isEqualTo(PageRequest.of(2, 15));
    }

    @Test
    void rejectsOutOfBoundsPaginationTooLongQueryOrControlCharacters() {
        assertThatThrownBy(() -> ExerciseCatalogQuery.of("supino", null, null, null, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ExerciseCatalogQuery.of("supino", null, null, null, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ExerciseCatalogQuery.of("supino", null, null, null, 0, 101))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(
                        () ->
                                ExerciseCatalogQuery.of(
                                        "a".repeat(121), null, null, null, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(
                        () ->
                                ExerciseCatalogQuery.of(
                                        "supino\u0000reto", null, null, null, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ExerciseCatalogQuery.of("supino\nreto", null, null, null, 0, 20))
                .isInstanceOf(BadRequestException.class);
    }
}
