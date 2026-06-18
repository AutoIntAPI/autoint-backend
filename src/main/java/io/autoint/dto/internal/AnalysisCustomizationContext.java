package io.autoint.dto.internal;

public record AnalysisCustomizationContext(
                String analysisInstructions,
                String preferredReviewStyle,
                boolean includeSecurityReview) {
}
