package com.simpleshop.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 文档配置。
 * 访问 /swagger-ui.html 查看接口文档，/v3/api-docs 获取 JSON。
 * 可通过 API_DOCS_ENABLED=false 在生产环境关闭（见 application.yml）。
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI simpleShopOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("极简商城 API")
                        .version("1.0.0")
                        .description("极简商城前后台接口文档。除公开接口外，需先在 Authorize 中填入登录返回的 JWT。"))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME));
    }
}
