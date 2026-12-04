package com.internplatform.pathconnect;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record BlockRepresentativeRequest(@NotNull UUID representativeId) {
}
