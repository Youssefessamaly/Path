package com.internplatform.internship;

import com.internplatform.internprofile.InternProfile;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Pure unit tests for the university/major eligibility gate (V48) — no Spring context, no
 *  HTTP layer, so these run instantly and pin down the exact reason text the rest of the
 *  codebase can't observe through an HTTP response body (see InternshipApplicationControllerTest
 *  for why). */
class InternshipEligibilityTest {

    private Internship internshipWithRestrictions(Set<String> allowedUniversities, Set<String> allowedMajors) {
        Internship internship = new Internship(UUID.randomUUID());
        internship.setAllowedUniversities(allowedUniversities);
        internship.setAllowedMajors(allowedMajors);
        return internship;
    }

    private InternProfile profileWith(String institutionName, String major) {
        InternProfile profile = new InternProfile(UUID.randomUUID());
        profile.setInstitutionName(institutionName);
        profile.setMajor(major);
        return profile;
    }

    @Test
    void noRestrictionsAlwaysEligible() {
        Internship internship = internshipWithRestrictions(Set.of(), Set.of());
        InternProfile profile = profileWith(null, null);

        assertThat(InternshipEligibility.evaluate(internship, profile).eligible()).isTrue();
    }

    @Test
    void matchingUniversityIsCaseAndWhitespaceInsensitive() {
        Internship internship = internshipWithRestrictions(Set.of("Cairo University"), Set.of());
        InternProfile profile = profileWith("  cairo   university  ", null);

        assertThat(InternshipEligibility.evaluate(internship, profile).eligible()).isTrue();
    }

    @Test
    void nonMatchingUniversityIsRejectedWithAClearReason() {
        Internship internship = internshipWithRestrictions(Set.of("Cairo University"), Set.of());
        InternProfile profile = profileWith("Ain Shams University", null);

        InternshipEligibility.Result result = InternshipEligibility.evaluate(internship, profile);
        assertThat(result.eligible()).isFalse();
        assertThat(result.reason()).contains("only open to students from certain universities");
    }

    @Test
    void missingInstitutionNameGetsAProfileCompletionReasonNotAGenericRejection() {
        Internship internship = internshipWithRestrictions(Set.of("Cairo University"), Set.of());
        InternProfile profile = profileWith(null, null);

        InternshipEligibility.Result result = InternshipEligibility.evaluate(internship, profile);
        assertThat(result.eligible()).isFalse();
        assertThat(result.reason()).contains("Add your university to your profile");
    }

    @Test
    void missingMajorGetsAProfileCompletionReasonNotAGenericRejection() {
        Internship internship = internshipWithRestrictions(Set.of(), Set.of("Computer Science"));
        InternProfile profile = profileWith("Cairo University", null);

        InternshipEligibility.Result result = InternshipEligibility.evaluate(internship, profile);
        assertThat(result.eligible()).isFalse();
        assertThat(result.reason()).contains("Add your major to your profile");
    }

    @Test
    void bothRestrictionsRequireBothToMatch() {
        Internship internship = internshipWithRestrictions(Set.of("Cairo University"), Set.of("Computer Science"));

        assertThat(InternshipEligibility.evaluate(internship, profileWith("Cairo University", "Computer Science")).eligible())
                .isTrue();
        assertThat(InternshipEligibility.evaluate(internship, profileWith("Cairo University", "Mechanical Engineering")).eligible())
                .isFalse();
        assertThat(InternshipEligibility.evaluate(internship, profileWith("Ain Shams University", "Computer Science")).eligible())
                .isFalse();
    }
}
