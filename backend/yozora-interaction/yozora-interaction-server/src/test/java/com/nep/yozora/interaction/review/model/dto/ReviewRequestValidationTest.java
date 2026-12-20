package com.nep.yozora.interaction.review.model.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.nep.yozora.interaction.review.model.enums.ReviewStatus;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class ReviewRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void normalizesBlankContentToNullAndUnifiesLineBreaks() {
        SaveReviewRequest ratingOnly = new SaveReviewRequest(9, "   \r\n  ");
        assertThat(ratingOnly.content()).isNull();
        assertThat(validator.validate(ratingOnly)).isEmpty();

        SaveReviewRequest multiline = new SaveReviewRequest(10, "  第一段\r\n第二段  ");
        assertThat(multiline.content()).isEqualTo("第一段\n第二段");
        assertThat(validator.validate(multiline)).isEmpty();
    }

    @Test
    void rejectsOutOfRangeScoreOversizedContentAndIllegalControlChars() {
        SaveReviewRequest invalid = new SaveReviewRequest(11, "bad\u0000text");
        Set<ConstraintViolation<SaveReviewRequest>> violations = validator.validate(invalid);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("score", "content");

        SaveReviewRequest tooLong = new SaveReviewRequest(8, "a".repeat(501));
        assertThat(validator.validate(tooLong))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactly("content");
    }

    @Test
    void validatesModerationQueryAndStatusDtosAtEntryBoundary() {
        ReviewPageQuery invalidQuery = new ReviewPageQuery();
        invalidQuery.setStatus(ReviewStatus.DELETED);
        invalidQuery.setCreatedFrom(OffsetDateTime.parse("2026-12-20T10:00:00Z"));
        invalidQuery.setCreatedTo(OffsetDateTime.parse("2026-12-20T09:00:00Z"));
        assertThat(validator.validate(invalidQuery))
                .extracting(ConstraintViolation::getMessage)
                .containsExactlyInAnyOrder("状态筛选仅支持 NORMAL 或 BLOCKED", "开始时间不能晚于结束时间");

        assertThat(validator.validate(new UpdateReviewStatusRequest(ReviewStatus.DELETED)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("目标状态仅支持 NORMAL 或 BLOCKED");
        assertThat(validator.validate(new BatchUpdateReviewStatusRequest(List.of(1L), ReviewStatus.DELETED)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("目标状态仅支持 NORMAL 或 BLOCKED");
        assertThat(validator.validate(new UpdateReviewStatusRequest(ReviewStatus.BLOCKED))).isEmpty();
    }
}
