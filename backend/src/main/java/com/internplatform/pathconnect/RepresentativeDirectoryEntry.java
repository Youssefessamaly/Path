package com.internplatform.pathconnect;

import java.util.UUID;

/** Deliberately excludes the representative's email/contact details — "no public exposure of
 *  personal contact information by default" applies to the directory above all, since this is
 *  the one endpoint every PATH Plus student (and in fact nothing prevents a non-subscriber from
 *  browsing it — only submitting a request is Plus-gated) can see without ever having
 *  interacted with that representative. */
public record RepresentativeDirectoryEntry(
        UUID representativeId,
        UUID companyProfileId,
        String companyName,
        String displayName,
        String title,
        String bio
) {
}
