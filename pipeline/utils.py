import os
import requests
import traceback
import logging
import json
from datetime import datetime
from dotenv import load_dotenv

# 加载 .env 文件（确保环境变量可用）
load_dotenv()

# --- 从环境变量读取钉钉机器人 Webhook ---
WEBHOOK_URL = os.getenv('DINGTALK_WEBHOOK')
if not WEBHOOK_URL:
    raise ValueError("❌ 环境变量 DINGTALK_WEBHOOK 未设置，请检查 .env 文件！")

# --- 配置日志 ---
logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(name)s - %(levelname)s - %(message)s',
    handlers=[
        logging.FileHandler('/var/log/stock_fetch.log'),  # 写入系统日志
        logging.StreamHandler()                           # 同时输出到终端
    ]
)
logger = logging.getLogger(__name__)

def send_alert(msg):
    """发送告警消息到钉钉群"""
    payload = {
        "msgtype": "text",
        "text": {"content": f"⚠️ 数据采集告警\n{msg}"}
    }
    try:
        resp = requests.post(WEBHOOK_URL, data=json.dumps(payload),
                             headers={'Content-Type': 'application/json'}, timeout=5)
        if resp.status_code == 200:
            result = resp.json()
            if result.get('errcode') == 0:
                logger.info("告警消息发送成功")
            else:
                logger.error(f"钉钉返回错误: {result}")
        else:
            logger.error(f"告警发送失败，HTTP状态码: {resp.status_code}")
    except requests.exceptions.RequestException as e:
        logger.error(f"网络请求异常: {e}")
    except Exception as e:
        logger.error(f"告警发送异常: {e}")

def safe_fetch(func):
    """装饰器：自动捕获异常并告警"""
    def wrapper(*args, **kwargs):
        try:
            logger.info(f"开始执行: {func.__name__}")
            result = func(*args, **kwargs)
            logger.info(f"完成执行: {func.__name__}")
            return result
        except Exception as e:
            error_msg = f"❌ 脚本 {func.__name__} 执行失败!\n错误: {str(e)}\n{traceback.format_exc()}"
            logger.error(error_msg)
            send_alert(error_msg)  # 发送告警
            raise  # 保留异常，让上层知道执行失败
    return wrapper