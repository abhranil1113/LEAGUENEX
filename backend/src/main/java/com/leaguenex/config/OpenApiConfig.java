package com.leaguenex.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    private static final Set<String> PUBLIC_POST_PATHS = Set.of(
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password"
    );

    @Bean
    public OpenAPI leaguenexOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("LEAGUENEX API")
                        .version("v1")
                        .description("Enterprise Multi-Sport League Operations & Intelligence Platform")
                        .contact(new Contact().name("LEAGUENEX Engineering")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }

    @Bean
    public OpenApiCustomizer publicEndpointAndErrorResponseCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().forEach((path, pathItem) -> {
                if (isPublicGetPath(path) && pathItem.getGet() != null) {
                    pathItem.getGet().setSecurity(List.of());
                }
                if (PUBLIC_POST_PATHS.contains(path) && pathItem.getPost() != null) {
                    pathItem.getPost().setSecurity(List.of());
                }
                addStandardErrorResponses(pathItem, isPublicPath(path));
            });
        };
    }

    private boolean isPublicGetPath(String path) {
        return path.startsWith("/api/v1/lookups/")
                || path.equals("/api/v1/sports")
                || path.matches("^/api/v1/sports/[^/]+$")
                || path.equals("/api/v1/standings")
                || path.matches("^/api/v1/standings/[^/]+$");
    }

    private boolean isPublicPath(String path) {
        return isPublicGetPath(path) || PUBLIC_POST_PATHS.contains(path);
    }

    private void addStandardErrorResponses(PathItem pathItem, boolean isPublic) {
        pathItem.readOperations().forEach(op -> {
            if (op.getResponses() == null) {
                return;
            }
            op.getResponses().putIfAbsent("400", errorResponse("Validation or bad request error"));
            if (!isPublic) {
                op.getResponses().putIfAbsent("401", errorResponse("Missing, invalid, or expired JWT"));
                op.getResponses().putIfAbsent("403", errorResponse("Insufficient permission or resource scope"));
            }
            op.getResponses().putIfAbsent("422", errorResponse("Business rule violation"));
        });
    }

    private ApiResponse errorResponse(String description) {
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType("application/json",
                        new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiError"))));
    }
}
