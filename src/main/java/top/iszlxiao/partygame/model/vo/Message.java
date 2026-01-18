package top.iszlxiao.partygame.model.vo;

import lombok.Data;
import top.iszlxiao.partygame.model.enums.MessageType;

@Data
public class Message {
    private String toName;   // 目标用户（如果是私聊或特定动作）
    private String message;  // 消息内容或游戏数据
    private MessageType type;
}
