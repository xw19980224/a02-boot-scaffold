package com.a02.boot.framework.web.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * SpringDoc API 文档配置属性
 */
@Data
@ConfigurationProperties(prefix = "a02.web.springdoc")
public class SpringDocProperties {

    /**
     * 是否启用 API 文档
     */
    private boolean enabled = true;

    /**
     * API 文档标题
     */
    private String title = "API 文档";

    /**
     * API 文档描述
     */
    private String description = "API 接口文档";

    /**
     * API 版本
     */
    private String version = "1.0.0";

    /**
     * 服务条款 URL
     */
    private String termsOfService;

    /**
     * 联系人信息
     */
    private Contact contact = new Contact();

    /**
     * 许可证信息
     */
    private License license = new License();

    /**
     * 外部文档
     */
    private ExternalDocs externalDocs;

    /**
     * 接口分组配置
     */
    private List<Group> groups = new ArrayList<>();

    /**
     * 安全配置（Bearer Token）
     */
    private Security security = new Security();

    @Data
    public static class Contact {
        private String name = "开发团队";
        private String email;
        private String url;
    }

    @Data
    public static class License {
        private String name = "Apache 2.0";
        private String url = "https://www.apache.org/licenses/LICENSE-2.0";
    }

    @Data
    public static class ExternalDocs {
        private String description;
        private String url;
    }

    @Data
    public static class Group {
        /**
         * 分组名称
         */
        private String name;

        /**
         * 分组显示名称
         */
        private String displayName;

        /**
         * 匹配路径
         */
        private List<String> pathsToMatch = List.of("/**");

        /**
         * 扫描包路径
         */
        private List<String> packagesToScan = new ArrayList<>();

        /**
         * 匹配控制器映射声明的整组请求头条件，例如 {@code X-Api-Version=1}。
         * 留空时不按请求头筛选文档。
         */
        private List<String> headersToMatch = new ArrayList<>();
    }

    @Data
    public static class Security {
        /**
         * 是否启用 Bearer Token 认证
         */
        private boolean enabled = true;

        /**
         * 认证头名称
         */
        private String headerName = "Authorization";

        /**
         * 认证方案名称
         */
        private String schemeName = "Bearer Token";
    }
}
