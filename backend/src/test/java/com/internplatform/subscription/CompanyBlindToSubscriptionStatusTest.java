package com.internplatform.subscription;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import org.junit.jupiter.api.Test;

/**
 * PATH Plus invariant (see the PATH Plus implementation plan, §11): "Companies blind to
 * subscription status" — a company must never be able to see whether an applicant has PATH
 * Plus, since subscription status must never influence hiring or ranking. Structural guarantee,
 * not just a code-review convention: none of the company-facing packages (candidate pipeline
 * access, application review, company profile) may depend on com.internplatform.subscription at
 * all, so no DTO in them can even accidentally grow a subscription-status field. Intern-side
 * packages (pathconnect, interviewfeedback, plus) legitimately import subscription to enforce
 * entitlement on the STUDENT's own actions and are deliberately excluded here — see
 * EndpointSubscriptionStatusNeverExposedToCompanyTest for the complementary endpoint-level check.
 */
class CompanyBlindToSubscriptionStatusTest {

    private static final String[] COMPANY_FACING_PACKAGES = {
            "com.internplatform.ats",
            "com.internplatform.internshipapplication",
            "com.internplatform.companyprofile",
    };

    @Test
    void companyFacingPackagesNeverImportSubscriptionPackage() {
        var importedClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(
                        "com.internplatform.ats",
                        "com.internplatform.internshipapplication",
                        "com.internplatform.companyprofile",
                        "com.internplatform.subscription"
                );

        for (String companyPackage : COMPANY_FACING_PACKAGES) {
            ArchRuleDefinition.noClasses()
                    .that().resideInAPackage(companyPackage + "..")
                    .should().dependOnClassesThat().resideInAPackage("com.internplatform.subscription..")
                    .check(importedClasses);
        }
    }
}
