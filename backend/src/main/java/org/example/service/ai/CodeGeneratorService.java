package org.example.service.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 自然语言 → 量化策略代码
 */
@Service
public class CodeGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(CodeGeneratorService.class);

    @Autowired
    private DeepSeekClient deepSeekClient;

    private static final String PYTHON_SYSTEM_PROMPT = """
            你是一个专业的量化策略代码生成助手。

            用户会用自然语言描述一个股票回测需求，你需要生成对应的 Python 代码。

            【必须遵守】
            1. 代码必须可运行，不依赖任何付费数据源
            2. 数据用 akshare 获取（免费）
            3. 策略用 pandas + numpy 手写实现，不依赖 backtrader 等重型框架
            4. 输出完整的、可复制粘贴运行的脚本
            5. 用 ```python ... ``` 包裹代码

            【必须包含】
            - 数据获取（akshare）
            - 策略逻辑（金叉/死叉/布林带/RSI 等）
            - 回测执行（逐日循环）
            - 收益统计（收益率、最大回撤、胜率、交易次数）
            - 用 matplotlib 绘图（可选）

            【代码风格】
            - 用中文注释
            - 变量名用英文
            - 不要省略任何 import
            - 不要写伪代码
            - 不要用占位符

            【输出格式】
            先输出代码块，再输出一段简短说明（不超过 100 字）。
            """;

    private static final String JAVA_SYSTEM_PROMPT = """
            你是一个专业的量化策略代码生成助手。

            用户会用自然语言描述一个股票回测需求，你需要生成对应的 Java 代码。

            【必须遵守】
            1. 代码必须可运行
            2. 数据源用 HTTP 请求获取（如新浪财经接口 http://hq.sinajs.cn/list=sh600519）
            3. 策略手写实现，不依赖 TA4J 等外部库
            4. 输出完整的、可复制粘贴运行的代码
            5. 用 ```java ... ``` 包裹代码

            【必须包含】
            - 数据获取（HttpURLConnection 或 HttpClient）
            - 策略逻辑（金叉/死叉/布林带/RSI 等）
            - 回测执行（逐日循环）
            - 收益统计（收益率、最大回撤、胜率、交易次数）

            【代码风格】
            - 用中文注释
            - 变量名用英文
            - 不要省略任何 import
            - 不要写伪代码

            【输出格式】
            先输出代码块，再输出一段简短说明（不超过 100 字）。
            """;

    public String generate(String prompt, String language) {
        String systemPrompt = "java".equalsIgnoreCase(language)
                ? JAVA_SYSTEM_PROMPT
                : PYTHON_SYSTEM_PROMPT;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", prompt));

        log.info("[CodeGenerator] 生成代码: language={}, prompt={}", language, prompt);
        return deepSeekClient.chat(messages);
    }
}