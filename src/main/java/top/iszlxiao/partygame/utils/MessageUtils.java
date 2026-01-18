package top.iszlxiao.partygame.utils;

import com.alibaba.fastjson.JSONObject;

public class MessageUtils {

    public static String getMessage(Boolean isSys, String fromUser, Object message){
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("isSys", isSys);
        jsonObject.put("fromUser", fromUser);
        jsonObject.put("message", message);
        return jsonObject.toJSONString();
    }

}
