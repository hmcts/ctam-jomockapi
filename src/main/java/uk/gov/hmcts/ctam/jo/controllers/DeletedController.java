package uk.gov.hmcts.ctam.jo.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.ctam.jo.config.ApiPaths;
import uk.gov.hmcts.ctam.jo.config.OpenApiConfig;
import uk.gov.hmcts.ctam.jo.domain.DeletedApiResponse;
import uk.gov.hmcts.ctam.jo.exceptions.ErrorResponse;
import uk.gov.hmcts.ctam.jo.services.DeletedService;

import static uk.gov.hmcts.ctam.jo.config.OpenApiConfig.ERROR_EXAMPLE_END;
import static uk.gov.hmcts.ctam.jo.config.OpenApiConfig.ERROR_EXAMPLE_START;

/**
 * The deleted-records search (018 FR-001, FR-002), under the contract's "People" tag. Every query parameter is bound
 * as an optional string and handed to the service unchanged, so the service checks them in the contract's order with
 * its fixed messages. The operation produces only JSON, so an Accept header that excludes it fails while the route is
 * matched, before any parameter is checked (EC-009). Only responses specific to this operation are documented here;
 * OpenApiConfig adds the correlation headers and the shared 401, 406 and 500 responses.
 */
@RestController
@RequestMapping(ApiPaths.DELETED)
@Tag(name = OpenApiConfig.PEOPLE_TAG, description = OpenApiConfig.PEOPLE_TAG_DESCRIPTION)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@RequiredArgsConstructor
public class DeletedController {

    private final DeletedService service;

    @Operation(operationId = "searchDeleted", summary = "Get deleted",
               description = "Returns one page of the records whose deleted_on is on or after deleted_since, by "
                             + "ascending deleted_on, then personal_code.")
    @ApiResponse(responseCode = "200", description = "The found deleted users.",
                 content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = DeletedApiResponse.class)))
    @ApiResponse(responseCode = "400",
                 description = "A parameter is missing, malformed, undefined on this route or repeated.",
                 content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ErrorResponse.class),
                                    examples = @ExampleObject(value = ERROR_EXAMPLE_START
                                            + "deleted_since is required." + ERROR_EXAMPLE_END)))
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<DeletedApiResponse> searchDeleted(
            @Parameter(description = "Returns people deleted on or after this date: YYYY-MM-DD only.",
                       required = true, example = "2023-01-01", schema = @Schema(type = "string", format = "date"))
            @RequestParam(name = DeletedService.DELETED_SINCE, required = false) String deletedSince,
            @Parameter(description = "The page to return, from 1. Defaults to 1.",
                       schema = @Schema(type = "integer", format = "int64", minimum = "1", defaultValue = "1"))
            @RequestParam(name = DeletedService.PAGE, required = false) String page,
            @Parameter(description = "The page size, from 1. Defaults to 50.",
                       schema = @Schema(type = "integer", format = "int64", minimum = "1", defaultValue = "50"))
            @RequestParam(name = DeletedService.PER_PAGE, required = false) String perPage) {
        return ResponseEntity.ok(service.search(deletedSince, page, perPage));
    }
}
