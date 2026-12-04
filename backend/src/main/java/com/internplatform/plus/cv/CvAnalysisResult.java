package com.internplatform.plus.cv;

import java.util.List;

public record CvAnalysisResult(
        List<SkillInsight> strongSkills,
        List<SkillInsight> areasToStrengthen,
        String summary
) {
}
