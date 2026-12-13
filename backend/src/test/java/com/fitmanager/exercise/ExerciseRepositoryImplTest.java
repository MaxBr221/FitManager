package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ExerciseRepositoryImplTest {

    @Test
    void escapesLikeWildcardsCaseInsensitivelyWithoutDoubleEscaping() {
        assertThat(ExerciseRepositoryImpl.toEscapedContainsPattern(null)).isNull();
        assertThat(ExerciseRepositoryImpl.toEscapedContainsPattern("100% _Supino!"))
                .isEqualTo("%100!% !_supino!!%");
    }
}
