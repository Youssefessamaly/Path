package com.internplatform.pathconnect;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RepresentativeInviteRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(max = 150) String displayName,
        @Size(max = 150) String title,
        @Size(max = 1000) String bio
) {
}
