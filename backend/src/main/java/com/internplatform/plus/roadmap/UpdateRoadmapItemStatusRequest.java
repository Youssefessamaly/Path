package com.internplatform.plus.roadmap;

import jakarta.validation.constraints.NotNull;

public record UpdateRoadmapItemStatusRequest(@NotNull RoadmapItemStatus status) {
}
