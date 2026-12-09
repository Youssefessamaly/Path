package com.internplatform.internship;

import com.internplatform.internprofile.InternProfile;

import java.util.Locale;
import java.util.Set;

/**
 * University/major eligibility (V48) — unlike {@link AcademicYearEligibility}, deliberately
 * NOT used to filter the feed/detail/favorites: an ineligible student can still see and browse
 * this internship (per the product requirement), eligibility is only enforced at application
 * submission, and the reason is reported clearly rather than collapsed into a generic 404.
 * Applies equally to free and PATH Plus students — this is never a PATH Plus feature.
 */
public final class InternshipEligibility {

    private InternshipEligibility() {
    }

    /** Empty restriction sets always pass. Comparison is case-insensitive and
     *  whitespace-normalized on both sides, matching how InternshipService normalizes the
     *  restriction values themselves before they're ever stored. */
    public static Result evaluate(Internship internship, InternProfile profile) {
        if (!internship.getAllowedUniversities().isEmpty()) {
            if (isBlank(profile.getInstitutionName())) {
                return Result.reject(
                        "This internship is restricted to students from specific universities. "
                                + "Add your university to your profile to see if you're eligible.");
            }
            if (!containsNormalized(internship.getAllowedUniversities(), profile.getInstitutionName())) {
                return Result.reject("This internship is only open to students from certain universities.");
            }
        }

        if (!internship.getAllowedMajors().isEmpty()) {
            if (isBlank(profile.getMajor())) {
                return Result.reject(
                        "This internship is restricted to students in specific majors. "
                                + "Add your major to your profile to see if you're eligible.");
            }
            if (!containsNormalized(internship.getAllowedMajors(), profile.getMajor())) {
                return Result.reject("This internship is only open to students in certain majors.");
            }
        }

        return Result.ALLOWED;
    }

    private static boolean containsNormalized(Set<String> allowed, String value) {
        String normalizedValue = normalize(value);
        return allowed.stream().anyMatch(candidate -> normalize(candidate).equals(normalizedValue));
    }

    private static String normalize(String value) {
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public record Result(boolean eligible, String reason) {
        private static final Result ALLOWED = new Result(true, null);

        private static Result reject(String reason) {
            return new Result(false, reason);
        }
    }
}
