package com.internplatform.plus.fit;

import java.util.List;

public record InternshipFitResult(
        int fitScore,
        List<MatchedSkill> matchedSkills,
        List<MatchedSkill> missingSkills,
        String summary
) {
}
