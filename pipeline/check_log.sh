#!/bin/bash

# ============================================
# 日志检查脚本 - 每天定时检查采集日志
# 发现 ERROR/失败/Exception 则发送钉钉告警
# ============================================

LOG_FILE="/var/log/stock_fetch.log"
# 钉钉 Webhook（直接从 .env 读取，或者硬编码）
# 如果 .env 中有 DINGTALK_WEBHOOK，直接读取；否则手动填写
ENV_FILE="/root/AKShare/.env"
if [ -f "$ENV_FILE" ]; then
    # 从 .env 中提取 DINGTALK_WEBHOOK
    WEBHOOK=$(grep -E "^DINGTALK_WEBHOOK=" "$ENV_FILE" | cut -d'=' -f2- | tr -d '"' | tr -d "'" | sed 's/^[ \t]*//;s/[ \t]*$//')
fi
# 如果没读到，就手动填写（安全起见，也可以直接在这里硬编码）
if [ -z "$WEBHOOK" ]; then
    # 这里填你的 Webhook 地址（或者留空，如果留空则只输出日志，不发送告警）
    WEBHOOK="https://oapi.dingtalk.com/robot/send?access_token=d696a760ed4ac6ca947cb82a0e61f5b6c1296d8c7eff5b9908a3cced6cf30a37"
fi

# 获取今天的日期（格式：2026-08-30）
TODAY=$(date '+%Y-%m-%d')

# 检查日志文件是否存在
if [ ! -f "$LOG_FILE" ]; then
    echo "⚠️ 日志文件不存在: $LOG_FILE"
    exit 1
fi

# 统计今天日志中的错误数量（关键词：ERROR、失败、Exception、Traceback）
ERROR_COUNT=$(grep -E "ERROR|失败|Exception|Traceback" "$LOG_FILE" | grep "$TODAY" | wc -l)

# 如果有错误，发送告警
if [ "$ERROR_COUNT" -gt 0 ]; then
    # 提取最近 5 条错误信息作为详情
    ERROR_SAMPLE=$(grep -E "ERROR|失败|Exception|Traceback" "$LOG_FILE" | grep "$TODAY" | tail -5 | sed 's/^/  /' | tr '\n' '\\n')
    
    # 构造告警消息
    MSG="⚠️ 量化数据采集异常告警\n\n📅 日期: $TODAY\n❌ 错误数量: $ERROR_COUNT 条\n\n最近错误详情:\n$ERROR_SAMPLE\n\n📋 完整日志: /var/log/stock_fetch.log"
    
    # 发送到钉钉
    if [ -n "$WEBHOOK" ]; then
        curl -s -X POST -H 'Content-Type: application/json' \
            -d "{\"msgtype\":\"text\",\"text\":{\"content\":\"$MSG\"}}" \
            "$WEBHOOK"
        echo "✅ 告警已发送（错误数: $ERROR_COUNT）"
    else
        echo "⚠️ 未配置 Webhook，仅输出日志:"
        echo "$MSG"
    fi
else
    echo "✅ 今日无异常（$TODAY）"
fi