package com.internplatform.plus;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import org.junit.jupiter.api.Test;

/**
 * Structural guarantee, not just a code-review convention: com.internplatform.plus (CV
 * Intelligence Pro, Internship Fit, Skill Roadmap) must never read a company's private
 * screening data (ScreeningProfile, InternshipRubric, AI evidence-analysis suggestions) — see
 * InternshipFitService's Javadoc. Only the low-level, generic Anthropic client plumbing would
 * ever be a legitimate reuse, and nothing in this package currently reuses even that (both
 * cv.CvIntelligenceService and fit.InternshipFitService are deliberately rule-based) — so
 * today this rule is simply "zero imports of com.internplatform.screening at all."
 */
class PlusPackageArchitectureTest {

    @Test
    void plusPackageNeverImportsScreeningPackage() {
        var importedClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.internplatform.plus", "com.internplatform.screening");

        ArchRuleDefinition.noClasses()
                .that().resideInAPackage("com.internplatform.plus..")
                .should().dependOnClassesThat().resideInAPackage("com.internplatform.screening..")
                .check(importedClasses);
    }
}
