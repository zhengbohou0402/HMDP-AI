package com.hmdp.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Vertex AI 配置属性（hmdp.ai.vertex.*）
 */
@Data
@Component
@ConfigurationProperties(prefix = "hmdp.ai.vertex")
public class VertexAiProperties {

    /** GCP 项目 ID */
    private String projectId = "rag-fist";

    /** Vertex 区域：gemini-4-hydrogen 在 global 可用 */
    private String location = "global";

    /** OpenAI 兼容端点模型名（带 google/ 前缀） */
    private String model = "google/gemini-4-hydrogen";

    /** authorized_user ADC 凭据文件路径 */
    private String adcPath = System.getProperty("user.home") + "/.config/gcloud/application_default_credentials.json";

    /** 最大输出 token 数 */
    private Integer maxTokens = 2048;

    /** 采样温度 */
    private Double temperature = 0.7;

    /** OAuth token 端点 */
    private String tokenUri = "https://oauth2.googleapis.com/token";

    /**
     * Vertex AI 的 OpenAI 兼容端点（global / 区域均走 aiplatform.googleapis.com）
     */
    public String getOpenAiBaseUrl() {
        return "https://aiplatform.googleapis.com/v1/projects/" + projectId
                + "/locations/" + location + "/endpoints/openapi";
    }
}
