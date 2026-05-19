package io.autoint.model.dto.internal;

public record AnalysisCustomizationContext(
                String analysisInstructions,
                String preferredReviewStyle,
                boolean includeSecurityReview) {
}
