package uk.gov.hmcts.ctam.jo.domain;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The body of {@code GET /info}, for the OpenAPI document only (016 FR-001, research R-10). The management framework
 * writes the response from the build and git details recorded in the jar; the service never builds one of these.
 */
@Schema(description = "Build and git details recorded when the service was built.")
public record BuildInfoResponse(
        @Schema(description = "The build.")
        Build build,
        @Schema(description = "The commit the build was made from. Absent when the build had no git checkout.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Git git) {

    @Schema(name = "BuildInfoBuild", description = "The build.")
    public record Build(
            @Schema(description = "Application name.", example = "ctam-jomockapi")
            String name,
            @Schema(description = "Artifact name.", example = "ctam-jomockapi")
            String artifact,
            @Schema(description = "Group.", example = "uk.gov.hmcts.ctam.jo")
            String group,
            @Schema(description = "Version, raised only deliberately; the commit identifies a build.",
                    example = "0.0.1")
            String version,
            @Schema(description = "When the build ran (ISO-8601).", example = "2026-12-15T11:06:40.263Z")
            String time) {
    }

    @Schema(name = "BuildInfoGit", description = "The commit the build was made from.")
    public record Git(
            @Schema(description = "Branch at build time.", example = "master")
            String branch,
            @Schema(description = "The commit.")
            Commit commit) {
    }

    @Schema(name = "BuildInfoCommit", description = "The commit.")
    public record Commit(
            @Schema(description = "Commit id, shortened to 7 characters.", example = "adb8316")
            String id,
            @Schema(description = "Commit time (ISO-8601).", example = "2026-12-14T14:40:14Z")
            String time) {
    }
}
