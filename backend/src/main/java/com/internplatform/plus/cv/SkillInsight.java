package com.internplatform.plus.cv;

import com.internplatform.internprofile.EvidenceStrength;

import java.util.UUID;

public record SkillInsight(UUID skillId, String skillName, EvidenceStrength strength, String evidenceExcerpt) {
}
