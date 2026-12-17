package org.example.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/**
 * Jackson 配置：把 NaN / Infinity 序列化成 null
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer nanToNullCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule();

            module.addSerializer(Double.class, new JsonSerializer<Double>() {
                @Override
                public void serialize(Double value, JsonGenerator gen, SerializerProvider serializers)
                        throws IOException {
                    if (value == null || Double.isNaN(value) || Double.isInfinite(value)) {
                        gen.writeNull();
                    } else {
                        gen.writeNumber(value);
                    }
                }
            });

            module.addSerializer(Float.class, new JsonSerializer<Float>() {
                @Override
                public void serialize(Float value, JsonGenerator gen, SerializerProvider serializers)
                        throws IOException {
                    if (value == null || Float.isNaN(value) || Float.isInfinite(value)) {
                        gen.writeNull();
                    } else {
                        gen.writeNumber(value);
                    }
                }
            });

            // 🆕 用 modulesToInstall 追加，不要用 modules 覆盖
            builder.modulesToInstall(module);
        };
    }
}